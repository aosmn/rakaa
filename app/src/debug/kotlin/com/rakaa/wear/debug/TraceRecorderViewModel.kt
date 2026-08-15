package com.rakaa.wear.debug

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.sensors.SensorPipeline
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val labelCount: Int = 0,
    val savedFiles: TraceFiles? = null,
)

@HiltViewModel
class TraceRecorderViewModel
    @Inject
    constructor(
        private val sensorPipeline: SensorPipeline,
        private val traceRecorder: TraceRecorder,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(TraceRecorderUiState())
        val uiState: StateFlow<TraceRecorderUiState> = _uiState.asStateFlow()

        private var collectJob: Job? = null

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
            traceRecorder.reset()
            _uiState.update {
                it.copy(phase = RecordingPhase.RECORDING, sampleCount = 0, labelCount = 0)
            }
            collectJob =
                viewModelScope.launch {
                    sensorPipeline.accelSamples().collect { sample ->
                        traceRecorder.addSample(sample)
                        _uiState.update { it.copy(sampleCount = traceRecorder.sampleCount) }
                    }
                }
        }

        fun label() {
            traceRecorder.addLabel(SystemClock.elapsedRealtimeNanos())
            _uiState.update { it.copy(labelCount = traceRecorder.labelCount) }
        }

        fun stopAndSave() {
            collectJob?.cancel()
            collectJob = null
            val current = _uiState.value
            val files =
                traceRecorder.writeTrace(TraceMetadata(current.wrist, current.strapFit, current.prayerType))
            _uiState.update { it.copy(phase = RecordingPhase.SAVED, savedFiles = files) }
        }

        override fun onCleared() {
            collectJob?.cancel()
            super.onCleared()
        }
    }
