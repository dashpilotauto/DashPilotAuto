package com.dashpilotauto.app.engine

import java.util.Locale

data class StorePickupContext(
    val customerName: String,
    val itemsSummaryText: String?,
    val dueTimeText: String?,
    val hasVipTipOrRatingNote: Boolean,
    val hasChatOrCallIndicators: Boolean,
    val sessionKey: String
)

object StorePickupScreenDetector {

    fun detect(texts: List<String>): StorePickupContext? {
        if (texts.isEmpty()) return null
        val lowerAll = texts.joinToString(" ").lowercase(Locale.US)

        val hasOrderForHeader = lowerAll.contains("orden para") || lowerAll.contains("order for")
        val hasItemsSection = Regex("""\b\d+\s*(art[íi]culos?|items?)\b""").containsMatchIn(lowerAll) ||
            lowerAll.contains("comenzar retiro") ||
            lowerAll.contains("start pickup") ||
            lowerAll.contains("arrived at store") ||
            lowerAll.contains("llegaste a tiempo")

        if (!hasOrderForHeader && !hasItemsSection) return null

        var customerName: String? = null
        for (i in texts.indices) {
            val t = texts[i].trim().lowercase(Locale.US)
            if (t == "orden para" || t == "order for" || t.startsWith("orden para ") || t.startsWith("order for ")) {
                if (t.startsWith("orden para ") && t.length > "orden para ".length) {
                    customerName = texts[i].substringAfter("orden para", "").substringAfter("Orden para", "").trim()
                } else if (t.startsWith("order for ") && t.length > "order for ".length) {
                    customerName = texts[i].substringAfter("order for", "").substringAfter("Order for", "").trim()
                } else if (i + 1 < texts.size) {
                    val candidate = texts[i + 1].trim()
                    if (candidate.isNotBlank() && !candidate.lowercase(Locale.US).startsWith("la orden incluye")) {
                        customerName = candidate
                    }
                }
                break
            }
        }

        val resolvedName = customerName?.takeIf { it.isNotBlank() } ?: "cliente"
        val itemsLine = texts.firstOrNull { line ->
            Regex("""\b\d+\s*(art[íi]culos?|items?)\b""").containsMatchIn(line.lowercase(Locale.US))
        }
        val dueTimeLine = texts.firstOrNull { line ->
            val l = line.lowercase(Locale.US)
            l.contains("para llevar") || l.contains("pickup by") || Regex("""\b\d{1,2}:\d{2}\s*(a\.?\s*m\.?|p\.?\s*m\.?)?\b""").containsMatchIn(l)
        }
        val hasVipNote = lowerAll.contains("haz que esta entrega cuente") ||
            lowerAll.contains("propinas y calificaciones") ||
            lowerAll.contains("higher tips")

        val hasChatOrCall = lowerAll.contains("mensaje") ||
            lowerAll.contains("message") ||
            lowerAll.contains("chat") ||
            lowerAll.contains("llamar") ||
            lowerAll.contains("call") ||
            hasOrderForHeader

        val key = "${resolvedName.lowercase(Locale.US)}|${dueTimeLine.orEmpty().lowercase(Locale.US)}|${itemsLine.orEmpty().lowercase(Locale.US)}"
        return StorePickupContext(
            customerName = resolvedName,
            itemsSummaryText = itemsLine,
            dueTimeText = dueTimeLine,
            hasVipTipOrRatingNote = hasVipNote,
            hasChatOrCallIndicators = hasChatOrCall,
            sessionKey = key
        )
    }

    fun buildEmotionalArrivalMessage(template: String, customerName: String): String {
        val cleanName = customerName.trim().ifBlank { "cliente" }
        return template.replace("{nombre}", cleanName, ignoreCase = true)
    }
}

private fun resolveCustomerName(rawName: String?, fallbackText: String? = null): String {
    val blocked = setOf(
        "sin detectar", "cliente no detectado", "cliente plano norte",
        "plano norte", "plano", "dallas", "la orden incluye", "bebida",
        "instrucciones de estacionamiento", "a la llegada",
        "instrucciones de recolección", "protección contra demoras",
        "comenzar retiro", "orden para", "order for", "verdadero", "falso"
    )

    fun isValidName(candidate: String): Boolean {
        val t = candidate.trim()
        if (t.length < 2 || t.length > 42) return false
        val low = t.lowercase()
        if (
            low in blocked ||
            low.startsWith("cliente plano") ||
            low.startsWith("cliente no detectado") ||
            low.endsWith(" artículos") ||
            low.endsWith(" artículo")
        ) return false
        if (t.contains("$") || t.any { it.isDigit() }) return false
        return t.any { it.isLetter() }
    }

    val combined = listOfNotNull(rawName, fallbackText).joinToString("\n")
    val patterns = listOf(
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:orden\s+para|order\s+for)\s*[\r\n]+\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})"""),
        Regex("""(?im)(?:cliente|customer)\s*[:\-]?\s*([A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+(?:\s+[A-ZÁÉÍÓÚÑa-zA-ZÁÉÍÓÚáéíóúñÑ'\-]+){0,2})""")
    )

    for (rx in patterns) {
        val m = rx.find(combined)
        if (m != null) {
            val found = m.groupValues[1].trim()
            if (isValidName(found)) return found
        }
    }

    val direct = rawName?.trim().orEmpty()
    if (isValidName(direct)) return direct

    return "Sin detectar"
}

