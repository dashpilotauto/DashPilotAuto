package com.dashpilotauto.app.engine

/** Only explicit outgoing semantics, never arbitrary chat history or composer text. */
object RealMessageVisibility {
    fun explicitOutgoingCount(lines: List<String>, body: String): Int {
        val expected = RouteLaunchProEngine.normalize(body)
        if (expected.isBlank()) return 0
        val allowed = setOf("tu: $expected", "you: $expected", "enviado: $expected", "sent: $expected")
        return lines.count { RouteLaunchProEngine.normalize(it) in allowed }
    }

    /**
     * Reconocimiento real para DoorDash (que no siempre añade prefijo "Tú:" en accesibilidad):
     * cuenta coincidencias explícitas y también burbujas no editables cuyo texto normalizado coincide.
     */
    fun outgoingOrSentInChatCount(lines: List<String>, body: String): Int {
        val expected = RouteLaunchProEngine.normalize(body)
        if (expected.isBlank()) return 0
        val explicit = explicitOutgoingCount(lines, body)
        if (explicit > 0) return explicit
        return lines.count { line ->
            val n = RouteLaunchProEngine.normalize(line)
            n == expected || n.startsWith("$expected ") || n.endsWith(" $expected")
        }
    }
}
