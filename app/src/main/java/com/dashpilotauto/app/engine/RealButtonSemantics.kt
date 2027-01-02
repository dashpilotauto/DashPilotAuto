package com.dashpilotauto.app.engine

/** Shared recognition and action labels; no coordinate or resource-id guesses. */
object RealButtonSemantics {
    fun isAccept(value: String): Boolean = DoorDashLabels.accept(value)
    fun isDecline(value: String): Boolean = DoorDashLabels.decline(value)
    private val entryLabels = setOf("mensaje", "mensajes", "message", "messages", "chat",
        "mensaje al cliente", "message customer", "chat with customer", "contactar cliente",
        "chat con el cliente", "chat con cliente", "customer chat", "contact customer",
        "enviar mensaje al cliente", "send message to customer", "enviar un mensaje al cliente", "message the customer", "text customer", "text the customer", "message your customer", "chat with your customer",
        "enviar mensaje a tu cliente", "mensaje para el cliente", "chatear con el cliente",
        "enviar un mensaje a tu cliente", "abrir chat", "open chat", "mensaje a tu cliente", "escribir al cliente", "chat con tu cliente", "enviar mensaje al consumidor",
        "abrir chat con el cliente", "open customer chat", "text your customer", "message recipient")
    private val sendLabels = setOf("enviar", "send", "enviar mensaje", "send message", "enviar chat", "send chat",
        "send a message", "enviar un mensaje", "send text message", "enviar mensaje de texto",
        "botón enviar", "send button", "boton enviar", "enviar, boton", "send, button", "enviar texto", "enviar este mensaje", "send text", "send this message")
    private val entryIds = setOf("chat_button", "message_button", "customer_chat_button", "customer_message_button",
        "button_chat", "button_message", "chat_customer", "message_customer", "contact_customer_chat",
        "customer_chat", "customer_message", "chat_icon", "message_icon", "btn_chat", "btn_message", "ic_chat", "ic_message",
        "chat_with_customer", "message_customer_button", "customer_chat_icon", "customer_message_icon", "message_customer_icon", "chat_customer_button",
        "contact_customer_message", "customer_chat", "chat_cta", "chat_icon_button")
    private val sendIds = setOf("send_button", "button_send", "send_message_button", "message_send_button",
        "send_message", "chat_send_button", "send_icon", "btn_send", "ic_send", "btn_send_message",
        "send_message_icon", "message_send", "chat_send", "send_message_btn", "send_btn", "send_message_icon_button", "send_icon_button", "send_message_cta",
        "chat_send_message_button", "message_send_icon", "send_chat_message", "message_input_send")
    private val camel = Regex("([a-z])([A-Z])")
    private fun id(value: String) = value.substringAfterLast("/")
        .replace(camel, "$1_$2").lowercase(java.util.Locale.ROOT)
    fun isChatEntry(value: String) = DoorDashLabels.clean(value) in entryLabels
    fun isChatSend(value: String) = DoorDashLabels.clean(value) in sendLabels
    fun isEntryId(value: String) = id(value) in entryIds
    fun isSendId(value: String) = id(value) in sendIds

    // Explicit resource roles override only shared entry/send wording.
    fun chatRoleMatches(labels: List<String>, resourceId: String, send: Boolean, orderScreen: Boolean): Boolean {
        if (forbiddenChatTarget(labels + resourceId.substringAfterLast('/'))) return false
        val entryId = isEntryId(resourceId)
        val sendId = isSendId(resourceId)
        if (entryId && sendId) return false
        if (entryId) return !send && orderScreen
        if (sendId) return send && !orderScreen
        val shared = labels.any { DoorDashLabels.clean(it) in setOf("enviar mensaje", "send message", "enviar un mensaje", "send a message") }
        return if (send) !orderScreen && labels.any(::isChatSend) && !labels.any(::isChatEntry)
        else orderScreen && (labels.any(::isChatEntry) || shared)
    }

    private val chatWords = setOf("chat", "message", "messages", "messaging")
    private val menuWords = setOf("nav", "navigation", "tab", "inbox", "menu", "dasher", "support", "help", "send")

    /**
     * DoorDash real puede nombrar el botón de otra forma y dejarlo sin texto. Solo sirve para abrir
     * el chat desde un pedido; antes de escribir se sigue verificando el cliente de la conversación.
     */
    fun chatIdFallback(labels: List<String>, resourceId: String, send: Boolean, orderScreen: Boolean): Boolean {
        if (send || !orderScreen || isSendId(resourceId)) return false
        val words = id(resourceId).split(Regex("[^a-z0-9]+"))
        if (words.none { it in chatWords } || words.any { it in menuWords }) return false
        return !forbiddenChatTarget(labels + words.joinToString(" "))
    }

    fun forbiddenChatTarget(labels: List<String>): Boolean = labels.any { DoorDashLabels.unrelated(it) }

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
