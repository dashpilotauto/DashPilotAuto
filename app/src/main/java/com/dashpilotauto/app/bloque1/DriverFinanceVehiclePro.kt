package com.dashpilotauto.app.bloque1

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

enum class TripClass { BUSINESS, PERSONAL }

data class MileageTripRecord(
    val id: String,
    val platform: String,
    val miles: Double,
    val tripClass: TripClass,
    val startMs: Long,
    val endMs: Long
)

data class ParsedReceipt(
    val merchant: String,
    val amount: Double,
    val tax: Double,
    val dateText: String,
    val fingerprint: String
)

data class NetFinanceInput(
    val grossEarnings: Double,
    val businessMiles: Double,
    val activeHours: Double,
    val ordersCount: Int,
    val vehicleMpg: Double = 28.0,
    val gasPricePerGallon: Double = 3.25,
    val wearPerMile: Double = 0.12,
    val otherExpenses: Double = 0.0,
    val irsRatePerMile: Double = 0.70,
    val taxReserveRate: Double = 0.18,
    val useStandardMileageDeduction: Boolean = true
)

data class NetFinanceSummary(
    val grossEarnings: Double,
    val estimatedFuelCost: Double,
    val estimatedWearCost: Double,
    val operatingCostTotal: Double,
    val standardMileageDeduction: Double,
    val actualExpenseDeduction: Double,
    val recommendedTaxDeduction: Double,
    val estimatedTaxReserve: Double,
    val netProfitRealEstimated: Double,
    val netPerHour: Double,
    val netPerMile: Double,
    val netPerOrder: Double
)

data class VehicleProfile(
    val id: String,
    val name: String,
    val mpg: Double,
    val currentOdometerMiles: Double,
    val oilChangeIntervalMiles: Double = 5000.0,
    val lastOilChangeOdometer: Double = 0.0,
    val tireRotationIntervalMiles: Double = 6000.0,
    val lastTireRotationOdometer: Double = 0.0,
    val insuranceRenewalEpochMs: Long = 0L
)

object DriverFinanceVehicleProEngine {

    /**
     * Evita duplicar millas en sesiones Multi-App fusionando segmentos superpuestos en el tiempo.
     */
    fun deduplicateBusinessMiles(trips: List<MileageTripRecord>): Double {
        val biz = trips.filter { it.tripClass == TripClass.BUSINESS && it.miles > 0.0 }.sortedBy { it.startMs }
        if (biz.isEmpty()) return 0.0
        var total = 0.0
        var lastEnd = Long.MIN_VALUE
        for (t in biz) {
            if (t.startMs >= lastEnd) {
                total += t.miles
                lastEnd = maxOf(lastEnd, t.endMs)
            } else if (t.endMs > lastEnd) {
                val totalDur = (t.endMs - t.startMs).coerceAtLeast(1L).toDouble()
                val nonOverlap = (t.endMs - lastEnd).toDouble()
                total += t.miles * (nonOverlap / totalDur)
                lastEnd = t.endMs
            }
        }
        return total
    }

    fun parseReceiptOcrText(rawText: String): ParsedReceipt {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotBlank() }
        val merchant = lines.firstOrNull()?.take(48) ?: "Comercio"
        val totalRegex = Regex("""(?:total|amount|importe)\s*[:$]?\s*\$?(\d+(?:\.\d{2}))""", RegexOption.IGNORE_CASE)
        val moneyRegex = Regex("""\$?(\d+\.\d{2})""")
        val taxRegex = Regex("""(?:tax|iva)\s*[:$]?\s*\$?(\d+(?:\.\d{2}))""", RegexOption.IGNORE_CASE)
        val dateRegex = Regex("""(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|\d{4}-\d{2}-\d{2})""")

