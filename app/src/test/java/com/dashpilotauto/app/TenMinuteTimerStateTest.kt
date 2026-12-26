package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class TenMinuteTimerStateTest {

    @Test
    fun initialTimerIsIdle() {

        val timer = TenMinuteTimerState()

        assertEquals(
            TenMinuteTimerStage.IDLE,
            timer.stage
        )

        assertEquals(
            600,
            timer.remainingSeconds(100_000L)
        )
    }

    @Test
    fun startCalculatesDeadline() {

        val timer = TenMinuteTimerState()
            .tap(100_000L)

        assertEquals(
            TenMinuteTimerStage.RUNNING,
            timer.stage
        )

        assertEquals(
            700_000L,
            timer.deadlineMs
        )
    }

    @Test
    fun pausePreservesRemainingTime() {

        val running = TenMinuteTimerState()
            .tap(100_000L)

        val paused = running.tap(160_000L)

        assertEquals(
            TenMinuteTimerStage.PAUSED,
            paused.stage
        )

        assertEquals(
            540,
            paused.remainingSeconds(900_000L)
        )
    }

    @Test
    fun resumeCreatesNewDeadline() {

        val paused = TenMinuteTimerState()
            .tap(100_000L)
            .tap(160_000L)

        val resumed = paused.tap(300_000L)

        assertEquals(
            TenMinuteTimerStage.RUNNING,
            resumed.stage
        )

        assertEquals(
            840_000L,
            resumed.deadlineMs
        )

        assertEquals(
            540,
            resumed.remainingSeconds(300_000L)
        )
    }

    @Test
    fun expiredTimerBecomesFinished() {

        val timer = TenMinuteTimerState()
            .tap(100_000L)
            .resolve(700_000L)

        assertEquals(
            TenMinuteTimerStage.FINISHED,
            timer.stage
        )

        assertEquals(
            0,
            timer.remainingSeconds(700_000L)
        )
    }

    @Test
    fun timerDoesNotLoseTimeAfterReopening() {

        val saved = TenMinuteTimerState(
            stage = TenMinuteTimerStage.RUNNING,
            deadlineMs = 700_000L
        )

        assertEquals(
            300,
            saved.remainingSeconds(400_000L)
        )
    }

    @Test
    fun resetRestoresInitialState() {

        val timer = TenMinuteTimerState()
            .tap(100_000L)
            .reset()

        assertEquals(
            TenMinuteTimerStage.IDLE,
            timer.stage
        )

        assertEquals(
            600,
            timer.remainingSeconds(900_000L)
        )
    }
}
