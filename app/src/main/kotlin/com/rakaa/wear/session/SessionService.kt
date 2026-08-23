package com.rakaa.wear.session

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import com.rakaa.wear.BuildConfig
import com.rakaa.wear.MainActivity
import com.rakaa.wear.R
import com.rakaa.wear.calibration.CalibrationRepository
import com.rakaa.wear.detection.CalibrationMatcher
import com.rakaa.wear.detection.Clock
import com.rakaa.wear.detection.DetectionPipeline
import com.rakaa.wear.detection.PostureClassification
import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.detection.defaultCalibrationProfile
import com.rakaa.wear.dnd.DndController
import com.rakaa.wear.haptics.HapticsController
import com.rakaa.wear.haptics.RakaaFeedbackMode
import com.rakaa.wear.haptics.VibratorAccess
import com.rakaa.wear.sensors.SensorPipeline
import com.rakaa.wear.settings.SettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Foreground service owning a live prayer session: wires [SensorPipeline] into
 * the real [DetectionPipeline] and forwards emitted events to [SessionRepository]
 * (`PLAN.md` §3), saves/sets/restores Do Not Disturb via [DndController] (m3-02),
 * drives [HapticsController] (m4-05), and ends the session itself via
 * [SessionEndDetector] (m4-04: walking, hardware button, or
 * [PrayerEvent.InactivityTimeout] — whichever fires first). Started via intent
 * from tile/UI (the tile itself is m5-05; the intent contract here is
 * deliberately minimal — just enough for m3-03 to build the real Start screen
 * against).
 */
@AndroidEntryPoint
class SessionService : Service() {
    @Inject
    lateinit var sensorPipeline: SensorPipeline

    @Inject
    lateinit var sessionRepository: SessionRepository

    @Inject
    lateinit var dndController: DndController

    @Inject
    lateinit var vibratorAccess: VibratorAccess

    @Inject
    lateinit var sessionButtonSignal: SessionButtonSignal

    @Inject
    lateinit var clock: Clock

