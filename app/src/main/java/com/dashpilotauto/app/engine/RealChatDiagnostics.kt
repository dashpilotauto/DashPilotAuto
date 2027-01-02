package com.dashpilotauto.app.engine

/**
 * Describe los botones de una pantalla donde no se reconoció el chat: solo nombres internos de
 * DoorDash y palabras de una lista fija. Nunca textos, nombres de clientes ni direcciones.
 */
object RealChatDiagnostics {
    data class Button(val resourceId: String, val text: String, val description: String)

    private val words = listOf("chat", "message", "mensaje", "send", "enviar", "call", "llamar", "text")
    private val safeId = Regex("[A-Za-z0-9_.\\-]{1,60}")
    private val digits = Regex("[0-9]{3,}")

    fun describe(buttons: List<Button>): String = buttons.map { b ->
        val name = b.resourceId.substringAfterLast('/')
            .takeIf(safeId::matches)?.replace(digits, "#") ?: if (b.resourceId.isBlank()) "-" else "?"
        val labels = (b.text + " " + b.description).lowercase(java.util.Locale.ROOT).split(Regex("[^\\p{L}]+"))
        val found = words.filter { it in labels }.joinToString("+")
        "$name[t=${if (b.text.isBlank()) 0 else 1},d=${if (b.description.isBlank()) 0 else 1}" +
            (if (found.isEmpty()) "" else ",w=$found") + "]"
    }.distinct().take(30).joinToString(" ")
}
