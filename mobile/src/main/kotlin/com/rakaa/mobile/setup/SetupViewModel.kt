package com.rakaa.mobile.setup

import androidx.lifecycle.ViewModel
import com.rakaa.mobile.dnd.PhoneDnd
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Backs the Setup screen. For now: whether DND access is granted, re-checked on every return to the screen. */
@HiltViewModel
class SetupViewModel
    @Inject
    constructor(
        private val dnd: PhoneDnd,
    ) : ViewModel() {
        private val _dndGranted = MutableStateFlow(dnd.isAccessGranted())
        val dndGranted: StateFlow<Boolean> = _dndGranted.asStateFlow()

        /** Called on resume: the user may be back from the system's DND access page. */
        fun refreshDndAccess() {
            _dndGranted.value = dnd.isAccessGranted()
        }
    }
