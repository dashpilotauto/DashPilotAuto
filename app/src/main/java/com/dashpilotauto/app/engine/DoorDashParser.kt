package com.dashpilotauto.app.engine

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import java.util.Locale
import java.util.UUID

object DoorDashParser {

    private val currencyRegex = Regex("""\$\s*(\d+(?:\.\d{1,2})?)""")
    private val clockTimeRegex = Regex("""\b\d{1,2}:\d{2}(?::\d{2})?\s*(?:a\.?\s*m\.?|p\.?\s*m\.?)?\b""", RegexOption.IGNORE_CASE)
    private val milesRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:mi|miles?)\b""", RegexOption.IGNORE_CASE)
    private val minutesRegex = Regex("""(\d+)\s*(?:min|mins?|minutes?)\b""", RegexOption.IGNORE_CASE)
    private val stopsRegex = Regex("""(\d+)\s*(?:paradas?|stops?)\b""", RegexOption.IGNORE_CASE)
    private val arPairRegex = Regex("""(\d{1,3})\s*%\s*(?:->|→|to|a)\s*(\d{1,3})\s*%""")
    private val futureArRegex = Regex(
        """(?:[ií]ndice|tasa|porcentaje) de aceptaci[oó]n\s+(?:pasar[aá]|bajar[aá]|cambiar[aá]|ser[aá])\s+(?:a|al|de|del)?\s*(\d{1,3})\s*%""" +
            """|acceptance rate\s+(?:will|would)\s+(?:drop|go|change|decrease|be|fall|become)\s*(?:down\s+)?(?:to)?\s*(\d{1,3})\s*%""",
        RegexOption.IGNORE_CASE)
    private val singleArRegex = Regex("""(\d{1,3})\s*%""")
    private val gateHashStarRegex = Regex("""[#*]\s*[A-Za-z0-9]{2,8}#?""")
    private val gateDigitRegex = Regex("""\b\d{3,8}#?\b""")
    private val unitRegex = Regex(
        """\b(?:apt|apartment|unit|bldg|building|suite|ste|edif|edificio)\s*#?\s*([A-Za-z0-9-]+)\b""",
        RegexOption.IGNORE_CASE
    )

    // Avisos de la tarjeta que aparecen junto al pago y que no son el nombre de la tienda.
    // Una tienda mal leída impide confirmar la aceptación y, después, enviar los mensajes.
    private val offerCardNotice = Regex(
        """^(?:""" +
            """(?:entregar|entrega|deliver|delivery|dropoff|drop off|recoger|recogida|pick ?up)\s+(?:antes|para|by|before)\b.*""" +
            """|(?:total\s+)?(?:garantizado|guaranteed)(?:\s+(?:total|minimo|minimum|incl.*))?""" +
            """|(?:el\s+)?total\s+(?:sera|puede|podria|may|will|could|estimado|estimated)\b.*""" +
            """|(?:est\.?|estimated|estimado)\s+total""" +
            """|\d+\s*(?:s|seg|sec|secs|segundos?|seconds?)?""" +
            """|(?:pedido|orden|order)\s+para llevar""" +
            """|entregas?|deliver(?:y|ies)|(?:nueva|nuevo|new)\s+(?:oferta|entrega|pedido|orden|order|offer|delivery)\b.*""" +
            """|(?:red card|tarjeta roja)\b.*""" +
            """|(?:restaurant|store|restaurante|tienda)\s+(?:pickup|recogida)""" +
            """|(?:aceptar|accept|rechazar|decline)(?:\s+(?:order|offer|oferta|pedido|orden|entrega|delivery))?""" +
            """|filtros?|filters?|menu|mapa|map|ayuda|help|ajustes|settings|seguridad|safety|atras|back|volver|cerrar|close""" +
            """|(?:mi ubicacion|my location|recenter|recentrar|centrar mapa|ver mapa|view map|abrir menu|open menu)""" +
            """)[.:]?$"""
    )

    data class SpatialTextNode(
        val text: String,
        val rect: Rect
    )

    fun collectSpatialTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val nodes = ArrayList<SpatialTextNode>(96)
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            try {
                val visible = current.isVisibleToUser
                val raw = (current.text?.toString() ?: current.contentDescription?.toString()).orEmpty().trim()
                if (visible && raw.isNotEmpty()) {
                    val r = Rect()
                    current.getBoundsInScreen(r)
                    if (!r.isEmpty) {
                        nodes.add(SpatialTextNode(raw, r))
                    }
                }
                val count = current.childCount
                for (i in 0 until count) {
                    current.getChild(i)?.let { queue.add(it) }
                }
            } catch (_: Exception) {}
        }
        if (nodes.isEmpty()) return emptyList()

        val sorted = nodes.sortedWith(compareBy<SpatialTextNode> { it.rect.top / 36 }.thenBy { it.rect.left })
        val merged = ArrayList<String>(sorted.size)
        var lastBottom = Int.MIN_VALUE
        val currentRow = ArrayList<String>()

        for (item in sorted) {
            if (lastBottom == Int.MIN_VALUE || kotlin.math.abs(item.rect.centerY() - lastBottom) <= 42) {
                if (currentRow.none { it.equals(item.text, ignoreCase = true) }) {
                    currentRow.add(item.text)
                }
                lastBottom = if (lastBottom == Int.MIN_VALUE) item.rect.centerY() else (lastBottom + item.rect.centerY()) / 2
            } else {
                merged.add(currentRow.joinToString(" "))
                currentRow.clear()
                currentRow.add(item.text)
                lastBottom = item.rect.centerY()
            }
        }
        if (currentRow.isNotEmpty()) {
            merged.add(currentRow.joinToString(" "))
        }
        return merged
    }

    fun parseOffer(texts: List<String>): ParsedOffer? {
        if (texts.isEmpty()) return null

        val sanitizedTexts = texts
            .map { line ->
                clockTimeRegex.replace(line, " ")
                    .replace(Regex("""\s{2,}"""), " ")
                    .trim()
            }
            .filter { it.isNotEmpty() }

        if (sanitizedTexts.isEmpty()) return null

        val joined = sanitizedTexts.joinToString(" ")
        val lower = joined.lowercase(Locale.US)

        val excludedContexts = listOf(
            "confirmas que quieres rechazar",
            "confirm you want to decline",
            "confirmar rechazo",
            "orden para",
            "order for",
            "comenzar retiro",
            "start pickup",
            "escribe un mensaje",
            "type a message"
        )

        if (excludedContexts.any { lower.contains(it) }) {
            return null
        }

        // Fuente central de lectura de métricas.
        val metrics = OfferMetricsParser.parse(sanitizedTexts)

        val payout = metrics.payout
        val miles = metrics.miles
        val minutes = metrics.estimatedMinutes

        if (payout == null && miles == null && minutes == null) {
            return null
        }

        // Compatibilidad con el modelo anterior.
        val stops = metrics.stopsCount ?: 1

        val isStacked =
            (metrics.ordersCount ?: 0) >= 2 ||
                    lower.contains("stacked") ||
                    lower.contains("varias entregas") ||
                    lower.contains("pedido doble") ||
                    lower.contains("orden doble") ||
                    lower.contains("double order")

        val hasApt =
            unitRegex.containsMatchIn(joined) ||
                    lower.contains("apartment") ||
                    lower.contains("apartamento") ||
                    lower.contains("bldg") ||
                    lower.contains("building")

        val merchantLabelRegex = Regex(
            """^(?:tienda|restaurante|comercio|store|merchant|restaurant)\s*:\s*(.+)$""",
            RegexOption.IGNORE_CASE
        )

        val explicitMerchant = sanitizedTexts
            .firstNotNullOfOrNull { line ->
                merchantLabelRegex.matchEntire(line)
                    ?.groupValues?.getOrNull(1)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
            .orEmpty()

        val addressLabelRegex = Regex(
            """^(?:dirección|direccion|address|delivery address)\s*:\s*(.+)$""",
            RegexOption.IGNORE_CASE
        )

        val explicitAddress = sanitizedTexts
            .firstNotNullOfOrNull { line ->
                addressLabelRegex.matchEntire(line)
                    ?.groupValues?.getOrNull(1)
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
            }
            .orEmpty()

        val streetRegex = Regex(
            """\b\d{1,6}\s+[A-Za-z0-9.\s'#-]+(?:St|Ave|Avenue|Rd|Road|Blvd|Dr|Drive|Ln|Lane|Way|Pkwy|Hwy|Ct|Cir|Pl|Trl|TX)\b""",
            RegexOption.IGNORE_CASE
        )
        val address = explicitAddress.ifBlank {
            sanitizedTexts.firstOrNull { line ->
                line.length in 6..95 &&
                    (streetRegex.containsMatchIn(line) || line.contains(", TX", ignoreCase = true)) &&
                    !line.contains("este dash", ignoreCase = true)
            }.orEmpty()
        }

        val uiNoiseExact = setOf(
            "aceptar", "accept", "rechazar", "decline", "nueva oferta", "new offer",
            "nueva entrega", "new delivery", "incl. propinas", "incl. tips",
            "punto de entrega al cliente", "customer dropoff", "delivery",
            "pedido estándar", "standard order", "ver detalles", "view details",
            "recogida", "pickup", "entregar", "dropoff", "doordash"
        )
        // DoorDash muestra la tienda debajo del pago; lo anterior son controles del mapa.
        val firstPay = sanitizedTexts.indexOfFirst { currencyRegex.containsMatchIn(it) && !it.startsWith("+") }
        val merchantLines = if (firstPay < 0) sanitizedTexts
            else sanitizedTexts.drop(firstPay + 1) + sanitizedTexts.take(firstPay)
        val merchant = explicitMerchant.ifBlank {
            merchantLines.firstOrNull { line ->
                val clean = line.trim()
                val low = clean.lowercase(Locale.US)
                clean != address &&
                    // Dos tiendas ("A + B") caben en una sola línea más larga.
                    clean.length in 2..(if (" + " in clean) 96 else 48) &&
                    low !in uiNoiseExact &&
                    !offerCardNotice.matches(RouteLaunchProEngine.normalize(clean)) &&
                    !clean.startsWith("$") &&
                    !clean.startsWith("+") &&
                    !low.contains("este dash") &&
                    !low.contains("this dash") &&
                    !low.contains("incl. prop") &&
                    !low.contains("incl. tip") &&
                    !low.contains("pago elevado") &&
                    !low.contains("high paying") &&
                    !low.contains("mucha demanda") &&
                    !low.contains("high demand") &&
                    !low.contains("varias entregas") &&
                    !low.contains("multiple deliveries") &&
                    !Regex("""^(?:retirar|recoger|pick up)\s+\d+\s+(?:ordenes|órdenes|pedidos|orders)""", RegexOption.IGNORE_CASE).containsMatchIn(clean) &&
                    !low.contains("platinum") &&
                    !low.contains("paradas") &&
                    !low.contains("stops") &&
                    !low.contains("artículos") &&
                    !low.contains("items") &&
                    !low.contains("entrega al cliente") &&
                    !low.contains("en tu ruta") &&
                    !low.contains("on your route") &&
                    !Regex("""^\d+(?:[.,]\d+)?\s*(?:mi|miles?|millas?|min|mins?|minutos?)\b""", RegexOption.IGNORE_CASE).containsMatchIn(clean) &&
                    !streetRegex.containsMatchIn(clean)
            }.orEmpty()
        }

        val badge = sanitizedTexts.firstOrNull { line ->
            val normalized = line.lowercase(Locale.US)

            normalized.contains("platinum") ||
                    normalized.contains("mucha demanda") ||
                    normalized.contains("boost")
        }

        // No inventamos datos individuales de cada pedido.
        val legs = if (metrics.ordersCount == 1 && !isStacked) {
            listOf(
                OfferLeg(
                    merchantName = merchant.ifBlank { null },
                    payout = payout,
                    distanceMiles = miles,
                    estimatedMinutes = minutes,
                    isApartmentOrBuilding = hasApt
                )
            )
        } else {
            emptyList()
        }

        val fingerprintSource = listOf(
            payout?.toString().orEmpty(),
            miles?.toString().orEmpty(),
            minutes?.toString().orEmpty(),
            merchant.lowercase(Locale.US),
            address.lowercase(Locale.US),
            metrics.stopsCount?.toString().orEmpty(),
            metrics.ordersCount?.toString().orEmpty()
        ).joinToString("|")

        val fingerprint = UUID.nameUUIDFromBytes(
            fingerprintSource.toByteArray(Charsets.UTF_8)
        ).toString().take(16)

        return ParsedOffer(
            fingerprint = fingerprint,
            totalPayout = payout,
            totalMiles = miles,
            estimatedMinutes = minutes,
            isStacked = isStacked,
            legs = legs,
            hasApartmentOrBuilding = hasApt,
            rawTexts = texts,
            merchantName = merchant,
            addressLine = address,
            stopsCount = stops,
            badgeLabel = badge,
            mapZoneTitle = "",
            mapSurgeLabel = null,
            reportedStopsCount = metrics.stopsCount,
            reportedOrdersCount = metrics.ordersCount
        )
    }

    fun parseArProjection(texts: List<String>): ArProjection? {
        if (texts.isEmpty()) return null
        val joined = texts.joinToString(" ")
        val pair = arPairRegex.find(joined)
        if (pair != null) {
            val curr = pair.groupValues.getOrNull(1)?.toIntOrNull()
            val proj = pair.groupValues.getOrNull(2)?.toIntOrNull()
            return ArProjection(curr, proj, pair.value)
        }
        // "Tu índice de aceptación pasará a 34%" / "Your acceptance rate will drop to 34%".
        futureArRegex.find(joined)?.let {
            return ArProjection(null, it.groupValues.drop(1).firstOrNull { v -> v.isNotEmpty() }?.toIntOrNull(), it.value)
        }
        val lower = joined.lowercase(Locale.US)
        if (lower.contains("no reduce el índice de aceptación") || lower.contains("won't lower your acceptance rate")) {
            val single = singleArRegex.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull()
            return ArProjection(single, single, texts.firstOrNull { it.contains("%") } ?: "No reduce AR")
        }
        return null
    }

    fun extractDeliveryIntel(texts: List<String>): ExtractedDeliveryIntel {
        if (texts.isEmpty()) {
            return ExtractedDeliveryIntel(null, null, emptyList(), null, false)
        }
        val joined = texts.joinToString(" | ")
        val lower = joined.lowercase(Locale.US)

        val addressLine = texts.firstOrNull { line ->
            val l = line.lowercase(Locale.US)
            (l.contains(", tx") || Regex("""\b\d{2,5}\s+[A-Za-z0-9\s]+\b""").containsMatchIn(line)) &&
                !l.contains("artículos") &&
                !l.contains("para llevar")
        }

        val unitMatch = unitRegex.find(joined)?.value?.trim()
        val hashCodes = gateHashStarRegex.findAll(joined).map { it.value.trim() }.toList()
        val hasAccessContext = lower.contains("gate") || lower.contains("portón") || lower.contains("porton") ||
            lower.contains("code") || lower.contains("código") || lower.contains("codigo") ||
            lower.contains("pin") || lower.contains("callbox") || lower.contains("buzzer") ||
            lower.contains("acceso") || lower.contains("keypad") || lower.contains("entry")

        val digitCodes = if (hasAccessContext) {
            gateDigitRegex.findAll(joined).map { it.value.trim() }.toList()
        } else {
            emptyList()
        }

        val allCodes = (hashCodes + digitCodes).distinct()
        val isMaze = unitMatch != null ||
            allCodes.isNotEmpty() ||
            lower.contains("apt") ||
            lower.contains("bldg") ||
            lower.contains("building") ||
            lower.contains("complejo") ||
            lower.contains("gate") ||
            lower.contains("portón")

        val noteLine = texts.firstOrNull { line ->
            val l = line.lowercase(Locale.US)
            l.contains("gate") || l.contains("portón") || l.contains("porton") ||
                l.contains("código") || l.contains("codigo") || l.contains("leave at") ||
                l.contains("dejar en") || l.contains("apt") || l.contains("bldg") ||
                l.contains("callbox") || l.contains("pin")
        }

        return ExtractedDeliveryIntel(
            fullAddress = addressLine,
            apartmentOrUnit = unitMatch,
            gateCodes = allCodes,
            deliveryNotes = noteLine,
            isApartmentOrMazeBuilding = isMaze
        )
    }
}
