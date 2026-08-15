package com.rakaa.wear.dnd

import android.app.NotificationManager
import androidx.datastore.core.DataStore
import com.rakaa.wear.data.DndState
import com.rakaa.wear.data.copy
import com.rakaa.wear.data.dndState
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Save/set/restore for the watch's Do Not Disturb interruption filter around a
 * prayer session (`DESIGN-WEAROS.md` §3, `PLAN.md` §3 `DndController`, §6 risk
 * 4). The pre-session filter is persisted to [DataStore] *before* DND is set —
 * so process death between those two steps can't lose it. [startSession] and
 * [endSession] are called from `SessionService`'s lifecycle; [reconcileOnAppStart]
 * is the separate backstop that runs once at app start (`RakaaApplication`),
 * catching a session that set DND and died before its own [endSession] ever ran.
 */
@Singleton
class DndController
    @Inject
    constructor(
        private val interruptionFilterAccess: InterruptionFilterAccess,
        private val dndStateStore: DataStore<DndState>,
    ) {
        suspend fun startSession() {
            if (!interruptionFilterAccess.isAccessGranted) return

            val filterBeforeSession = interruptionFilterAccess.currentFilter
            dndStateStore.updateData {
                dndState {
                    hasPendingRestore = true
                    savedInterruptionFilter = filterBeforeSession
                }
            }
            interruptionFilterAccess.currentFilter = NotificationManager.INTERRUPTION_FILTER_NONE
        }

        /** No-op if [startSession] never ran (or already restored) -- there's nothing pending to undo. */
        suspend fun endSession() = restoreIfPending()

        /**
         * Called once at app start (`RakaaApplication`), not from [SessionService]: catches a
         * session that set DND, persisted the pending-restore flag, and then died (crash,
         * force-kill) before its own [endSession] ever ran. Same restore logic as [endSession] --
         * kept as a separately named entry point since callers care why they're calling it, even
         * though today the two bodies do the same thing.
         */
        suspend fun reconcileOnAppStart() = restoreIfPending()

        private suspend fun restoreIfPending() {
            if (!interruptionFilterAccess.isAccessGranted) return

            val state = dndStateStore.data.first()
            if (!state.hasPendingRestore) return

            // The restore attempt and clearing the pending flag are two separate steps
            // that could each fail independently -- wrapped so a failure in one doesn't
            // skip the other, matching the story's explicit "restore wrapped in finally"
            // requirement.
            try {
                interruptionFilterAccess.currentFilter = state.savedInterruptionFilter
            } finally {
                dndStateStore.updateData { it.copy { hasPendingRestore = false } }
            }
        }
    }
