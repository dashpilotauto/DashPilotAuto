package com.dashpilotauto.app.engine

import java.util.UUID
import kotlin.random.Random

object MockOrderSimulator {

    private data class StoreTemplate(
        val merchant: String,
        val address: String,
        val badge: String?,
        val zoneTitle: String,
        val surgeLabel: String?,
        val isShop: Boolean = false
    )

    private val stores = listOf(
        StoreTemplate("Subway", "6402 E Mockingbird Ln, Dallas, 75214 TX", "Pago elevado para Platinum", "Highland Park / Lakewood", "Con mucha demanda +$1"),
        StoreTemplate("Jet's Pizza", "6411 E Northwest Hwy, Dallas, 75231 TX", "Con mucha demanda +$1.50", "Addison / Richardson", "Con mucha demanda +$1.50"),
        StoreTemplate("Chipotle Mexican Grill", "6463 Northwest Highway, Dallas, 75231 TX", "Con mucha demanda +$1.50", "University Park / Vickery", "Con mucha demanda +$1.50"),
        StoreTemplate("Taco Bueno", "7940 North Central Expressway, Dallas, 75206 TX", null, "Vickery Meadow / Audelia", null),
        StoreTemplate("Popeyes Louisiana Kitchen", "1200 W Spring Creek Pkwy, Plano, 75023 TX", "Pago elevado para Platinum", "Plano / Richardson", "Con mucha demanda +$2"),
        StoreTemplate("Zalat Pizza", "3600 Greenville Ave, Dallas, 75206 TX", "Pago elevado para Platinum", "Lower Greenville / Dallas", "Con mucha demanda +$1.50"),
        StoreTemplate("Target (Shop & Deliver)", "2417 N Haskell Ave, Dallas, 75204 TX", "Con mucha demanda +$2.00", "Uptown / Knox", "Con mucha demanda +$2.00", isShop = true),
        StoreTemplate("Raising Cane's", "4100 Legacy Dr, Plano, 75024 TX", null, "Legacy West / Plano", null)
    )

    fun generateNextOffer(
        index: Int,
        scenario: SimulationScenario = SimulationScenario.MIXED_DFW,
        random: Random = Random.Default
    ): ParsedOffer {
        val store = when (scenario) {
            SimulationScenario.HIDDEN_TIP_HUNTER -> stores[index % 2 + 1] // Jet's Pizza / Chipotle
            SimulationScenario.PLATINUM_STREAK -> stores[0] // Subway Platinum
            else -> stores[index % stores.size]
        }

        val payout = when (scenario) {
            SimulationScenario.TRASH_RAIN -> random.nextDouble(3.25, 5.75)
            SimulationScenario.PLATINUM_STREAK -> random.nextDouble(8.10, 14.50)
            SimulationScenario.HIDDEN_TIP_HUNTER -> random.nextDouble(6.75, 9.50)
            SimulationScenario.MULTI_STACK -> random.nextDouble(14.50, 23.00)
            SimulationScenario.AR_SHIELD_TEST -> random.nextDouble(4.25, 6.00)
            SimulationScenario.MIXED_DFW -> when (index % 4) {
                0 -> random.nextDouble(4.50, 6.50)
                1 -> random.nextDouble(8.10, 16.70)
                2 -> random.nextDouble(6.80, 11.50)
                else -> random.nextDouble(15.00, 25.50)
            }
        }
        val roundedPayout = Math.round(payout * 100.0) / 100.0

        val miles = when (scenario) {
            SimulationScenario.TRASH_RAIN -> random.nextDouble(5.8, 12.4)
            SimulationScenario.PLATINUM_STREAK -> random.nextDouble(2.1, 4.2)
            SimulationScenario.HIDDEN_TIP_HUNTER -> random.nextDouble(2.3, 4.1)
            SimulationScenario.MULTI_STACK -> random.nextDouble(8.5, 14.7)
            SimulationScenario.AR_SHIELD_TEST -> random.nextDouble(6.2, 10.5)
            SimulationScenario.MIXED_DFW -> when (index % 4) {
                0 -> random.nextDouble(5.2, 10.8)
                1 -> random.nextDouble(2.2, 5.5)
                2 -> random.nextDouble(3.1, 7.5)
                else -> random.nextDouble(4.0, 14.7)
            }
        }
        val roundedMiles = Math.round(miles * 10.0) / 10.0

        val minutes = (roundedMiles * random.nextDouble(2.7, 4.5)).toInt().coerceIn(9, 52)
        val stops = when (scenario) {
            SimulationScenario.MULTI_STACK -> random.nextInt(3, 5)
            else -> if (index % 3 == 0) 4 else 2
        }
        val isStacked = stops >= 3
        val hasApt = index % 4 == 0
        val shopItems = if (store.isShop) random.nextInt(3, 16) else 0

        val currentAr = if (scenario == SimulationScenario.AR_SHIELD_TEST) 29 else random.nextInt(31, 36)
        val arStaysSame = when (scenario) {
            SimulationScenario.AR_SHIELD_TEST -> false
            else -> index % 2 == 1
        }
        val projectedAr = if (arStaysSame) currentAr else (currentAr - 1).coerceAtLeast(0)
        val basePay = if (scenario == SimulationScenario.TRASH_RAIN) roundedPayout else 2.50

        val leg1Pay = Math.round((roundedPayout * 0.62) * 100.0) / 100.0
        val leg2Pay = Math.round((roundedPayout - leg1Pay) * 100.0) / 100.0
        val leg1Miles = Math.round((roundedMiles * 0.45) * 10.0) / 10.0
        val leg2Miles = (Math.round((roundedMiles - leg1Miles) * 10.0) / 10.0).coerceAtLeast(0.5)

        val legs = if (isStacked) {
            listOf(
                OfferLeg(store.merchant, leg1Pay, leg1Miles, (minutes / 2).coerceAtLeast(5), hasApt),
                OfferLeg("Chipotle Mexican Grill", leg2Pay, leg2Miles, (minutes / 2).coerceAtLeast(5), false)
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
            if (hasApt) "Apt 312" else null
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
            isShopAndDeliver = store.isShop,
            shopItemsCount = shopItems,
            estimatedBasePay = basePay,
            simulatedCurrentAr = currentAr,
            simulatedProjectedAr = projectedAr,
            mapZoneTitle = store.zoneTitle,
            mapSurgeLabel = store.surgeLabel
        )
    }
}
