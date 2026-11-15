package com.rakaa.mobile.dnd

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Ends the silence when the safety timeout passes, even if the app has died. */
@AndroidEntryPoint
class DndTimeoutReceiver : BroadcastReceiver() {
    @Inject lateinit var dnd: PhoneDnd

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) = dnd.stop()
}

/** A reboot drops the timeout alarm, so any silence left from a count ends at boot. */
@AndroidEntryPoint
class DndBootReceiver : BroadcastReceiver() {
    @Inject lateinit var dnd: PhoneDnd

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) dnd.stop()
    }
}

/** Runs only while counting, so that swiping the app away ends the silence straight away. */
@AndroidEntryPoint
class DndGuardService : Service() {
    @Inject lateinit var dnd: PhoneDnd

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ) = START_NOT_STICKY

    override fun onTaskRemoved(rootIntent: Intent?) {
        dnd.stop()
        stopSelf()
    }
}
