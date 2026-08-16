package com.rakaa.wear.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.rakaa.wear.haptics.VibratorAccess
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug-only tool: vibrates on a fixed interval for as long as it's running,
 * to answer one narrow question directly -- does haptic feedback still fire
 * once the screen is off and the app is backgrounded? -- without needing a
 * real prayer session to test it. A foreground service, not an Activity/
 * ViewModel-scoped coroutine, for the same reason [TraceRecordingService]
 * already is: a plain Activity-scoped loop gets frozen by Samsung's Freecess
 * power management within seconds of screen-off on a real device (see that
 * class's own doc comment for the confirmed finding).
 */
@AndroidEntryPoint
class VibrationTestService : Service() {
    @Inject
    lateinit var vibratorAccess: VibratorAccess

    private val scope = CoroutineScope(SupervisorJob())
    private var loopJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        startForeground(NOTIFICATION_ID, buildNotification())
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (loopJob == null) {
            loopJob =
                scope.launch {
                    while (true) {
                        vibratorAccess.vibrate(
                            timingsMillis = listOf(PULSE_DURATION_MILLIS),
                            amplitudes = listOf(PULSE_AMPLITUDE),
                        )
                        delay(INTERVAL_MILLIS)
                    }
                }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        loopJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Vibration test", NotificationManager.IMPORTANCE_LOW),
            )
        }
        return Notification
            .Builder(this, CHANNEL_ID)
            .setContentTitle("Vibration test running")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "vibration_test"
        private const val NOTIFICATION_ID = 1002

        private const val INTERVAL_MILLIS = 5_000L
        private const val PULSE_DURATION_MILLIS = 200L
        private const val PULSE_AMPLITUDE = 255
    }
}