    @Inject
    lateinit var calibrationRepository: CalibrationRepository

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val scope = CoroutineScope(SupervisorJob())
    private var collectJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    /**
     * Guards against more than one trigger (e.g. walking and a button press
     * near-simultaneously) racing to stop the service.
     */
    private val ended = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        startForegroundCompat()
        acquireWakeLock()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (collectJob == null) {
            val prayerType = intent.readPrayerType()
            sessionRepository.startSession(prayerType)
            scope.launch { dndController.startSession() }

            // m4-04: any of walking, the button, or the inactivity timeout ends the
            // session -- idempotent via `ended`, since more than one could fire
            // near-simultaneously. A local lambda, not a class member, deliberately:
            // keeps this out of SessionService's own function count (detekt's
            // TooManyFunctions), and it's only ever needed inside this method.
            //
            // [reason] is debug-logged before the actual stop (m7-09 on-device
            // testing addendum, 2026-08-23): a real on-device session ended
            // mid-prayer with zero way to tell which of the three triggers fired
            // -- all three previously funneled into the same silent `stopSelf()`.
            // `sessionButtonSignal.presses` itself already conflates the hardware
            // button and the bottom-edge long-press fallback (`triggerManualEnd`
            // calls the exact same signal), so those two aren't distinguishable
            // here either -- logged as one combined reason, which is still a
            // real improvement, and on this project's actual test OEM the
            // hardware button never reaches the app at all (m5-02's finding), so
            // in practice that combined reason *is* the long-press zone.
            val onSessionEnd = { reason: String ->
                if (ended.compareAndSet(false, true)) {
                    SessionDiagnostics.logSessionEndIfDebug(reason)
                    stopSelf()
                }
            }

            collectJob =
                scope.launch {
                    // m5-01: the wizard's own saved profile, once one exists -- falls
                    // back to the shared, real-trace-derived default profile otherwise
                    // (still the case for every session before the wizard's first run).
                    // Read fresh per session, not cached at injection time, so a
                    // recalibration mid-app-lifetime takes effect on the very next
                    // session without needing SessionService itself to be recreated.
                    val profile = calibrationRepository.loadProfile() ?: defaultCalibrationProfile

                    // m5-03: same freshness reasoning as the calibration profile above --
                    // a settings change takes effect on the next session, not this one
                    // (already in progress), without needing the service recreated.
                    val settings = settingsRepository.currentSettings()

                    // A7: unbatched only actually matters once a haptic mode is enabled
                    // (taps must land during the rise from sajda); batched otherwise,
                    // since the ambient numeral tolerates lag. Was hardcoded unbatched
                    // unconditionally until real settings existed to key off -- m4-05's
                    // own notes named this exact wiring as m5-03's job.
                    val hapticsEnabled =
                        settings.haptics.rakaaFeedbackMode != RakaaFeedbackMode.Off || settings.haptics.sajdaTickEnabled
                    val latencyUs = if (hapticsEnabled) SensorPipeline.UNBATCHED else BATCHED_LATENCY_US
                    val samples = sensorPipeline.accelSamples(maxReportLatencyUs = latencyUs)
                    val hapticsController = HapticsController(vibratorAccess, settings.haptics, prayerType)

                    val inactivityTimeoutNanos = settings.inactivityTimeoutMinutes * NANOS_PER_MINUTE
                    val pipeline =
                        DetectionPipeline(
                            CalibrationMatcher(profile),
                            prayerType,
                            inactivityTimeoutNanos = inactivityTimeoutNanos,
                            onWindowClassified = SessionDiagnostics::logWindowClassifiedIfDebug,
                        )
                    pipeline.process(samples).collect { event ->
                        SessionDiagnostics.logEventIfDebug(event)
                        sessionRepository.onEvent(event)
                        hapticsController.onEvent(event)
                        // DESIGN-WEAROS.md §1 priority 3 (the final backstop):
                        // PrayerStateMachine already emits this after N minutes with
                        // no sajda -- reacting to it here is the entire wiring needed,
                        // no separate timer of this service's own.
                        if (event is PrayerEvent.InactivityTimeout) onSessionEnd("inactivityTimeout")
                    }
                }

            // Priority 1: walking away. A fresh SessionEndDetector per session,
            // mirroring DetectionPipeline/HapticsController's own per-session construction.
            val sessionEndDetector = SessionEndDetector(clock)
            scope.launch {
                sensorPipeline.stepEvents().collect {
                    if (sessionEndDetector.onStepDetected()) onSessionEnd("walkAway")
                }
            }

            // Priority 2: hardware stem button, relayed from MainActivity
            // (SessionButtonSignal) since key events arrive there, not here.
            // Also fires for the bottom-edge long-press fallback (SessionScreen /
            // SessionViewModel.triggerManualEnd) -- same signal, see onSessionEnd's
            // own doc comment on why this reason covers both.
            scope.launch {
                sessionButtonSignal.presses.collect { onSessionEnd("buttonOrManualEnd") }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        collectJob?.cancel()
        // NonCancellable: the DND restore must get a real chance to run even
        // though scope.cancel() (below) is about to fire -- launched before
        // that cancel call so it isn't skipped entirely, per this story's
        // "restore wrapped in finally, triggered from onDestroy" requirement.
        // Deliberately not gating the (already synchronous, already-verified)
        // wake lock release on this async restore completing -- the restore's
        // own timeout-independent backstop is app-start reconciliation, not a
        // held wake lock; see this story's implementation notes for the
        // reasoning.
        scope.launch {
            withContext(NonCancellable) {
                dndController.endSession()
            }
        }
        scope.cancel()
        releaseWakeLock()
        sessionRepository.endSession()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Health type on API 34+ (per `PLAN.md` A6/§3) when `ACTIVITY_RECOGNITION`
     * is actually granted, falling back to `dataSync` otherwise (30-33, or 34+
     * without that permission yet — no runtime-request flow exists until
     * onboarding is built).
     *
     * Always passes an *explicit* type to [startForeground] -- the type-less
     * 2-arg overload does **not** mean "no type" or "whatever's safe": Android
     * resolves it to *every* type declared in the manifest for this service
     * (`android:foregroundServiceType`, both `health` and `dataSync` here), so
     * calling it unconditionally still requests `health` and still requires
     * its permission. Confirmed the hard way, not assumed: an earlier version
     * of this method called the type-less overload as its "fallback" and
     * crashed with `SecurityException: Starting FGS with type health ...`
     * even when explicitly trying to avoid that type.
     */
    private fun startForegroundCompat() {
        val notification = buildNotification()
        val canUseHealthType =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION) ==
                PackageManager.PERMISSION_GRANTED
        val type =
            if (canUseHealthType) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            }
        startForeground(NOTIFICATION_ID, notification, type)
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(PowerManager::class.java)
        wakeLock =
            powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
                // A generous crash-recovery backstop, not the normal release path (that's
                // onDestroy) -- Android's own guidance against ever calling acquire()
                // without a timeout, so a missed release can't drain the battery forever.
                acquire(MAX_SESSION_DURATION_MS)
            }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    /**
     * `NotificationCompat.Builder`, not the platform `Notification.Builder` this used
     * before m4-03 -- [OngoingActivity.Builder] requires the compat type, since it writes
     * its data as notification extras that only [OngoingActivity] itself knows how to
     * read back out (`recoverOngoingActivity`), not something [Notification.Builder]
     * alone could produce.
     */
    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channelName = getString(R.string.session_notification_channel)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, channelName, NotificationManager.IMPORTANCE_LOW),
            )
        }
        val touchIntent = sessionTouchIntent()
        val notificationBuilder =
            NotificationCompat
                .Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.session_notification_title))
                // The app's own monochrome crescent (already built for the Android 13+
                // themed launcher icon) -- notification small icons must be a
                // white-on-transparent silhouette the system tints itself, which is
                // exactly what that asset already is; no separate icon needed.
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setOngoing(true)
                .setContentIntent(touchIntent)

        // m4-03: pins the session to the watch face/recents and gives the OS a tap
        // target that returns straight to the live Session screen, instead of this
        // being an ordinary backgroundable task once the Activity itself is gone.
        // Modifies notificationBuilder's extras in place -- must run before build().
        // Auto-clears when the notification does (this service's own onDestroy,
        // via the platform's standard foreground-service-stop behavior); no
        // separate teardown call needed here.
        OngoingActivity
            .Builder(applicationContext, NOTIFICATION_ID, notificationBuilder)
            .setTouchIntent(touchIntent)
            // Same monochrome crescent as the notification's own small icon --
            // there's no separate animated asset, so it's used for both; a static
            // icon that doesn't animate is a normal, harmless fallback here.
            .setStaticIcon(R.drawable.ic_launcher_monochrome)
            .setAnimatedIcon(R.drawable.ic_launcher_monochrome)
            .build()
            .apply(applicationContext)

        return notificationBuilder.build()
    }

    /**
     * Returns to [MainActivity]; [com.rakaa.wear.navigation.AppStartupViewModel]
     * (m4-03) is what makes that land back on the live Session screen rather than
     * Start, by reading [SessionRepository.state] fresh at that point -- not
     * something this PendingIntent itself needs to encode.
     */
    private fun sessionTouchIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun Intent?.readPrayerType(): PrayerType =
        this
            ?.getStringExtra(EXTRA_PRAYER_TYPE)
            ?.let { name -> runCatching { PrayerType.valueOf(name) }.getOrNull() }
            ?: PrayerType.OPEN

    companion object {
        const val EXTRA_PRAYER_TYPE = "com.rakaa.wear.session.EXTRA_PRAYER_TYPE"

        private const val CHANNEL_ID = "session"
        private const val NOTIFICATION_ID = 2001
        private const val WAKE_LOCK_TAG = "com.rakaa.wear:SessionWakeLock"

        // Belt-and-suspenders wake lock ceiling: comfortably past taraweeh's
        // 60-90 min range (DESIGN-WEAROS.md), never the expected release path.
        private const val MAX_SESSION_DURATION_MS = 2 * 60 * 60 * 1000L

        // A7: batching latency once haptics are off -- the ambient numeral tolerates
        // this much lag; unbatched (SensorPipeline.UNBATCHED) is used instead whenever
        // any haptic mode is enabled, computed live in onStartCommand (m5-03).
        private const val BATCHED_LATENCY_US = 2_000_000

        private const val NANOS_PER_MINUTE = 60_000_000_000L
    }
}

