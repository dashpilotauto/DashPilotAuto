package com.dashpilotauto.app.data

import org.json.JSONObject

enum class MessageStage(val label: String) {
    ARRIVE_STORE("Al llegar a tienda (antes de confirmar)"),
    AFTER_CONFIRM_ORDER("Después de confirmar la orden"),
    BEFORE_DELIVERY("Antes de entregar la orden"),
    QUICK_ONLY("Texto rápido (manual en burbuja)")
}

data class QuickMessageTemplate(
    val id: Long,
    val title: String,
    val body: String,
    val stage: MessageStage,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("body", body)
        put("stage", stage.name)
        put("enabled", enabled)
    }

    companion object {
        fun fromJson(obj: JSONObject): QuickMessageTemplate? {
            return try {
                val title = obj.optString("title", "").trim()
                val body = obj.optString("body", "").trim()
                if (title.isBlank() || body.isBlank()) return null
                val stageName = obj.optString("stage", MessageStage.QUICK_ONLY.name)
                val parsedStage = MessageStage.entries.firstOrNull { it.name == stageName } ?: MessageStage.QUICK_ONLY
                QuickMessageTemplate(
                    id = obj.optLong("id", System.currentTimeMillis()),
                    title = title,
                    body = body,
                    stage = parsedStage,
                    enabled = obj.optBoolean("enabled", true)
                )
            } catch (_: Exception) {
                null
            }
        }

        fun defaults(): List<QuickMessageTemplate> = listOf(
            QuickMessageTemplate(
                id = 1001L,
                title = "Llegando a tienda",
                body = "Hola, ya llegué al restaurante y estoy esperando tu orden. En cuanto esté lista voy en camino.",
                stage = MessageStage.ARRIVE_STORE,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1002L,
                title = "Orden recogida",
                body = "Ya recogí tu pedido y voy en camino hacia tu dirección. ¡Gracias por tu paciencia!",
                stage = MessageStage.AFTER_CONFIRM_ORDER,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1003L,
                title = "Antes de entregar",
                body = "Ya llegué a tu ubicación y estoy dejando tu orden según tus indicaciones. ¡Que la disfrutes!",
                stage = MessageStage.BEFORE_DELIVERY,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1004L,
                title = "Solicitar código / acceso",
                body = "Hola, estoy en la entrada. ¿Me podrías confirmar el código de acceso o portón por favor?",
                stage = MessageStage.QUICK_ONLY,
                enabled = true
            )
        )
    }
}
