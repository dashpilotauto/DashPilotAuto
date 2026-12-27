package com.dashpilotauto.app

import com.dashpilotauto.app.engine.BubbleMetricBounceMotion as Motion
import org.junit.Assert.*
import org.junit.Test

class BubbleMetricBounceMotionTest {
    @Test fun neutralAtStartAndEnd() {
        for (phase in listOf(0f, 1f)) {
            assertEquals(0f, Motion.lift(phase), 0.001f)
            assertEquals(0f, Motion.stretch(phase), 0.001f)
            assertEquals(0f, Motion.glow(phase), 0.001f)
        }
    }
    @Test fun squashDoubleReboundAndFloat() {
        assertTrue(Motion.stretch(0.065f) < 0f)
        assertTrue(Motion.lift(0.19f) > Motion.lift(0.32f))
        assertTrue(Motion.lift(0.43f) > Motion.lift(0.32f))
        assertTrue(Motion.lift(0.72f) > Motion.lift(0.57f))
        assertTrue(Motion.lift(0.86f) < Motion.lift(0.72f))
    }
    @Test fun continuousFloatLoopReturnsToNeutral() {
        for (i in 0..1000) {
            val phase = 1f + i / 1000f
            assertTrue(Motion.lift(phase) in -0.77f..0.77f)
            assertTrue(Motion.stretch(phase) in -0.35f..0.35f)
            assertTrue(Motion.glow(phase) in 0f..1f)
        }
        assertEquals(0f, Motion.lift(2f), 0.001f)
        assertEquals(0f, Motion.stretch(2f), 0.001f)
    }
    @Test fun boundedAndSynchronized() {
        for (i in 0..1000) {
            val phase = i / 1000f
            assertTrue(Motion.lift(phase) in -0.241f..1.151f)
            assertTrue(Motion.stretch(phase) in -0.561f..1.121f)
            assertTrue(Motion.glow(phase) in 0f..1f)
            assertEquals(phase, Motion.phaseForMetric(phase, true, false), 0.001f)
        }
        assertEquals(0f, Motion.phaseForMetric(0.04f, false, false), 0.001f)
        assertEquals(1f, Motion.phaseForMetric(1f, false, false), 0.001f)
    }
}