        val amount = totalRegex.find(rawText)?.groupValues?.get(1)?.toDoubleOrNull()
            ?: moneyRegex.findAll(rawText).mapNotNull { it.groupValues[1].toDoubleOrNull() }.maxOrNull()
            ?: 0.0
        val tax = taxRegex.find(rawText)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val dateText = dateRegex.find(rawText)?.groupValues?.get(1) ?: ""
        val fp = "${merchant.lowercase(Locale.ROOT)}|${String.format(Locale.US, "%.2f", amount)}|$dateText"
        return ParsedReceipt(merchant, amount, tax, dateText, fp)
    }

    fun calculateNetFinance(input: NetFinanceInput): NetFinanceSummary {
        val miles = input.businessMiles.coerceAtLeast(0.0)
        val fuel = (miles / input.vehicleMpg.coerceAtLeast(5.0)) * input.gasPricePerGallon.coerceAtLeast(0.0)
        val wear = miles * input.wearPerMile.coerceAtLeast(0.0)
        val operating = fuel + wear + input.otherExpenses.coerceAtLeast(0.0)

        val standardDeduction = miles * input.irsRatePerMile.coerceAtLeast(0.0)
        val actualDeduction = operating
        // Nunca duplica deducción: elige un método fiscal según preferencia
        val activeDeduction = if (input.useStandardMileageDeduction) standardDeduction else actualDeduction
        val taxableIncome = (input.grossEarnings - activeDeduction).coerceAtLeast(0.0)
        val taxReserve = taxableIncome * input.taxReserveRate.coerceIn(0.0, 0.50)

        val net = input.grossEarnings - operating - taxReserve
        val hours = input.activeHours.coerceAtLeast(0.01)
        val orders = input.ordersCount.coerceAtLeast(1)
        return NetFinanceSummary(
            grossEarnings = input.grossEarnings,
            estimatedFuelCost = fuel,
            estimatedWearCost = wear,
            operatingCostTotal = operating,
            standardMileageDeduction = standardDeduction,
            actualExpenseDeduction = actualDeduction,
            recommendedTaxDeduction = maxOf(standardDeduction, actualDeduction),
            estimatedTaxReserve = taxReserve,
            netProfitRealEstimated = net,
            netPerHour = net / hours,
            netPerMile = if (miles > 0.0) net / miles else 0.0,
            netPerOrder = net / orders
        )
    }

    fun maintenanceAlerts(vehicle: VehicleProfile, nowMs: Long = System.currentTimeMillis()): List<String> {
        val alerts = mutableListOf<String>()
        if (vehicle.currentOdometerMiles - vehicle.lastOilChangeOdometer >= vehicle.oilChangeIntervalMiles) {
            alerts.add("Cambio de aceite vencido (${vehicle.name})")
        }
        if (vehicle.currentOdometerMiles - vehicle.lastTireRotationOdometer >= vehicle.tireRotationIntervalMiles) {
            alerts.add("Rotación de neumáticos recomendada (${vehicle.name})")
        }
        val daysToInsurance = (vehicle.insuranceRenewalEpochMs - nowMs) / 86_400_000L
        if (vehicle.insuranceRenewalEpochMs > 0L && daysToInsurance in 0..14) {
            alerts.add("Seguro del vehículo vence en $daysToInsurance días (${vehicle.name})")
        }
        return alerts
    }

    fun buildAccountingCsv(summary: NetFinanceSummary, periodLabel: String): String = buildString {
        appendLine("Periodo,BrutoUSD,GasolinaEstUSD,DesgasteEstUSD,DeduccionIRSUSD,ReservaImpuestosUSD,NetoEstUSD")
        appendLine(
            String.format(
                Locale.US,
                "\"%s\",%.2f,%.2f,%.2f,%.2f,%.2f,%.2f",
                periodLabel.replace("\"", "'"),
                summary.grossEarnings,
                summary.estimatedFuelCost,
                summary.estimatedWearCost,
                summary.standardMileageDeduction,
                summary.estimatedTaxReserve,
                summary.netProfitRealEstimated
            )
        )
    }

    fun exportAccountingPdf(outFile: File, summary: NetFinanceSummary, periodLabel: String): Boolean = runCatching {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val c = page.canvas
        val titlePaint = Paint().apply { textSize = 18f; isFakeBoldText = true }
        val bodyPaint = Paint().apply { textSize = 13f }
        var y = 60f
        c.drawText("DashPilotAuto — Reporte Contable ($periodLabel)", 40f, y, titlePaint); y += 34f
        listOf(
            "Ingresos brutos: $${String.format(Locale.US, "%.2f", summary.grossEarnings)}",
            "Combustible estimado: $${String.format(Locale.US, "%.2f", summary.estimatedFuelCost)}",
            "Desgaste estimado: $${String.format(Locale.US, "%.2f", summary.estimatedWearCost)}",
            "Deducción estándar IRS: $${String.format(Locale.US, "%.2f", summary.standardMileageDeduction)}",
            "Reserva fiscal estimada: $${String.format(Locale.US, "%.2f", summary.estimatedTaxReserve)}",
            "Ganancia neta estimada: $${String.format(Locale.US, "%.2f", summary.netProfitRealEstimated)}"
        ).forEach { line ->
            c.drawText(line, 40f, y, bodyPaint)
            y += 24f
        }
        doc.finishPage(page)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        true
    }.getOrDefault(false)
}
