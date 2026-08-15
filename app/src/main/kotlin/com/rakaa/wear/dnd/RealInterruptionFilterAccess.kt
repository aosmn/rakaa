package com.rakaa.wear.dnd

import android.app.NotificationManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The real [InterruptionFilterAccess], backed by the system [NotificationManager]. */
class RealInterruptionFilterAccess
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : InterruptionFilterAccess {
        private val notificationManager = context.getSystemService(NotificationManager::class.java)

        override val isAccessGranted: Boolean
            get() = notificationManager.isNotificationPolicyAccessGranted

        override var currentFilter: Int
            get() = notificationManager.currentInterruptionFilter
            set(value) = notificationManager.setInterruptionFilter(value)
    }
