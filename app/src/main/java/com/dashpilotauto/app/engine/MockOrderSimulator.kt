package com.dashpilotauto.app.engine

import kotlin.math.roundToInt
import kotlin.random.Random

object MockOrderSimulator {

    private data class MerchantSpec(
        val name: String,
        val address: String,
        val zone: String,
        val isGroceryOrConvenience: Boolean,
        val basePay: Double
    )

    private val allMerchants = listOf(
        MerchantSpec("Zalat Pizza", "1522 Greenville Ave, Dallas, TX", "Lower Greenville / Dallas", false, 3.00),
        MerchantSpec("Pecan Lodge", "2702 Main St, Dallas, TX", "Deep Ellum / Dallas", false, 3.50),
        MerchantSpec("Velvet Taco", "3012 N Henderson Ave, Dallas, TX", "Henderson / Knox", false, 3.00),
        MerchantSpec("Cane Rosso", "2612 Commerce St, Dallas, TX", "Deep Ellum / Dallas", false, 3.00),
        MerchantSpec("Loro Asian Smokehouse", "1812 Sylvan Ave, Dallas, TX", "West Dallas / Sylvan", false, 3.25),
        MerchantSpec("Flower Child", "5450 W Lovers Ln, Dallas, TX", "Inwood / Lovers Ln", false, 3.00),
        MerchantSpec("Wingstop", "7302 Gaston Ave, Dallas, TX", "Lakewood / Gaston", false, 2.75),
        MerchantSpec("McDonald's", "4501 McKinney Ave, Dallas, TX", "Uptown / Knox", false, 2.50),
        MerchantSpec("Chick-fil-A", "3900 Lemmon Ave, Dallas, TX", "Oak Lawn / Lemmon", false, 2.75),
        MerchantSpec("DashMart Dallas", "2120 Irving Boulevard, Dallas, TX", "Design District / Irving Blvd", true, 3.50),
        MerchantSpec("7-Eleven", "4200 Abrams Rd, Dallas, TX", "Lakewood / Abrams", true, 2.50),
        MerchantSpec("Walgreens", "5500 Greenville Ave, Dallas, TX", "Lower Greenville / Dallas", true, 3.00),
        MerchantSpec("CVS", "3105 Lemmon Ave, Dallas, TX", "Oak Lawn / Dallas", true, 3.00),
        MerchantSpec("Dollar General", "6420 E Northwest Hwy, Dallas, TX", "Lake Highlands / Northwest Hwy", true, 2.75)
    )

    private enum class HousingPattern(val label: String, val isApt: Boolean, val stops: Int) {
        SINGLE_HOUSE("Casa", false, 1),
        SINGLE_APT("Apartamento", true, 1),
        DOUBLE_HOUSE("Doble Casa", false, 2),
        DOUBLE_APT("Doble Apartamento", true, 2),
        MIXED_HOUSE_APT("Casa + Apartamento", true, 2)
    }

