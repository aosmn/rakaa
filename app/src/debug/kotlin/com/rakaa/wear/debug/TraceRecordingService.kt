package com.rakaa.wear.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.util.Log
import com.rakaa.wear.sensors.SensorPipeline
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Owns the accelerometer subscription for a trace recording as a foreground
 * service, not as an Activity/ViewModel-scoped coroutine. A plain Activity-scoped
 * recording gets silently frozen mid-session as soon as the screen goes dark and
 * the tester stops touching the watch — confirmed on a real Galaxy Watch, where
 * Samsung's Freecess power management (`MARsmini_FreecessController`) froze the
 * app process within seconds of screen-off during an actual (intentionally
 * hands-off) recording. A foreground service with an active notification is
 * exempt from that. This is the same reason PLAN.md's SessionService (m3-01) is
 * a foreground service — this class only handles what m1-02's recorder needs.
 */
@AndroidEntryPoint
class TraceRecordingService : Service() {
    @Inject
    lateinit var sensorPipeline: SensorPipeline

    @Inject
    lateinit var traceRecorder: TraceRecorder

    private val scope = CoroutineScope(SupervisorJob())
    private var collectJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (collectJob == null) {
            collectJob =
                scope.launch {
                    launch { sensorPipeline.accelSamples().collect { traceRecorder.addSample(it) } }
                    // m7-14: a watch without one of these just records without it.
                    launch {
                        sensorPipeline
                            .gyroSamples()
                            .catch { Log.w(TAG, "No gyroscope: recording without it", it) }
                            .collect { traceRecorder.addGyro(it) }
                    }
                    launch {
                        sensorPipeline
                            .pressureSamples()
                            .catch { Log.w(TAG, "No barometer: recording without it", it) }
                            .collect { traceRecorder.addPressure(it) }
                    }
                }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        collectJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Trace recording", NotificationManager.IMPORTANCE_LOW),
            )
        }
        return Notification
            .Builder(this, CHANNEL_ID)
            .setContentTitle("Recording trace")
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "trace_recording"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "TraceRecording"
    }
}
