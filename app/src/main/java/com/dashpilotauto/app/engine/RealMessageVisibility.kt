package com.dashpilotauto.app.engine

/** Only explicit outgoing semantics, never arbitrary chat history or composer text. */
object RealMessageVisibility {
    fun explicitOutgoingCount(lines: List<String>, body: String): Int {
        val expected = RouteLaunchProEngine.normalize(body)
        if (expected.isBlank()) return 0
        val allowed = setOf("tu: $expected", "you: $expected", "enviado: $expected", "sent: $expected")
        return lines.count { RouteLaunchProEngine.normalize(it) in allowed }
    }
}
