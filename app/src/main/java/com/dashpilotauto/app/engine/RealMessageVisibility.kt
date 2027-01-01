package com.dashpilotauto.app.engine

/** Only explicit outgoing semantics, never arbitrary chat history or composer text. */
object RealMessageVisibility {
    fun confirmedOutgoingCount(lines: List<String>, body: String): Int {
        val explicit = explicitOutgoingCount(lines, body)
        if (explicit > 0) return explicit
        val expected = RouteLaunchProEngine.normalize(body)
        if (expected.isBlank()) return 0
        val normalized = lines.map(RouteLaunchProEngine::normalize).filter { it.isNotBlank() }
        val sent = Regex("""^(?:enviado (?:el )?(?:justo ahora|ahora mismo|hace .+)|sent (?:just now|now|.+ ago))$""")
        return normalized.indices.count { i ->
            val line = normalized[i]
            (line == expected && normalized.getOrNull(i + 1)?.let(sent::matches) == true) ||
                listOf(" ", ", ", " · ").any { sep ->
                    line.startsWith(expected + sep) && sent.matches(line.drop(expected.length + sep.length))
                }
        }
    }

    private val failure = Regex("""^(?:mensaje )?(?:no enviado|no se (?:pudo )?envi(?:o|ar).*|error al enviar.*|not (?:sent|delivered).*|(?:message )?failed to send.*|couldn't send.*|(?:toca|tap) (?:para reintentar|to retry).*)$""")

    /**
     * El chat de DoorDash no siempre añade "Tú:" o "Enviado". Tras pulsar Enviar, que el mismo borrador
     * pase a ser un texto nuevo no editable es la evidencia del envío; el historial previo no cuenta.
     */
    fun appearedAfterSend(visibleBefore: Int, lines: List<String>, body: String): Boolean =
        visibleBefore >= 0 && lines.none { failure.matches(RouteLaunchProEngine.normalize(it)) } &&
            outgoingOrSentInChatCount(lines, body) > visibleBefore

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
