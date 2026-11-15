package com.rakaa.mobile.counter

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** The counter (m8-05): Setup, then one prayer's countdown, count and correction, all on one route. */
@Composable
fun CounterScreen(
    onAdvanced: () -> Unit,
    onHistory: () -> Unit,
    viewModel: CounterViewModel = hiltViewModel(),
) {
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    val setup by viewModel.setup.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshDndAccess() }
    // Leaving the app after the count also ends prayer mode, as in qadaa-native.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.onPrayerOver() }
    BackHandler(enabled = stage != CounterStage.Setup) { viewModel.onBack() }
    PrayerWindowEffect(
        keepAwake = stage.inPrayer,
        dim = stage.inPrayer && setup.settings?.dimScreen != false,
        fullScreen = stage.fullScreen,
    )

    when (val s = stage) {
        CounterStage.Setup ->
            SetupContent(
                state = setup,
                actions =
                    SetupActions(
                        onStart = viewModel::start,
                        onTravelling = { viewModel.setTravelling(it) },
                        onOtherRakaat = { viewModel.setOtherRakaat(it) },
                        onAdvanced = onAdvanced,
                        onHistory = onHistory,
                    ),
            )
        is CounterStage.Countdown -> CountdownContent(s, onCancel = viewModel::endSession)
        is CounterStage.TooDark -> TooDarkContent(onTryAgain = viewModel::again, onBack = viewModel::endSession)
        is CounterStage.Counting ->
            CountingContent(s, onKeepCounting = viewModel::keepCounting, onEnd = viewModel::endSession)
        is CounterStage.CountComplete -> CountCompleteContent(s, onTap = viewModel::onCountCompleteTapped)
        is CounterStage.Correction ->
            CorrectionContent(
                stage = s,
                onTouch = viewModel::onPrayerOver,
                onCorrect = { viewModel.correct(it) },
                onCountAnother = viewModel::again,
                onDone = viewModel::endSession,
            )
    }
}

/**
 * The window while praying: kept awake and (if chosen) dimmed to 10% from the
 * countdown until prayer is over; locked to portrait with the system bars hidden
 * while counting. Everything is restored as soon as it no longer applies.
 */
@SuppressLint("SourceLockedOrientationActivity") // portrait only while counting, as the spec requires
@Composable
private fun PrayerWindowEffect(
    keepAwake: Boolean,
    dim: Boolean,
    fullScreen: Boolean,
) {
    val activity = LocalActivity.current ?: return
    DisposableEffect(keepAwake, dim) {
        val window = activity.window
        if (keepAwake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (dim) window.attributes = window.attributes.apply { screenBrightness = DIM_BRIGHTNESS }
        onDispose {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes =
                window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }
    DisposableEffect(fullScreen) {
        val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        if (fullScreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(WindowInsetsCompat.Type.statusBars())
        }
        onDispose {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            bars.show(WindowInsetsCompat.Type.statusBars())
        }
    }
}

/** Not 0: some panels become unreadable. */
private const val DIM_BRIGHTNESS = 0.1f
