package com.rakaa.wear.dnd

import android.app.NotificationManager
import android.content.Context

/**
 * Plain, unit-testable read of whether notification-policy access is granted
 * (m5-02's onboarding gate). Deliberately a standalone `Context`-based check,
 * mirroring [com.rakaa.wear.ambient.AmbientDisplayCheck]'s established
 * pattern, rather than reusing [InterruptionFilterAccess] — that interface is
 * scoped to [DndController]'s Hilt graph and also exposes mutable filter
 * state this onboarding read has no business touching; `StartScreen` (a plain
 * composable, no ViewModel/DI today) only needs a single boolean read.
 */
object DndAccessCheck {
    fun isGranted(context: Context): Boolean {
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        return notificationManager.isNotificationPolicyAccessGranted
    }
}
