package com.dashpilotauto.app

import com.dashpilotauto.app.data.PendingActionCountdown
import org.junit.Assert.assertEquals
import org.junit.Test

class PendingActionCountdownVisualTest {
    @Test fun monotonicDeadlineIgnoresWallClockChanges() {
        val state = PendingActionCountdown(active = true, deadlineMs = 90000L,
            deadlineElapsedMs = 5000L, isVoiceReading = false)
        assertEquals(2000L, state.remainingMs(3000L, 999999L))
        assertEquals(2000L, state.remainingMs(3000L, 10L))
        assertEquals(0L, state.remainingMs(5100L, 10L))
    }

    @Test fun remainingTimeDoesNotDependOnVoiceFlag() {
        val state = PendingActionCountdown(active = true, deadlineElapsedMs = 5000L)
        assertEquals(state.copy(isVoiceReading = true).remainingMs(4000L, 0L),
            state.copy(isVoiceReading = false).remainingMs(4000L, 0L))
    }

    @Test fun idleAndLegacyStatesRemainSafe() {
        assertEquals(0L, PendingActionCountdown().remainingMs(0L, 0L))
        val old = PendingActionCountdown(active = true, deadlineMs = 3000L)
        assertEquals(1000L, old.remainingMs(0L, 2000L))
    }
}
