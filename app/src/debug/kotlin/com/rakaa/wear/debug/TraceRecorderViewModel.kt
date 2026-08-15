package com.rakaa.wear.debug

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class RecordingPhase { IDLE, RECORDING, SAVED }

data class TraceRecorderUiState(
    val wrist: Wrist = Wrist.LEFT,
    val strapFit: StrapFit = StrapFit.SNUG,
    val prayerType: PrayerType = PrayerType.FAJR,
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val sampleCount: Int = 0,
    val savedFiles: TraceFiles? = null,
)

/**
 * The actual accelerometer subscription lives in [TraceRecordingService] (a
 * foreground service — see its doc comment for why an Activity/ViewModel-scoped
 * coroutine isn't enough). This class starts/stops that service and mirrors the
 * shared [TraceRecorder]'s state for the UI, rather than owning any recording
 * state itself — on init it checks [TraceRecorder.isRecording] and re-syncs to
 * the RECORDING phase if a recording is already under way, so a freshly created
 * ViewModel (e.g. after the Activity was backgrounded and recreated mid-session)
 * never shows the idle screen while a recording is silently still running.
 */
@HiltViewModel
class TraceRecorderViewModel
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val traceRecorder: TraceRecorder,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(TraceRecorderUiState())
        val uiState: StateFlow<TraceRecorderUiState> = _uiState.asStateFlow()

        private var observeJob: Job? = null

        init {
            if (traceRecorder.isRecording.value) {
                _uiState.update {
                    it.copy(phase = RecordingPhase.RECORDING, sampleCount = traceRecorder.sampleCount.value)
                }
                observeSampleCount()
            }
        }

        fun selectWrist(wrist: Wrist) {
            _uiState.update { it.copy(wrist = wrist) }
        }

        fun selectStrapFit(strapFit: StrapFit) {
            _uiState.update { it.copy(strapFit = strapFit) }
        }

        fun cyclePrayerType() {
            _uiState.update {
                val next = PrayerType.entries[(it.prayerType.ordinal + 1) % PrayerType.entries.size]
                it.copy(prayerType = next)
            }
        }

        fun startRecording() {
            val current = _uiState.value
            traceRecorder.startRecording(TraceMetadata(current.wrist, current.strapFit, current.prayerType))
            _uiState.update { it.copy(phase = RecordingPhase.RECORDING, sampleCount = 0) }
            context.startForegroundService(Intent(context, TraceRecordingService::class.java))
            observeSampleCount()
        }

        fun stopAndSave() {
            stopObservingAndService()
            val files = traceRecorder.stopRecording()
            _uiState.update { it.copy(phase = RecordingPhase.SAVED, savedFiles = files) }
        }

        /** Discards the in-progress recording — for false starts/mistakes, not for a real prayer. */
        fun cancelRecording() {
            stopObservingAndService()
            traceRecorder.cancelRecording()
            _uiState.update { it.copy(phase = RecordingPhase.IDLE, sampleCount = 0) }
        }

        private fun stopObservingAndService() {
            observeJob?.cancel()
            observeJob = null
            context.stopService(Intent(context, TraceRecordingService::class.java))
        }

        private fun observeSampleCount() {
            observeJob =
                viewModelScope.launch {
                    traceRecorder.sampleCount.collect { samples ->
                        _uiState.update { it.copy(sampleCount = samples) }
                    }
                }
        }

        override fun onCleared() {
            observeJob?.cancel()
            super.onCleared()
        }
    }
