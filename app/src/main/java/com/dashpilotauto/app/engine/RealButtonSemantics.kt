package com.dashpilotauto.app.engine

/** Shared recognition and action labels; no coordinate or resource-id guesses. */
object RealButtonSemantics {
    private val acceptLabel = Regex("""(?:accept|aceptar)(?:[ ,·:]+(?:\d{1,2}:\d{2}|\d{1,2}s|\(\d{1,2}\)))?""")
    private val declineLabel = setOf("decline", "rechazar")
    fun isAccept(value: String): Boolean = acceptLabel.matches(RouteLaunchProEngine.normalize(value))
    fun isDecline(value: String): Boolean = RouteLaunchProEngine.normalize(value) in declineLabel

    private val entryLabels = setOf("mensaje", "mensajes", "message", "messages", "chat",
        "mensaje al cliente", "message customer", "chat with customer", "contactar cliente",
        "chat con el cliente", "chat con cliente", "customer chat", "contact customer",
        "enviar mensaje al cliente", "send message to customer", "enviar un mensaje al cliente", "message the customer", "text customer")
    private val sendLabels = setOf("enviar", "send", "enviar mensaje", "send message", "enviar chat", "send chat")
    private val entryIds = setOf("chat_button", "message_button", "customer_chat_button", "customer_message_button",
        "button_chat", "button_message", "chat_customer", "message_customer", "contact_customer_chat",
        "customer_chat", "customer_message", "chat_icon", "message_icon")
    private val sendIds = setOf("send_button", "button_send", "send_message_button", "message_send_button",
        "send_message", "chat_send_button", "send_icon")
    private fun id(value: String) = value.substringAfterLast("/")
        .replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase(java.util.Locale.ROOT)
    fun isChatEntry(value: String) = RouteLaunchProEngine.normalize(value) in entryLabels
    fun isChatSend(value: String) = RouteLaunchProEngine.normalize(value) in sendLabels
    fun isEntryId(value: String) = id(value) in entryIds
    fun isSendId(value: String) = id(value) in sendIds

    // Walk only a bounded chain inside the current visible tree.
    // Duplicate descriptions/child labels collapse to the same action node.
    fun <T : Any> targets(nodes: List<T>, matches: (T) -> Boolean,
                         parent: (T) -> T?, canClick: (T) -> Boolean,
                         maxDepth: Int = 3): List<T> {
        val available = nodes.toHashSet()
        return nodes.filter(matches).mapNotNull { label ->
            var current: T? = label
            var result: T? = null
            for (i in 0..maxDepth.coerceIn(0, 3)) {
                val node = current ?: break
                if (node !in available) break
                // Never resolve the entire window root as a button.
                if (parent(node) == null) break
                if (canClick(node)) { result = node; break }
                current = parent(node)
            }
            result
        }.distinct()
    }
}
