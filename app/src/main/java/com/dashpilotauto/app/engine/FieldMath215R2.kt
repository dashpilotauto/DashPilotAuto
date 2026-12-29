package com.dashpilotauto.app.engine

object FieldMath215R2 {
    fun number(raw: String, min: Double, max: Double): Double? =
        raw.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it in min..max }

    fun actualNet(finalPay: Double, runningCost: Double, toll: Double): Double =
        finalPay - runningCost - toll

    fun mileage(start: Double, end: Double): Double? =
        (end - start).takeIf { start.isFinite() && end.isFinite() && start >= 0 && it in 0.0..2000.0 }

    fun returnCost(miles: Double, perMile: Double, toll: Double): Double =
        miles * perMile + toll
}
