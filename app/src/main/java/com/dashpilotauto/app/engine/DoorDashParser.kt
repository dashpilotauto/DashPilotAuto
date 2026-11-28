package com.dashpilotauto.app.engine

import java.security.MessageDigest
import java.util.Locale

object DoorDashParser {

    private val payoutRegex = Regex("""\$\s*(\d+(?:\.\d{1,2})?)""")
    private val milesRegex = Regex("""(\d+(?:\.\d{1,2})?)\s*(?:mi|miles|milla|millas)\b""", RegexOption.IGNORE_CASE)
    private val minutesRegex = Regex("""(\d{1,3})\s*(?:min|mins|minute|minutes|minuto|minutos)\b""", RegexOption.IGNORE_CASE)
    private val percentRegex = Regex("""(\d{1,3})\s*%""")
    private val hashStarCodeRegex = Regex("""(?:[#*][A-Za-z0-9]{2,10}|[A-Za-z0-9]{2,10}[#*])""")
    private val keywordCodeRegex = Regex(
        """\b(?:gate|code|codigo|código|clave|porton|portón|acceso|entry|callbox|pin|keypad|buzzer|dial|marcar|marca)\b[^0-9A-Za-z]{0,12}([A-Za-z0-9#*]{3,10})""",
        RegexOption.IGNORE_CASE
    )
    private val fourPlusDigitsRegex = Regex("""\b\d{4,}\b""")
    private val aptRegex = Regex(
        """\b(?:apt|apartment|apto|apartamento|unit|unidad|bldg|building|edificio|suite|ste|floor|piso)\s*[#-]?\s*[A-Za-z0-9]+\b""",
        RegexOption.IGNORE_CASE
    )
    private val streetAddressRegex = Regex(
        """\b\d{1,6}\s+[A-Za-z0-9.\s]+?\b(?:st|street|rd|road|dr|drive|ave|avenue|blvd|boulevard|ln|lane|ct|court|cir|circle|way|pkwy|parkway|trl|trail)\b.*""",
        RegexOption.IGNORE_CASE
    )

    fun parseOffer(texts: List<String>): ParsedOffer? {
        val cleanTexts = texts.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanTexts.isEmpty()) return null

        val joined = cleanTexts.joinToString(" | ")
        val lower = joined.lowercase(Locale.US)

        val payouts = payoutRegex.findAll(joined).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val milesList = milesRegex.findAll(joined).mapNotNull { it.groupValues[1].toDoubleOrNull() }.toList()
        val minutesList = minutesRegex.findAll(joined).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()

        if (payouts.isEmpty() && milesList.isEmpty()) return null

        val isStacked = lower.contains("stack") ||
                lower.contains("2 orders") ||
                lower.contains("2 deliveries") ||
                lower.contains("2 entregas") ||
                lower.contains("2 pedidos") ||
                payouts.size >= 2

        val totalPayout = payouts.maxOrNull()
        val totalMiles = milesList.maxOrNull()
        val estimatedMinutes = minutesList.maxOrNull()

        val hasApt = aptRegex.containsMatchIn(joined) ||
                lower.contains("apt") ||
                lower.contains("bldg") ||
                lower.contains("edificio") ||
                lower.contains("apartamento")

        val legs = if (isStacked) {
            val count = maxOf(payouts.size, milesList.size, 2)
            (0 until count).map { idx ->
                OfferLeg(
                    merchantName = null,
                    payout = payouts.getOrNull(idx),
                    distanceMiles = milesList.getOrNull(idx),
                    estimatedMinutes = minutesList.getOrNull(idx),
                    isApartmentOrBuilding = hasApt
                )
            }
        } else {
            listOf(
                OfferLeg(
                    merchantName = null,
                    payout = totalPayout,
                    distanceMiles = totalMiles,
                    estimatedMinutes = estimatedMinutes,
                    isApartmentOrBuilding = hasApt
                )
            )
        }

