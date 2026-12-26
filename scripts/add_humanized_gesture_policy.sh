set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

mkdir -p app/src/main/java/com/dashpilotauto/app/engine

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/HumanizedGesturePolicy.kt
package com.dashpilotauto.app.engine

import kotlin.random.Random

data class HumanGesturePlan(
    val preActionDelayMs: Long,
    val tapDurationMs: Long,
    val jitterX: Float,
    val jitterY: Float,
    val allowed: Boolean,
    val reason: String
)

object HumanizedGesturePolicy {
    private var lastActionTimestampMs: Long = 0L
    private var actionsInCurrentMinute: Int = 0
    private var minuteWindowStartMs: Long = 0L

    fun planAction(
        nowMs: Long = System.currentTimeMillis(),
        minActionsPerMinute: Int = 18,
        minCooldownMs: Long = 900L,
        userInteractingRecently: Boolean = false
    ): HumanGesturePlan {
        if (userInteractingRecently) {
            return HumanGesturePlan(
                preActionDelayMs = 0L,
                tapDurationMs = 0L,
                jitterX = 0f,
                jitterY = 0f,
                allowed = false,
                reason = "PAUSED_USER_INTERACTION"
            )
        }

        if (nowMs - minuteWindowStartMs >= 60_000L) {
            minuteWindowStartMs = nowMs
            actionsInCurrentMinute = 0
        }

        if (actionsInCurrentMinute >= minActionsPerMinute) {
            return HumanGesturePlan(
                preActionDelayMs = 0L,
                tapDurationMs = 0L,
                jitterX = 0f,
                jitterY = 0f,
                allowed = false,
                reason = "RATE_LIMIT_REACHED"
            )
        }

        val elapsedSinceLast = nowMs - lastActionTimestampMs
        if (lastActionTimestampMs > 0L && elapsedSinceLast < minCooldownMs) {
            return HumanGesturePlan(
                preActionDelayMs = 0L,
                tapDurationMs = 0L,
                jitterX = 0f,
                jitterY = 0f,
                allowed = false,
                reason = "COOLDOWN_ACTIVE"
            )
        }

        lastActionTimestampMs = nowMs
        actionsInCurrentMinute += 1

        val delayMs = Random.nextLong(420L, 1180L)
        val pressMs = Random.nextLong(55L, 125L)
        val jx = Random.nextDouble(-6.0, 6.0).toFloat()
        val jy = Random.nextDouble(-5.0, 5.0).toFloat()

        return HumanGesturePlan(
            preActionDelayMs = delayMs,
            tapDurationMs = pressMs,
            jitterX = jx,
            jitterY = jy,
            allowed = true,
            reason = "HUMANIZED_OK"
        )
    }
}
KTEOF

echo "Creado HumanizedGesturePolicy.kt correctamente."