/**
 * Debug-only diagnostic logging for the detection pipeline's raw output —
 * added after a real, otherwise-undiagnosable field report (a false extra
 * sajda during live use; logcat had zero classifier-level data to
 * reconstruct what happened). Gated by [BuildConfig.DEBUG], the same
 * established pattern `StartScreen` already uses to keep debug-only surfaces
 * (`TraceRecorder`, `VibrationTest`) out of release, though here it's a
 * runtime check rather than a structurally separate source set -- these are
 * single log lines, not a whole screen/service, so the negligible
 * release-binary cost of the unreached call site isn't worth a second
 * source-set split. A top-level object, not [SessionService] member
 * functions, purely to stay under detekt's `TooManyFunctions` threshold for
 * that already-large class.
 */
private object SessionDiagnostics {
    private const val LOG_TAG = "RakaaDetection"

    fun logWindowClassifiedIfDebug(
        windowStartNanos: Long,
        classification: PostureClassification,
    ) {
        if (!BuildConfig.DEBUG) return
        Log.d(
            LOG_TAG,
            "window=${windowStartNanos}ns posture=${classification.posture} " +
                "confidence=${"%.3f".format(classification.confidence)}",
        )
    }

    fun logEventIfDebug(event: PrayerEvent) {
        if (!BuildConfig.DEBUG) return
        Log.d(LOG_TAG, "event=$event")
    }

    /**
     * m7-09 on-device testing addendum (2026-08-23): a real session ended
     * mid-prayer with no way to tell which of [SessionService]'s three end
     * triggers fired -- see [SessionService.onSessionEnd]'s own doc comment.
     */
    fun logSessionEndIfDebug(reason: String) {
        if (!BuildConfig.DEBUG) return
        Log.d(LOG_TAG, "sessionEnd reason=$reason")
    }
}
