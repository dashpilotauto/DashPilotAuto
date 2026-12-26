package com.dashpilotauto.app.engine

enum class TenMinuteTimerStage {
    IDLE,
    RUNNING,
    PAUSED,
    FINISHED
}

data class TenMinuteTimerState(
    val stage: TenMinuteTimerStage =
        TenMinuteTimerStage.IDLE,

    val deadlineMs: Long = 0L,

    val pausedRemainingMs: Long = 600_000L
) {

    fun remainingMs(nowMs: Long): Long {

        return when (stage) {

            TenMinuteTimerStage.IDLE ->
                600_000L

            TenMinuteTimerStage.RUNNING ->
                (deadlineMs - nowMs)
                    .coerceIn(0L, 600_000L)

            TenMinuteTimerStage.PAUSED ->
                pausedRemainingMs
                    .coerceIn(0L, 600_000L)

            TenMinuteTimerStage.FINISHED ->
                0L
        }
    }

    fun remainingSeconds(nowMs: Long): Int {

        return (
            (remainingMs(nowMs) + 999L) / 1000L
        ).toInt()
    }

    fun resolve(nowMs: Long): TenMinuteTimerState {

        return if (
            stage == TenMinuteTimerStage.RUNNING &&
            remainingMs(nowMs) <= 0L
        ) {
            TenMinuteTimerState(
                stage = TenMinuteTimerStage.FINISHED,
                pausedRemainingMs = 0L
            )
        } else {
            this
        }
    }

    fun tap(nowMs: Long): TenMinuteTimerState {

        val current = resolve(nowMs)

        return when (current.stage) {

            TenMinuteTimerStage.IDLE ->
                TenMinuteTimerState(
                    stage = TenMinuteTimerStage.RUNNING,
                    deadlineMs = nowMs + 600_000L
                )

            TenMinuteTimerStage.RUNNING ->
                TenMinuteTimerState(
                    stage = TenMinuteTimerStage.PAUSED,
                    pausedRemainingMs =
                        current.remainingMs(nowMs)
                )

            TenMinuteTimerStage.PAUSED ->
                if (current.pausedRemainingMs > 0L) {
                    TenMinuteTimerState(
                        stage =
                            TenMinuteTimerStage.RUNNING,
                        deadlineMs =
                            nowMs +
                            current.pausedRemainingMs
                                .coerceIn(0L, 600_000L)
                    )
                } else {
                    TenMinuteTimerState(
                        stage =
                            TenMinuteTimerStage.FINISHED
                    )
                }

            TenMinuteTimerStage.FINISHED ->
                TenMinuteTimerState()
        }
    }

    fun reset(): TenMinuteTimerState {
        return TenMinuteTimerState()
    }
}
