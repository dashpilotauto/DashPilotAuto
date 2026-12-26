package com.dashpilotauto.app.engine

enum class DailyCostMode {
    UNCONFIGURED,
    MANUAL,
    JOURNAL,
    DISTANCE
}

data class DailyFinanceResult(
    val gross: Double?,
    val appliedCost: Double?,
    val estimatedNet: Double?,
    val marginPercent: Double?,
    val mode: DailyCostMode
)

object DailyFinanceEngine {

    private fun valid(value: Double?): Double? =
        value?.takeIf { it.isFinite() && it >= 0.0 }

    fun calculate(
        acceptedPayout: Double,
        acceptedCount: Int,
        knownPayoutCount: Int,
        miles: Double?,
        mileageCoverageCount: Int,
        mode: DailyCostMode,
        manualExpenses: Double?,
        journalExpenses: Double?,
        costPerMile: Double?
    ): DailyFinanceResult {

        val gross = valid(acceptedPayout)
            ?.takeIf {
                acceptedCount >= 0 &&
                    knownPayoutCount == acceptedCount
            }

        val cost = when (mode) {
            DailyCostMode.UNCONFIGURED -> null
            DailyCostMode.MANUAL -> valid(manualExpenses)
            DailyCostMode.JOURNAL -> valid(journalExpenses)

            DailyCostMode.DISTANCE -> {
                val rate = valid(costPerMile)

                val distance = when {
                    acceptedCount == 0 -> 0.0
                    mileageCoverageCount == acceptedCount ->
                        valid(miles)
                    else -> null
                }

                if (distance != null && rate != null) {
                    valid(distance * rate)
                } else {
                    null
                }
            }
        }

        val net = if (gross != null && cost != null) {
            (gross - cost).takeIf { it.isFinite() }
        } else {
            null
        }

        val margin = if (net != null && gross != null && gross > 0) {
            (net / gross * 100.0).takeIf { it.isFinite() }
        } else {
            null
        }

        return DailyFinanceResult(
            gross = gross,
            appliedCost = cost,
            estimatedNet = net,
            marginPercent = margin,
            mode = mode
        )
    }
}
