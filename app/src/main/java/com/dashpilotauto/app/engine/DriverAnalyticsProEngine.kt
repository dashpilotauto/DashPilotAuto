package com.dashpilotauto.app.engine

import com.dashpilotauto.app.data.OrderHistoryRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

data class AnalyticsDay(
    val date: LocalDate,
    val accepted: Int,
    val rejected: Int,
    val gross: Double?,
    val knownPayments: Int
)

data class AnalyticsStore(
    val merchant: String,
    val accepted: Int,
    val measuredOrders: Int,
    val dollarsPerMile: Double
)

data class AnalyticsTimeSlot(
    val label: String,
    val accepted: Int,
    val rejected: Int
) {
    val total: Int
        get() = accepted + rejected
}

data class DriverAnalyticsReport(
    val days: List<AnalyticsDay>,
    val accepted: Int,
    val rejected: Int,
    val gross: Double?,
    val rejectedValue: Double?,
    val averagePayment: Double?,
    val dollarsPerMile: Double?,
    val acceptanceRate: Double?,
    val stores: List<AnalyticsStore>,
    val timeSlots: List<AnalyticsTimeSlot>,
    val busiestSlot: AnalyticsTimeSlot?
)

object DriverAnalyticsProEngine {

    private fun validPayment(record: OrderHistoryRecord): Boolean =
        record.payout.isFinite() && record.payout > 0.0

    private fun validDistance(record: OrderHistoryRecord): Boolean =
        record.miles.isFinite() && record.miles > 0.0

    private fun photoDate(
        timeMs: Long,
        zone: ZoneId
    ): LocalDate =
        Instant.ofEpochMilli(timeMs).atZone(zone).toLocalDate()

    private fun gross(
        records: List<OrderHistoryRecord>
    ): Double? {
        if (records.isEmpty()) return 0.0
        if (!records.all(::validPayment)) return null

        return records.sumOf { it.payout }
            .takeIf { it.isFinite() }
    }

    private fun rate(
        records: List<OrderHistoryRecord>
    ): Double? {
        if (records.isEmpty()) return null

        val miles = records.sumOf { it.miles }
        val pay = records.sumOf { it.payout }

        if (!miles.isFinite() || miles <= 0.0 ||
            !pay.isFinite()
        ) return null

        return (pay / miles).takeIf { it.isFinite() }
    }

    fun calculate(
        records: List<OrderHistoryRecord>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DriverAnalyticsReport {

        val today = photoDate(nowMs, zoneId)
        val firstDay = today.minusDays(6)

        val recent = records.filter {
            it.timestampMs <= nowMs &&
                !photoDate(it.timestampMs, zoneId)
                    .isBefore(firstDay)
        }.distinctBy { it.id }

        val accepted = recent.filter { it.accepted }
        val rejected = recent.filterNot { it.accepted }

        val days = (0L..6L).map { offset ->
            val date = firstDay.plusDays(offset)
            val daily = recent.filter {
                photoDate(it.timestampMs, zoneId) == date
            }

            val dailyAccepted = daily.filter { it.accepted }

            AnalyticsDay(
                date = date,
                accepted = dailyAccepted.size,
                rejected = daily.count { !it.accepted },
                gross = gross(dailyAccepted),
                knownPayments = dailyAccepted.count(::validPayment)
            )
        }

        val measured = accepted.filter {
            validPayment(it) && validDistance(it)
        }

        val paidSamples = accepted.filter(::validPayment)

        val average = if (paidSamples.isEmpty()) {
            null
        } else {
            (paidSamples.sumOf { it.payout } / paidSamples.size)
                .takeIf { it.isFinite() }
        }

        val stores = accepted
            .filter {
                it.merchant.isNotBlank() &&
                    !setOf("orden", "unknown", "desconocido").contains(
                        it.merchant.trim().lowercase(Locale.ROOT)
                    )
            }
            .groupBy {
                it.merchant.trim()
                    .replace(Regex("\\s+"), " ")
                    .lowercase(Locale.ROOT)
            }
            .mapNotNull { (_, storeOrders) ->
                val usable = storeOrders.filter {
                    validPayment(it) && validDistance(it)
                }

                val storeRate = rate(usable)
                if (usable.size < 2 || storeRate == null) {
                    null
                } else {
                    AnalyticsStore(
                        merchant = storeOrders.first().merchant.trim(),
                        accepted = storeOrders.size,
                        measuredOrders = usable.size,
                        dollarsPerMile = storeRate
                    )
                }
            }
            .sortedByDescending { it.dollarsPerMile }
            .take(5)

        val slots = listOf(
            Triple(0, 5, "12 AM - 5 AM"),
            Triple(5, 11, "5 AM - 11 AM"),
            Triple(11, 14, "11 AM - 2 PM"),
            Triple(14, 17, "2 PM - 5 PM"),
            Triple(17, 21, "5 PM - 9 PM"),
            Triple(21, 24, "9 PM - 12 AM")
        ).map { (start, end, label) ->

            val matching = recent.filter {
                val hour = Instant.ofEpochMilli(it.timestampMs)
                    .atZone(zoneId).hour
                hour >= start && hour < end
            }

            AnalyticsTimeSlot(
                label = label,
                accepted = matching.count { it.accepted },
                rejected = matching.count { !it.accepted }
            )
        }

        return DriverAnalyticsReport(
            days = days,
            accepted = accepted.size,
            rejected = rejected.size,
            gross = gross(accepted),
            rejectedValue = gross(rejected),
            averagePayment = average,
            dollarsPerMile = rate(measured),
            acceptanceRate = if (recent.isEmpty()) {
                null
            } else {
                accepted.size.toDouble() /
                    recent.size.toDouble() * 100.0
            },
            stores = stores,
            timeSlots = slots,
            busiestSlot = slots
                .maxByOrNull { it.total }
                ?.takeIf { it.total > 0 }
        )
    }
}
