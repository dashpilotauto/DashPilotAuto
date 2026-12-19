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
    private val singleArRegex = Regex("""(\d{1,3})\s*%""")
    private val gateHashStarRegex = Regex("""[#*]\s*[A-Za-z0-9]{2,8}#?""")
    private val gateDigitRegex = Regex("""\b\d{3,8}#?\b""")
    private val unitRegex = Regex(
        """\b(?:apt|apartment|unit|bldg|building|suite|ste|edif|edificio)\s*#?\s*([A-Za-z0-9-]+)\b""",
        RegexOption.IGNORE_CASE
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

    private fun extractPrimaryPayout(texts: List<String>, joinedSanitized: String): Double? {
        val totalLine = texts.firstOrNull { line ->
            val l = line.lowercase(Locale.US)
            (l.contains("incl. propinas") || l.contains("total") || l.contains("garantizadas")) &&
                currencyRegex.containsMatchIn(line)
        }
        if (totalLine != null) {
            currencyRegex.find(totalLine)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let {
                if (it in 0.5..500.0) return it
            }
        }
        for (line in texts) {
            val l = line.lowercase(Locale.US)
            if (l.startsWith("+") || l.contains("propina") || l.contains("bonus")) continue
            val m = currencyRegex.find(line)
            val valNum = m?.groupValues?.getOrNull(1)?.toDoubleOrNull()
            if (valNum != null && valNum in 0.5..500.0) return valNum
        }
        return currencyRegex.find(joinedSanitized)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    fun parseOffer(texts: List<String>): ParsedOffer? {
        if (texts.isEmpty()) return null
        val sanitizedTexts = texts.map { line ->
            clockTimeRegex.replace(line, " ").replace(Regex("""\s{2,}"""), " ").trim()
        }.filter { it.isNotEmpty() }
        if (sanitizedTexts.isEmpty()) return null

        val joined = sanitizedTexts.joinToString(" ")
        val lower = joined.lowercase(Locale.US)

        if (lower.contains("confirmas que quieres rechazar") ||
            lower.contains("confirm you want to decline") ||
            lower.contains("orden para") ||
            lower.contains("comenzar retiro") ||
            lower.contains("start pickup")
        ) {
            return null
        }

        val payout = extractPrimaryPayout(sanitizedTexts, joined)
        val milesMatch = milesRegex.find(joined)
        val minutesMatch = minutesRegex.find(joined)

        if (payout == null && milesMatch == null && minutesMatch == null) {
            return null
        }

        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()
        val minutes = minutesMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        val stops = stopsRegex.find(joined)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
        val isStacked = stops >= 2 || lower.contains("stacked") || lower.contains("varias entregas")
        val hasApt = unitRegex.containsMatchIn(joined) ||
            lower.contains("apartment") ||
            lower.contains("apartamento") ||
            lower.contains("bldg") ||
            lower.contains("building")

        val merchant = sanitizedTexts.firstOrNull { line ->
            val l = line.trim()
            l.length in 2..50 &&
                !l.contains("$") &&
                !l.lowercase(Locale.US).contains("incl. propinas") &&
                !l.lowercase(Locale.US).contains("paradas") &&
                !l.lowercase(Locale.US).contains("nueva entrega") &&
                !l.lowercase(Locale.US).equals("aceptar", true) &&
                !l.lowercase(Locale.US).equals("rechazar", true)
        } ?: "Comercio DoorDash"

        val address = sanitizedTexts.firstOrNull { line ->
            val l = line.lowercase(Locale.US)
            l.contains(", tx") || l.contains("dallas") || l.contains("plano") || l.contains("richardson")
        } ?: "Dallas, TX"

        val badge = sanitizedTexts.firstOrNull { line ->
            val l = line.lowercase(Locale.US)
            l.contains("platinum") || l.contains("mucha demanda") || l.contains("boost")
        }

        val leg = OfferLeg(merchant, payout, miles, minutes, hasApt)
        val fpBase = "${payout ?: ""}|${miles ?: ""}|${minutes ?: ""}|${merchant.lowercase(Locale.US)}|${address.lowercase(Locale.US)}|$stops"
        val fp = UUID.nameUUIDFromBytes(fpBase.toByteArray()).toString().take(16)

        return ParsedOffer(
            fingerprint = fp,
            totalPayout = payout,
            totalMiles = miles,
            estimatedMinutes = minutes,
            isStacked = isStacked,
            legs = listOf(leg),
            hasApartmentOrBuilding = hasApt,
            rawTexts = texts,
            merchantName = merchant,
            addressLine = address,
            stopsCount = stops,
            badgeLabel = badge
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
