package com.rakaa.mobile.dnd

import android.app.AlarmManager
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.service.notification.Condition
import android.util.Log
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [PhoneDnd] through an app-owned "Prayer counter" rule set to total silence
 * (a Mode on Android 15+), ported from qadaa-native's `qadaa-dnd` module. The
 * rule sits beside the user's own DND, so removing it never touches a DND the
 * user switched on themselves: their previous state is kept by construction.
 *
 * Nothing needs saving before the phone is silenced. Android itself keeps the
 * rules this app owns, and [stop] removes every one that's the counter's, so a crash at any point
 * (even between creating the rule and switching it on) can't leave the phone
 * silenced. qadaa-native saved the rule's id instead, which left a gap between
 * creating the rule and saving its id. The pre-Android 10 fallback
 * (`setInterruptionFilter`) isn't ported: the phone app's minSdk is 29.
 *
 * Three backstops end the silence if the app can't: a timeout alarm
 * ([DndTimeoutReceiver]), a guard service that runs only while counting and
 * ends it when the app is swiped away ([DndGuardService]), and a boot receiver
 * ([DndBootReceiver]). Calls are synchronized, so a quick start, stop, start
 * can't interleave.
 */
@Singleton
class PhoneDndController
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : PhoneDnd {
        private val notifications = context.getSystemService(NotificationManager::class.java)
        private val alarms = context.getSystemService(AlarmManager::class.java)
        private val conditionId = "condition://${context.packageName}/prayer-counter".toUri()

        override fun isAccessGranted(): Boolean = notifications.isNotificationPolicyAccessGranted

        @Synchronized
        override fun start(rakaat: Int) {
            if (!isAccessGranted()) throw NoDndAccessException()
            stop() // never leave an old rule behind
            try {
                silence(PhoneDnd.safetyMinutes(rakaat))
            } catch (
                @Suppress("TooGenericExceptionCaught") e: RuntimeException,
            ) {
                stop() // roll back a half-made rule
                throw e
            }
        }

        private fun silence(minutes: Int) {
            scheduleTimeout(minutes) // the safety net first
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component

            @Suppress("DEPRECATION") // the Builder is API 35+; this constructor still works there
            val rule =
                AutomaticZenRule(
                    RULE_NAME,
                    null,
                    launch,
                    conditionId,
                    null,
                    NotificationManager.INTERRUPTION_FILTER_NONE,
                    true,
                )
            val id = notifications.addAutomaticZenRule(rule)
            notifications.setAutomaticZenRuleState(id, Condition(conditionId, RULE_NAME, Condition.STATE_TRUE))
            try {
                context.startService(Intent(context, DndGuardService::class.java))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Couldn't start the guard service; the timeout still applies", e)
            }
        }

        @Synchronized
        override fun stop() {
            ownRuleIds().forEach { id ->
                try {
                    notifications.removeAutomaticZenRule(id)
                } catch (e: SecurityException) {
                    Log.w(TAG, "Couldn't remove the DND rule", e)
                }
            }
            alarms.cancel(timeoutIntent())
            context.stopService(Intent(context, DndGuardService::class.java))
        }

        /**
         * The counter's own rules, matched by its condition id: only those, never
         * another rule this app might own (on Android 15+ even a plain
         * `setInterruptionFilter` call becomes an app-owned rule). Listing needs
         * access; without it there's nothing to remove, since Android drops an
         * app's rules when access is revoked.
         */
        private fun ownRuleIds(): Set<String> {
            if (!isAccessGranted()) return emptySet()
            return notifications.automaticZenRules
                .orEmpty()
                .filterValues { it.conditionId == conditionId }
                .keys
        }

        // Inexact on purpose: exact alarms need an extra permission, and a few
        // minutes' slack is fine for a safety net.
        private fun scheduleTimeout(minutes: Int) {
            val at = SystemClock.elapsedRealtime() + minutes * MILLIS_PER_MINUTE
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, timeoutIntent())
        }

        private fun timeoutIntent(): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, DndTimeoutReceiver::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        private companion object {
            const val TAG = "RakaaDnd"
            const val RULE_NAME = "Prayer counter"
            const val MILLIS_PER_MINUTE = 60_000L
        }
    }
