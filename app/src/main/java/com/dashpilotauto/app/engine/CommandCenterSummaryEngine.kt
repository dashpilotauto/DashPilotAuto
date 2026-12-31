package com.dashpilotauto.app.engine

import com.dashpilotauto.app.data.OrderHistoryRecord
import java.time.Instant
import java.time.ZoneId
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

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

enum class HistoryPeriod { DAY, WEEK }

object CommandCenterSummaryEngine {

    fun startOfPeriod(nowMs: Long, zoneId: ZoneId = ZoneId.systemDefault(),
                      period: HistoryPeriod = HistoryPeriod.DAY): Long {
        val date = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val start = if (period == HistoryPeriod.WEEK)
            date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) else date
        return start.atStartOfDay(zoneId).toInstant().toEpochMilli()
    }

    fun inPeriod(timestampMs: Long, nowMs: Long, startMs: Long): Boolean =
        timestampMs >= startMs && timestampMs <= nowMs

    fun validPayout(value: Double): Boolean = value.isFinite() && value >= 0.0

    fun sumPayout(records: List<OrderHistoryRecord>): Double =
        records.filter { validPayout(it.payout) }.sumOf { it.payout }.takeIf { it.isFinite() } ?: 0.0


    fun calculate(
        records: List<OrderHistoryRecord>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): CommandCenterSummary = calculate(records, nowMs, zoneId, HistoryPeriod.DAY)

    fun calculate(
        records: List<OrderHistoryRecord>,
        nowMs: Long,
        zoneId: ZoneId,
        period: HistoryPeriod
    ): CommandCenterSummary {
        val start = startOfPeriod(nowMs, zoneId, period)
        val todayRecords = records.filter { inPeriod(it.timestampMs, nowMs, start) }

        val accepted =
            todayRecords.filter { it.accepted }

        val rejected =
            todayRecords.filter { !it.accepted }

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
