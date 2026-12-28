package com.dashpilotauto.app.engine

import java.math.BigDecimal
import java.time.LocalDate

data class ReviewOffer(val id: Long, val platform: String, val merchant: String, val payout: Double,
    val miles: Double, val minutes: Int, val accepted: Boolean, val tip: Double?)
data class ReviewThresholds(val pay: Double, val perMile: Double, val perHour: Double, val maxMiles: Double) {
    fun valid() = listOf(pay, perMile, perHour, maxMiles).all { it.isFinite() && it >= 0 } && maxMiles > 0
}
data class ReviewResult(val count: Int, val missing: Int, val accepted: Int, val passing: Int,
    val passingPayout: Double, val passingMiles: Double, val passingMinutes: Long,
    val knownTips: Int, val tips: Double, val merchants: List<Pair<String, Int>>)
object DriverReview211 {
    fun review(input: List<ReviewOffer>, thresholds: ReviewThresholds): ReviewResult? {
        if (!thresholds.valid()) return null
        val rows = input.distinctBy { it.platform to it.id }.take(500)
        val valid = rows.filter { it.payout.isFinite() && it.payout in 0.0..100000.0 &&
            it.miles.isFinite() && it.miles > 0 && it.minutes > 0 }
        val passing = valid.filter { it.payout >= thresholds.pay && it.payout / it.miles >= thresholds.perMile &&
            it.payout * 60 / it.minutes >= thresholds.perHour && it.miles <= thresholds.maxMiles }
        val tips = valid.filter { it.accepted }.mapNotNull { it.tip?.takeIf { t -> t.isFinite() && t in 0.0..100000.0 } }
        return ReviewResult(rows.size, rows.size - valid.size, rows.count { it.accepted }, passing.size,
            passing.sumOf { it.payout }, passing.sumOf { it.miles }, passing.sumOf { it.minutes.toLong() },
            tips.size, tips.sum(), passing.filter { it.merchant.isNotBlank() }.groupingBy { it.merchant.trim() }
                .eachCount().toList().sortedByDescending { it.second }.take(5))
    }
    fun units(raw: String): Long? = runCatching {
        BigDecimal(raw.trim().replace(',', '.')).movePointRight(2).longValueExact()
            .takeIf { it in 1..100000000L }
    }.getOrNull()
    fun date(raw: String): Boolean = runCatching { LocalDate.parse(raw).toString() == raw }.getOrDefault(false)
    fun fuel(miles: Double, mpg: Double, price: Double): Double? =
        if (listOf(miles, mpg, price).all { it.isFinite() && it >= 0 } && mpg > 0)
            (miles / mpg * price).takeIf { it.isFinite() } else null
}
enum class LedgerKind(val label: String) {
    INCOME("Ingreso recibido"), FUEL("Combustible"), MAINTENANCE("Mantenimiento"),
    OTHER("Otros gastos"), BUSINESS_MILES("Millas de trabajo")
}
enum class LedgerPlatform(val label: String) {
    DOORDASH("DoorDash"), UBER("Uber Eats"), FLEX("Amazon Flex"), OTHER("Otra / general")
}
data class LedgerRow(val id: String, val date: String, val kind: LedgerKind, val platform: LedgerPlatform, val units: Long)
data class LedgerTotals(val income: Long, val expenses: Long, val miles: Long) {
    val net get() = income - expenses
}
object DriverLedger211 {
    fun totals(rows: List<LedgerRow>): LedgerTotals = LedgerTotals(
        rows.filter { it.kind == LedgerKind.INCOME }.sumOf { it.units },
        rows.filter { it.kind != LedgerKind.INCOME && it.kind != LedgerKind.BUSINESS_MILES }.sumOf { it.units },
        rows.filter { it.kind == LedgerKind.BUSINESS_MILES }.sumOf { it.units })
    fun csv(rows: List<LedgerRow>): String = buildString {
        appendLine("fecha,concepto,plataforma,unidad,valor")
        rows.sortedBy { it.date }.forEach {
            require(DriverReview211.date(it.date))
            append(it.date); append(','); append(it.kind.name); append(','); append(it.platform.name)
            append(','); append(if (it.kind == LedgerKind.BUSINESS_MILES) "mi" else "USD")
            append(','); appendLine(BigDecimal.valueOf(it.units, 2).toPlainString())
        }
    }
}
