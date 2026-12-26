package com.dashpilotauto.app

import com.dashpilotauto.app.engine.BubbleMetricMotionGate
import org.junit.Assert.*
import org.junit.Test

class BubbleMetricMotionGateTest {
    @Test fun newReadingMovesOnceRegardlessOfRepeatedScans() {
        val gate = BubbleMetricMotionGate()
        val reading = listOf("$14.50", "4.0mi", "20m")
        assertTrue(gate.shouldAnimate(reading, true, 1000))
        assertFalse(gate.shouldAnimate(reading.toList(), true, 2000))
        assertTrue(gate.shouldAnimate(listOf("$16.50", "4.0mi", "20m"), true, 3300))
    }

    @Test fun idleAndHiddenValuesDoNotAnimate() {
        val gate = BubbleMetricMotionGate()
        assertFalse(gate.shouldAnimate(null, true, 1000))
        assertTrue(gate.shouldAnimate("A", true, 2000))
        assertFalse(gate.shouldAnimate(null, true, 3000))
        assertTrue(gate.shouldAnimate("A", true, 4300))
    }

    @Test fun dragOrDisabledSystemMotionDoesNotReplayOnRelease() {
        val gate = BubbleMetricMotionGate()
        assertFalse(gate.shouldAnimate("A", false, 1000))
        assertFalse(gate.shouldAnimate("A", true, 2000))
        assertTrue(gate.shouldAnimate("B", true, 3000))
    }

    @Test fun rapidUpdatesDoNotCreateRepeatingPulse() {
        val gate = BubbleMetricMotionGate()
        assertTrue(gate.shouldAnimate("A", true, 1000))
        assertFalse(gate.shouldAnimate("B", true, 1100))
        assertFalse(gate.shouldAnimate("C", true, 3239))
        assertTrue(gate.shouldAnimate("D", true, 3240))
        assertFalse(gate.shouldAnimate("D", true, 4000))
    }
    @Test fun manualPreviewRepeatsWithoutWaitingButRespectsDisabledMotion() {
        val gate = BubbleMetricMotionGate()
        assertTrue(gate.shouldAnimate("A", true, 1000))
        assertTrue(gate.shouldAnimate("A", true, 1100, forceReplay = true))
        assertFalse(gate.shouldAnimate("A", false, 1200, forceReplay = true))
        assertFalse(gate.shouldAnimate(null, true, 1300, forceReplay = true))
    }
}
