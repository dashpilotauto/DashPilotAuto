package com.dashpilotauto.app.engine

import java.util.UUID
import kotlin.random.Random

object MockOrderSimulator {

    private data class StoreTemplate(
        val merchant: String,
        val address: String,
        val badge: String?
    )

    private val stores = listOf(
        StoreTemplate("Subway", "6402 E Mockingbird Ln, Dallas, 75214 TX", "Pago elevado para Platinum"),
        StoreTemplate("Jet's Pizza", "6411 E Northwest Hwy, Dallas, 75231 TX", "Con mucha demanda +$1.50"),
        StoreTemplate("Chipotle Mexican Grill", "6463 Northwest Hwy, Dallas, 75231 TX", "Con mucha demanda +$1.00"),
        StoreTemplate("Taco Bueno", "7940 N Central Expy, Dallas, 75206 TX", null),
        StoreTemplate("Popeyes Louisiana Kitchen", "1200 W Spring Creek Pkwy, Plano, 75023 TX", "Pago elevado para Platinum"),
        StoreTemplate("Wingstop", "2101 N Central Expy, Plano, 75075 TX", "Con mucha demanda +$1.00"),
        StoreTemplate("Raising Cane's", "4100 Legacy Dr, Plano, 75024 TX", null),
        StoreTemplate("Zalat Pizza", "3600 Greenville Ave, Dallas, 75206 TX", "Pago elevado para Platinum"),
        StoreTemplate("Panda Express", "1900 Preston Rd, Plano, 75093 TX", null),
        StoreTemplate("Little Caesars", "1515 Belt Line Rd, Garland, 75044 TX", null)
    )

    fun generateNextOffer(index: Int, random: Random = Random.Default): ParsedOffer {
        val store = stores[index % stores.size]
        val payout = when (index % 4) {
            0 -> random.nextDouble(4.50, 7.25)
            1 -> random.nextDouble(9.50, 18.50)
            2 -> random.nextDouble(6.00, 12.00)
            else -> random.nextDouble(13.00, 24.50)
        }
        val roundedPayout = Math.round(payout * 100.0) / 100.0

        val miles = when (index % 4) {
            0 -> random.nextDouble(4.8, 11.5)
            1 -> random.nextDouble(2.1, 6.2)
            2 -> random.nextDouble(3.5, 9.0)
            else -> random.nextDouble(4.0, 14.7)
        }
        val roundedMiles = Math.round(miles * 10.0) / 10.0

        val minutes = (roundedMiles * random.nextDouble(2.6, 4.2)).toInt().coerceIn(8, 55)
        val stops = if (index % 3 == 0) random.nextInt(2, 5) else random.nextInt(1, 3)
        val isStacked = stops >= 2
        val hasApt = index % 5 == 0

        val currentAr = random.nextInt(22, 42)
        // Alterna escenarios donde al rechazar NO baja el AR vs donde SÍ baja 1%
        val arStaysSame = index % 2 == 1
        val projectedAr = if (arStaysSame) currentAr else (currentAr - 1).coerceAtLeast(0)

        val leg1Pay = Math.round((roundedPayout * 0.62) * 100.0) / 100.0
        val leg2Pay = Math.round((roundedPayout - leg1Pay) * 100.0) / 100.0
        val leg1Miles = Math.round((roundedMiles * 0.45) * 10.0) / 10.0
        val leg2Miles = (Math.round((roundedMiles - leg1Miles) * 10.0) / 10.0).coerceAtLeast(0.5)

        val legs = if (isStacked) {
            listOf(
                OfferLeg(store.merchant, leg1Pay, leg1Miles, (minutes / 2).coerceAtLeast(5), hasApt),
                OfferLeg(store.merchant, leg2Pay, leg2Miles, (minutes / 2).coerceAtLeast(5), false)
            )
        } else {
            listOf(
                OfferLeg(store.merchant, roundedPayout, roundedMiles, minutes, hasApt)
            )
        }

        val texts = listOfNotNull(
            store.badge,
            "$${"%.2f".format(roundedPayout)} incl. propinas",
            "$stops paradas (${"%.1f".format(roundedMiles)} mi) • $minutes min",
            store.merchant,
            store.address,
            if (hasApt) "Apt 204" else null
        )

        return ParsedOffer(
            fingerprint = UUID.randomUUID().toString().take(16),
            totalPayout = roundedPayout,
            totalMiles = roundedMiles,
            estimatedMinutes = minutes,
            isStacked = isStacked,
            legs = legs,
            hasApartmentOrBuilding = hasApt,
            rawTexts = texts,
            merchantName = store.merchant,
            addressLine = store.address,
            stopsCount = stops,
            badgeLabel = store.badge,
            simulatedCurrentAr = currentAr,
            simulatedProjectedAr = projectedAr
        )
    }
}