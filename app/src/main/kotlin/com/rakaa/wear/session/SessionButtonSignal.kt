package com.rakaa.wear.session

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Relays hardware stem-button presses (m4-04, `DESIGN-WEAROS.md` §1 priority
 * 2) from `MainActivity` — where system key events actually arrive — to
 * `SessionService` — where session-ending is decided. The two aren't
 * otherwise connected: a session's own end-detection state
 * ([SessionEndDetector]) is constructed fresh per session inside the
 * service, so this is deliberately a separate, always-alive singleton
 * instead of something session-scoped.
 */
@Singleton
class SessionButtonSignal
    @Inject
    constructor() {
        private val _presses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val presses: SharedFlow<Unit> = _presses.asSharedFlow()

        fun onButtonPressed() {
            _presses.tryEmit(Unit)
        }
    }
