package com.rakaa.wear

import android.app.Application
import com.rakaa.wear.dnd.DndController
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class RakaaApplication : Application() {
    @Inject
    lateinit var dndController: DndController

    // Deliberately app-process-lifetime, never cancelled: reconcileOnAppStart
    // is a one-shot task that must run to completion regardless of anything
    // else happening during startup (PLAN.md §6 risk 4).
    private val applicationScope = CoroutineScope(SupervisorJob())

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch { dndController.reconcileOnAppStart() }
    }
}
