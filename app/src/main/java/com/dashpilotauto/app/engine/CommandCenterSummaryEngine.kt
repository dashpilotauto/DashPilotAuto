package com.dashpilotauto.app.engine

import com.dashpilotauto.app.data.OrderHistoryRecord
import java.time.Instant
import java.time.ZoneId

data class CommandCenterSummary(
    val acceptedCount: Int,
    val rejectedCount: Int,
    val acceptedPayout: Double,
    val rejectedPayout: Double,
    val acceptedKnownPayoutCount: Int,
    val miles: Double?,
    val dollarsPerMile: Double?,
    val estimatedDollarsPerHour: Double?,
    val mileageCoverageCount: Int,
    val timeCoverageCount: Int
) {

    fun goalProgress(goal: Double): Float {

        if (!goal.isFinite() || goal <= 0.0) {
            return 0f
        }

        return (acceptedPayout / goal)
            .coerceIn(0.0, 1.0)
            .toFloat()
    }

    fun remainingGoal(goal: Double): Double? {

        if (!goal.isFinite() || goal <= 0.0) {
            return null
        }

        return (goal - acceptedPayout)
            .coerceAtLeast(0.0)
    }
}

object CommandCenterSummaryEngine {

    fun calculate(
        records: List<OrderHistoryRecord>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): CommandCenterSummary {

        val localDate = Instant.ofEpochMilli(nowMs)
            .atZone(zoneId)
            .toLocalDate()

        val startOfDay = localDate
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()

        val nextDay = localDate
            .plusDays(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()

        val todayRecords = records.filter {

            it.timestampMs >= startOfDay &&
                it.timestampMs < nextDay &&
                it.timestampMs <= nowMs
        }

        val accepted =
            todayRecords.filter { it.accepted }

        val rejected =
            todayRecords.filter { !it.accepted }

        fun validPayout(value: Double): Boolean {
            return value.isFinite() && value >= 0.0
        }

        val acceptedKnownPay = accepted.filter {
            validPayout(it.payout)
        }

        val rejectedKnownPay = rejected.filter {
            validPayout(it.payout)
        }

        val validMiles = accepted.filter {
            it.miles.isFinite() &&
                it.miles > 0.0
        }

        val mileageSample = acceptedKnownPay.filter {
            it.miles.isFinite() &&
                it.miles > 0.0
        }

        val timeSample = acceptedKnownPay.filter {
            it.minutes > 0
        }

        val grossAccepted =
            acceptedKnownPay.sumOf { it.payout }

        val grossRejected =
            rejectedKnownPay.sumOf { it.payout }

        val totalMiles = validMiles
            .takeIf { it.isNotEmpty() }
            ?.sumOf { it.miles }

        val sampleMiles =
            mileageSample.sumOf { it.miles }

        val sampleMinutes =
            timeSample.sumOf {
                it.minutes.toLong()
            }

        val dpm = if (sampleMiles > 0.0) {

            (
                mileageSample.sumOf { it.payout } /
                    sampleMiles
            ).takeIf { it.isFinite() }

        } else {
            null
        }

        val dph = if (sampleMinutes > 0L) {

            (
                timeSample.sumOf { it.payout } * 60.0 /
                    sampleMinutes.toDouble()
            ).takeIf { it.isFinite() }

        } else {
            null
        }

        return CommandCenterSummary(

            acceptedCount = accepted.size,

            rejectedCount = rejected.size,

            acceptedPayout =
                grossAccepted.takeIf {
                    it.isFinite()
                } ?: 0.0,

            rejectedPayout =
                grossRejected.takeIf {
                    it.isFinite()
                } ?: 0.0,

            acceptedKnownPayoutCount =
                acceptedKnownPay.size,

            miles = totalMiles?.takeIf {
                it.isFinite()
            },

            dollarsPerMile = dpm,

            estimatedDollarsPerHour = dph,

            mileageCoverageCount =
                mileageSample.size,

            timeCoverageCount =
                timeSample.size
        )
    }
}
