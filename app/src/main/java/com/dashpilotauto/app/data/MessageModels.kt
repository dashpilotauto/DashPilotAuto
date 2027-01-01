package com.dashpilotauto.app.data

import org.json.JSONObject
import java.util.Locale

enum class MessageStage(val label: String) {
    ARRIVE_STORE("Al llegar a tienda (antes de confirmar)"),
    AFTER_CONFIRM_ORDER("Después de confirmar la orden"),
    BEFORE_DELIVERY("Antes de entregar la orden"),
    QUICK_ONLY("Texto rápido (manual en burbuja)")
}

object DynamicMessageResolver {
    private val invalidCustomerExact = setOf(
        "cliente", "customer", "usuario", "user", "indicaciones", "directions",
        "direcciones", "llamar", "call", "mensaje", "message", "continuar",
        "continue", "aceptar", "accept", "rechazar", "decline", "enviar", "send",
        "recoger desde", "entrega para", "entregar a", "deliver to", "déjalo en la puerta",
        "dejar en la puerta", "leave at door", "hand it to me", "entregar en mano",
        "tienda", "restaurante", "dasher", "soporte", "support", "ayuda", "help"
    )

    private val invalidStoreExact = setOf(
        "tienda", "restaurante", "store", "merchant", "cliente", "customer",
        "indicaciones", "directions", "direcciones", "continuar", "aceptar",
        "rechazar", "buscando ofertas", "buscando ofertas.", "dashpilotauto"
    )

    fun sanitizeCustomerName(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = raw
            .replace(Regex("""^(entrega para|entregar a|deliver to|chat con|mensaje a|customer)[:\s-]*""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.isBlank()) return ""
        val low = cleaned.lowercase(Locale.getDefault())
        if (low in invalidCustomerExact) return ""
        if (low.startsWith("http") || low.startsWith("$") || low.contains("tx ") || low.contains("blvd") || low.contains("ave") || low.contains("st ")) return ""
        if (cleaned.any { it.isDigit() }) return ""
        if (cleaned.length !in 2..32) return ""

        val firstToken = cleaned.split(Regex("""\s+""")).firstOrNull()?.trim().orEmpty()
        if (firstToken.length < 2 || firstToken.lowercase(Locale.getDefault()) in invalidCustomerExact) return ""
        return firstToken.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
        }
    }

    fun sanitizeStoreName(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = raw
            .replace(Regex("""^(recoger desde|pick up from|pickup at)[:\s-]*""", RegexOption.IGNORE_CASE), "")
            .trim()
        if (cleaned.length !in 2..48) return ""
        val low = cleaned.lowercase(Locale.getDefault())
        if (low in invalidStoreExact) return ""
        if (low.startsWith("$") || low.startsWith("antes de") || low.startsWith("para llevar")) return ""
        return cleaned
    }

    fun resolve(
        templateBody: String,
        dynamicVarsEnabled: Boolean,
        rawCustomerName: String?,
        rawStoreName: String?
    ): String {
        if (!dynamicVarsEnabled) return templateBody.trim()

        val validCustomer = sanitizeCustomerName(rawCustomerName)
        val validStore = sanitizeStoreName(rawStoreName)

        var text = templateBody

        if (validCustomer.isNotEmpty()) {
            text = text.replace(Regex("""\{cliente\}""", RegexOption.IGNORE_CASE), validCustomer)
        } else {
            text = text.replace(Regex("""\s*\{cliente\}\s*,""", RegexOption.IGNORE_CASE), "")
            text = text.replace(Regex("""\s*\{cliente\}\s*""", RegexOption.IGNORE_CASE), " ")
        }

        if (validStore.isNotEmpty()) {
            text = text.replace(Regex("""\{tienda\}""", RegexOption.IGNORE_CASE), validStore)
        } else {
            // Sin nombre verificado el texto debe seguir siendo una frase completa.
            text = text.replace(Regex("""\b(en|de|del)\s+\{tienda\}""", RegexOption.IGNORE_CASE), "en el restaurante")
            text = text.replace(Regex("""\ba\s+\{tienda\}""", RegexOption.IGNORE_CASE), "al restaurante")
            text = text.replace(Regex("""\b(desde|hacia|con|por)\s+\{tienda\}""", RegexOption.IGNORE_CASE), "$1 el restaurante")
            text = text.replace(Regex("""\b(at|from|to)\s+\{tienda\}""", RegexOption.IGNORE_CASE), "$1 the restaurant")
            text = text.replace(Regex("""\s*\{tienda\}\s*""", RegexOption.IGNORE_CASE), " ")
        }

        text = text
            .replace(Regex("""\s+([,.;!?])"""), "$1")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()

        return text
    }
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
                body = "Hola {cliente}, ya llegué a {tienda} y estoy esperando tu orden. En cuanto esté lista voy en camino.",
                stage = MessageStage.ARRIVE_STORE,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1002L,
                title = "Orden recogida",
                body = "Hola {cliente}, ya recogí tu pedido en {tienda} y voy en camino hacia tu dirección. ¡Gracias!",
                stage = MessageStage.AFTER_CONFIRM_ORDER,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1003L,
                title = "Antes de entregar",
                body = "Hola {cliente}, ya llegué a tu ubicación y estoy dejando tu orden según tus indicaciones. ¡Que la disfrutes!",
                stage = MessageStage.BEFORE_DELIVERY,
                enabled = true
            ),
            QuickMessageTemplate(
                id = 1004L,
                title = "Solicitar código / acceso",
                body = "Hola {cliente}, estoy en la entrada. ¿Me podrías confirmar el código de acceso o portón por favor?",
                stage = MessageStage.QUICK_ONLY,
                enabled = true
            )
        )
    }
}