    fun generateNextOffer(index: Int, scenario: SimulationScenario = SimulationScenario.MIXED_DFW): ParsedOffer {
        val rng = Random(System.nanoTime() + index * 9973L)
        val merchant = allMerchants[(index + rng.nextInt(allMerchants.size)) % allMerchants.size]

        val housing = when (scenario) {
            SimulationScenario.MULTI_STACK -> {
                val stackChoices = listOf(
                    HousingPattern.DOUBLE_HOUSE,
                    HousingPattern.DOUBLE_APT,
                    HousingPattern.MIXED_HOUSE_APT
                )
                stackChoices[index % stackChoices.size]
            }
            else -> HousingPattern.entries[(index + rng.nextInt(HousingPattern.entries.size)) % HousingPattern.entries.size]
        }

        val isStacked = housing.stops >= 2
        val miles = when (scenario) {
            SimulationScenario.TRASH_RAIN -> rng.nextDouble(6.5, 19.5)
            SimulationScenario.PLATINUM_STREAK,
            SimulationScenario.HIDDEN_TIP_HUNTER -> rng.nextDouble(1.2, 6.8)
            else -> rng.nextDouble(0.9, 15.5)
        }
        val roundedMiles = ((miles * 10.0).roundToInt() / 10.0).coerceAtLeast(0.5)

        val paceMinPerMile = when (scenario) {
            SimulationScenario.TRASH_RAIN -> rng.nextDouble(5.5, 9.5)
            else -> rng.nextDouble(3.4, 7.2)
        }
        val minutes = (roundedMiles * paceMinPerMile).roundToInt().coerceIn(4, 52)

        val payout = when (scenario) {
            SimulationScenario.TRASH_RAIN -> {
                val base = merchant.basePay + rng.nextDouble(0.25, 3.20)
                minOf(base, roundedMiles * rng.nextDouble(0.65, 1.25))
            }
            SimulationScenario.PLATINUM_STREAK -> roundedMiles * rng.nextDouble(2.15, 3.40) + rng.nextDouble(1.5, 5.0)
            SimulationScenario.HIDDEN_TIP_HUNTER -> {
                val boost = if (merchant.isGroceryOrConvenience) 3.5 else 4.5
                maxOf(profileSafeFloor(roundedMiles), roundedMiles * rng.nextDouble(2.0, 3.2) + boost)
            }
            SimulationScenario.MULTI_STACK -> roundedMiles * rng.nextDouble(1.35, 2.85) + rng.nextDouble(2.0, 7.5)
            SimulationScenario.AR_SHIELD_TEST -> roundedMiles * rng.nextDouble(1.10, 1.65)
            SimulationScenario.MIXED_DFW -> roundedMiles * rng.nextDouble(1.15, 3.10) + rng.nextDouble(0.5, 4.5)
        }
        val roundedPayout = ((payout * 100.0).roundToInt() / 100.0).coerceAtLeast(2.75)

        val currAr = when (scenario) {
            SimulationScenario.AR_SHIELD_TEST -> 26
            SimulationScenario.PLATINUM_STREAK -> 78
            else -> rng.nextInt(22, 85)
        }
        val arDrops = when (scenario) {
            SimulationScenario.AR_SHIELD_TEST -> true
            SimulationScenario.PLATINUM_STREAK -> false
            else -> rng.nextBoolean()
        }
        val projAr = if (arDrops) (currAr - 1).coerceAtLeast(0) else currAr

        val shopItems = if (merchant.isGroceryOrConvenience) rng.nextInt(1, 18) else 0
        val destSuffix = when (housing) {
            HousingPattern.SINGLE_HOUSE -> "Casa • 4820 Mockingbird Ln"
            HousingPattern.SINGLE_APT -> "Apt 204 • 5910 Abrams Rd"
            HousingPattern.DOUBLE_HOUSE -> "Doble Casa (2 entregas)"
            HousingPattern.DOUBLE_APT -> "Doble Apt B12 y D305"
            HousingPattern.MIXED_HOUSE_APT -> "Casa + Apt 108"
        }

        val legs = if (isStacked) {
            val halfPay = ((roundedPayout / 2.0) * 100.0).roundToInt() / 100.0
            val halfMiles = ((roundedMiles / 2.0) * 10.0).roundToInt() / 10.0
            val halfMins = (minutes / 2).coerceAtLeast(2)
            listOf(
                OfferLeg(merchant.name, halfPay, halfMiles, halfMins, housing == HousingPattern.DOUBLE_APT),
                OfferLeg(merchant.name, roundedPayout - halfPay, (roundedMiles - halfMiles).coerceAtLeast(0.3), halfMins, housing.isApt)
            )
        } else {
            listOf(OfferLeg(merchant.name, roundedPayout, roundedMiles, minutes, housing.isApt))
        }

        val badge = when {
            scenario == SimulationScenario.PLATINUM_STREAK -> "Platinum • Prioridad"
            roundedPayout / roundedMiles >= 2.5 -> "Con mucha demanda +$1.50"
            else -> null
        }

        return ParsedOffer(
            fingerprint = "sim_${index}_${merchant.name}_${housing.name}_${roundedPayout}_${roundedMiles}",
            totalPayout = roundedPayout,
            totalMiles = roundedMiles,
            estimatedMinutes = minutes,
            isStacked = isStacked,
            legs = legs,
            hasApartmentOrBuilding = housing.isApt,
            rawTexts = listOf(
                merchant.name,
                merchant.address,
                destSuffix,
                housing.label,
                "$${"%.2f".format(roundedPayout)} incl. propinas",
                "${roundedMiles} mi • $minutes min"
            ),
            merchantName = merchant.name,
            addressLine = "${merchant.address} → $destSuffix",
            stopsCount = housing.stops,
            badgeLabel = badge,
            isShopAndDeliver = merchant.isGroceryOrConvenience,
            shopItemsCount = shopItems,
            estimatedBasePay = merchant.basePay,
            remainingSeconds = rng.nextInt(5, 42),
            simulatedCurrentAr = currAr,
            simulatedProjectedAr = projAr,
            mapZoneTitle = merchant.zone,
            mapSurgeLabel = badge
        )
    }

    private fun profileSafeFloor(miles: Double): Double = (miles * 1.85).coerceAtLeast(7.50)
}