        val fingerprint = sha256(
            "${totalPayout ?: -1.0}|${totalMiles ?: -1.0}|${estimatedMinutes ?: -1}|$isStacked|${cleanTexts.take(8).joinToString("#")}"
        )

        return ParsedOffer(
            fingerprint = fingerprint,
            totalPayout = totalPayout,
            totalMiles = totalMiles,
            estimatedMinutes = estimatedMinutes,
            isStacked = isStacked,
            legs = legs,
            hasApartmentOrBuilding = hasApt,
            rawTexts = cleanTexts
        )
    }

    fun parseArProjection(texts: List<String>): ArProjection? {
        val candidateLines = texts.map { it.trim() }.filter { line ->
            line.contains("%") && (
                    line.contains("acceptance", ignoreCase = true) ||
                            line.contains("aceptacion", ignoreCase = true) ||
                            line.contains("aceptación", ignoreCase = true) ||
                            line.contains("ar", ignoreCase = true) ||
                            line.contains("rate", ignoreCase = true) ||
                            line.contains("tasa", ignoreCase = true)
                    )
        }

        val sourceLine = candidateLines.firstOrNull()
            ?: texts.firstOrNull { it.contains("%") }
            ?: return null

        val percents = percentRegex.findAll(sourceLine)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in 0..100 }
            .toList()

        if (percents.isEmpty()) return null

        return ArProjection(
            currentPercent = percents.firstOrNull(),
            projectedAfterDeclinePercent = percents.getOrNull(1) ?: percents.firstOrNull(),
            rawText = sourceLine
        )
    }

    fun extractDeliveryIntel(texts: List<String>): ExtractedDeliveryIntel {
        val cleanTexts = texts.map { it.trim() }.filter { it.isNotEmpty() }
        val joined = cleanTexts.joinToString("\n")

        val fullAddress = cleanTexts.firstOrNull { streetAddressRegex.containsMatchIn(it) }
            ?: cleanTexts.firstOrNull { line ->
                line.any { it.isDigit() } &&
                        (line.contains(",", ignoreCase = true) || line.contains("tx", ignoreCase = true)) &&
                        !line.contains("%") &&
                        line.length in 10..120
            }

        val aptMatch = aptRegex.find(joined)?.value?.trim()
        val codeSet = LinkedHashSet<String>()

        hashStarCodeRegex.findAll(joined).forEach { match ->
            val token = match.value.trim()
            if (token.any { it.isDigit() }) {
                codeSet.add(token)
            }
        }

        keywordCodeRegex.findAll(joined).forEach { match ->
            val code = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (code.length >= 3 && code.any { it.isDigit() }) {
                codeSet.add(code)
            }
        }

        fourPlusDigitsRegex.findAll(joined).forEach { match ->
            val digits = match.value.trim()
            val isStreetNumber = fullAddress?.trimStart()?.startsWith(digits) == true
            val isPhoneLike = digits.length == 10 || digits.length == 11
            if (!isStreetNumber && !isPhoneLike) {
                codeSet.add(digits)
            }
        }

        val notesCandidate = cleanTexts
            .filter { line ->
                line != fullAddress &&
                        !line.startsWith("$") &&
                        !line.contains("directions", ignoreCase = true) &&
                        !line.contains("direcciones", ignoreCase = true) &&
                        !line.contains("confirm pickup", ignoreCase = true) &&
                        line.length in 4..240
            }
            .joinToString(" • ")
            .ifBlank { null }

        val isMazeOrApt = aptMatch != null ||
                codeSet.isNotEmpty() ||
                joined.contains("building", ignoreCase = true) ||
                joined.contains("edificio", ignoreCase = true) ||
                joined.contains("gate", ignoreCase = true) ||
                joined.contains("porton", ignoreCase = true) ||
                joined.contains("portón", ignoreCase = true)

        return ExtractedDeliveryIntel(
            fullAddress = fullAddress,
            apartmentOrUnit = aptMatch,
            gateCodes = codeSet.toList(),
            deliveryNotes = notesCandidate,
            isApartmentOrMazeBuilding = isMazeOrApt
        )
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(16)
    }
}