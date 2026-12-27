package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RouteLaunchProEngineTest {

    private val storeScreen = listOf(
        "Recoger desde",
        "Restaurante de ejemplo",
        "123 Example Ave",
        "Indicaciones",
        "Llegue a la tienda"
    )

    private val customerScreen = listOf(
        "Entregar a Cliente",
        "456 Example Street",
        "Mensaje",
        "Continuar",
        "Indicaciones"
    )

    @Test
    fun detectsStoreRoute() {

        val plan = RouteLaunchProEngine.createPlan(
            "TO_STORE",
            storeScreen
        )

        assertEquals(
            RouteLegPro.TO_STORE,
            plan?.leg
        )
    }

    @Test
    fun detectsCustomerRoute() {

        val plan = RouteLaunchProEngine.createPlan(
            "DELIVERY_CONTEXT",
            customerScreen
        )

        assertEquals(
            RouteLegPro.TO_CUSTOMER,
            plan?.leg
        )
    }

    @Test
    fun blocksOfferScreen() {

        assertNull(
            RouteLaunchProEngine.createPlan(
                "TO_STORE",
                storeScreen + "Aceptar"
            )
        )
    }

    @Test
    fun blocksReceiptScanner() {

        assertNull(
            RouteLaunchProEngine.createPlan(
                "RECEIPT_SCAN",
                storeScreen
            )
        )
    }

    @Test
    fun blocksPhotoScreen() {

        assertNull(
            RouteLaunchProEngine.createPlan(
                "PHOTO_PENDING",
                customerScreen
            )
        )
    }

    @Test
    fun blocksNavigationScreen() {

        assertNull(
            RouteLaunchProEngine.createPlan(
                "NAVIGATION",
                storeScreen
            )
        )
    }

    @Test
    fun blocksAmbiguousStage() {

        assertNull(
            RouteLaunchProEngine.createPlan(
                "TO_STORE",
                storeScreen,
                ambiguous = true
            )
        )
    }

    @Test
    fun blocksMultipleAddresses() {

        assertNull(
            RouteLaunchProEngine.createPlan(
                "TO_STORE",
                storeScreen + "999 Other Road"
            )
        )
    }

    @Test
    fun doesNotInferDestinationFromOtherText() {
        assertNull(RouteLaunchProEngine.createPlan("TO_STORE",
            listOf("Recoger desde", "Restaurante de ejemplo", "Indicaciones", "Recoger antes de 8:13")))
    }

    @Test
    fun repeatedSameAddressIsNotAmbiguous() {
        assertNotNull(RouteLaunchProEngine.createPlan("TO_STORE",
            listOf("123 Main St NE", "123 MAIN ST NE", "Indicaciones")))
    }

    @Test
    fun producesStableDestinationKey() {

        val first = RouteLaunchProEngine.createPlan(
            "TO_STORE",
            storeScreen
        )

        val second = RouteLaunchProEngine.createPlan(
            "TO_STORE",
            storeScreen.map { it.uppercase() }
        )

        assertNotNull(first)
        assertEquals(first, second)
    }

    @Test
    fun separatesStoreAndDeliveryLegs() {

        val first = RouteLaunchProEngine.createPlan(
            "TO_STORE",
            storeScreen
        )

        val second = RouteLaunchProEngine.createPlan(
            "DELIVERY_CONTEXT",
            storeScreen
        )

        assertNotNull(first)
        assertNotNull(second)

        assertNotEquals(
            first?.destinationKey,
            second?.destinationKey
        )
    }
}
