package com.dashpilotauto.app.engine

import kotlin.math.max

/**
 * Calcula ganancias netas reales ($/h neto), desgaste/gasolina y deducción IRS.
 */
object NetEarningsEngine {

    data class ExpenseConfig(
        val gasPricePerGallon: Double = 3.25,
        val vehicleMpg: Double = 32.0,
        val wearPerMile: Double = 0.12,
        val irsRatePerMile: Double = 0.70
    )

    data class NetSummary(
        val grossPay: Double,
        val fuelCost: Double,
        val wearCost: Double,
        val totalExpenses: Double,
        val netPay: Double,
        val netDollarsPerHour: Double,
        val irsDeduction: Double
    )

    fun calculateNet(
        grossPay: Double,
        totalMiles: Double,
        elapsedMinutes: Double,
        extraExpenses: Double = 0.0,
        config: ExpenseConfig = ExpenseConfig()
    ): NetSummary {
        val safeMiles = totalMiles.coerceAtLeast(0.0)
        val safeMpg = config.vehicleMpg.coerceAtLeast(5.0)
        val fuelCost = (safeMiles / safeMpg) * config.gasPricePerGallon.coerceAtLeast(0.0)
        val wearCost = safeMiles * config.wearPerMile.coerceAtLeast(0.0)
        val totalExpenses = fuelCost + wearCost + extraExpenses.coerceAtLeast(0.0)
        val netPay = grossPay - totalExpenses
        val hours = max(elapsedMinutes / 60.0, 1.0 / 60.0)
        val netPerHour = netPay / hours
        val irsDeduction = safeMiles * config.irsRatePerMile.coerceAtLeast(0.0)

        return NetSummary(
            grossPay = grossPay,
            fuelCost = fuelCost,
            wearCost = wearCost,
            totalExpenses = totalExpenses,
            netPay = netPay,
            netDollarsPerHour = netPerHour,
            irsDeduction = irsDeduction
        )
    }
}
