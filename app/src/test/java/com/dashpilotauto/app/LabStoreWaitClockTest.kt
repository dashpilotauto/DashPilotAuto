package com.dashpilotauto.app

import com.dashpilotauto.app.engine.LabStoreWaitClock
import org.junit.Assert.*
import org.junit.Test

class LabStoreWaitClockTest {
    @Test fun fiveMinutesRequireFullObservedWait() {
        val clock = LabStoreWaitClock()
        for (t in 0L..299_000L step 1_000L) clock.observe(t, true)
        assertFalse(clock.ready(299_000L, 300_000L))
        assertEquals(1_000L, clock.remainingMs(299_000L, 300_000L))
        clock.observe(300_000L, true)
        assertTrue(clock.ready(300_000L, 300_000L))
    }

    @Test fun repeatedEventsDoNotAccelerateTime() {
        val clock = LabStoreWaitClock()
        repeat(1000) { clock.observe(100L, true) }
        assertEquals(0L, clock.elapsedMs(100L))
    }

    @Test fun unknownOrProtectedScreenResetsClock() {
        val clock = LabStoreWaitClock()
        clock.observe(0L, true)
        clock.observe(1000L, true)
        clock.observe(2000L, false)
        clock.observe(3000L, true)
        assertEquals(0L, clock.elapsedMs(3000L))
    }

    @Test fun unknownTimeIsNotCounted() {
        val clock = LabStoreWaitClock()
        clock.observe(0L, true)
        clock.observe(1000L, true)
        assertEquals(1000L, clock.elapsedMs(4000L))
        assertEquals(0L, clock.elapsedMs(8000L))
        clock.observe(8000L, true)
        assertEquals(0L, clock.elapsedMs(8000L))
    }

    @Test fun newOrderCannotInheritWait() {
        val clock = LabStoreWaitClock()
        clock.observe(10_000L, true)
        clock.observe(12_000L, true)
        clock.reset()
        clock.observe(13_000L, true)
        assertEquals(0L, clock.elapsedMs(13_000L))
    }

    @Test fun changingThresholdUsesCurrentValue() {
        val clock = LabStoreWaitClock()
        for (t in 0L..300_000L step 1_000L) clock.observe(t, true)
        assertTrue(clock.ready(300_000L, 300_000L))
        assertFalse(clock.ready(300_000L, 600_000L))
    }

    @Test fun backwardsClockDoesNotProduceFalseWait() {
        val clock = LabStoreWaitClock()
        clock.observe(1000L, true)
        clock.observe(2000L, true)
        clock.observe(500L, true)
        assertEquals(0L, clock.elapsedMs(500L))
        assertFalse(clock.ready(500L, 0L))
    }
}
