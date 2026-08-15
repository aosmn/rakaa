package com.rakaa.wear.detection

import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Scaffold-only: proves the JVM test task and the kotlinx-coroutines-test
 * infrastructure work in a pure-Kotlin module with no Android on the classpath.
 * Superseded by real detection-pipeline tests starting with core-detection's
 * first production types (GravityEstimator, PrayerStateMachine, etc.).
 */
class ModuleTestInfraTest {
    @Test
    fun `flow collection runs on the JVM test dispatcher`() =
        runTest {
            val collected = flowOf(1, 2, 3).toList()

            assertEquals(listOf(1, 2, 3), collected)
        }
}
