package com.rakaa.wear.navigation

import androidx.lifecycle.ViewModel
import com.rakaa.wear.session.SessionRepository
import com.rakaa.wear.session.SessionState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/**
 * Decides [RakaaNavHost]'s start destination once, at composition time (m4-03
 * AC2): if a session is already running when the app (re)launches — e.g. from
 * tapping the Ongoing Activity indicator after the OS backgrounded the
 * Activity while [com.rakaa.wear.session.SessionService] kept running — land
 * directly on the live Session screen instead of Start, which would otherwise
 * silently offer to start a second session on top of the one already going.
 *
 * Read once, synchronously, from [SessionRepository.state]'s current value —
 * not collected as a `Flow` — since `NavHost`'s `startDestination` is only
 * read once at first composition; a later state change should not (and
 * structurally cannot) move the back stack out from under the user.
 */
@HiltViewModel
class AppStartupViewModel
    @Inject
    constructor(
        sessionRepository: SessionRepository,
    ) : ViewModel() {
        val startDestination: String =
            when (val state = sessionRepository.state.value) {
                is SessionState.Running -> sessionRoute(state.prayerType)
                SessionState.NotRunning -> RakaaDestination.Start.route
            }
    }
