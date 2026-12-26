package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class MultiOrderSessionEngineTest {

    @Test
    fun separatesMultipleOrders() {

        val engine = MultiOrderSessionEngine()

        engine.observe(
            OrderIdentityEvidence("order-a", "client-a"),
            "ARRIVED_STORE",
            100L
        )

        val result = engine.observe(
            OrderIdentityEvidence("order-b", "client-b"),
            "ARRIVED_STORE",
            200L
        )

        assertEquals(2, result.activeSessions)
    }

    @Test
    fun sameNameDifferentOrdersStaySeparate() {

        val engine = MultiOrderSessionEngine()

        engine.observe(
            OrderIdentityEvidence("order-a", "alex"),
            "ARRIVED_STORE",
            100L
        )

        val result = engine.observe(
            OrderIdentityEvidence("order-b", "alex"),
            "DELIVERY_CONTEXT",
            200L
        )

        assertEquals(2, result.activeSessions)
    }

    @Test
    fun doesNotTrustNameAlone() {

        val engine = MultiOrderSessionEngine()

        val result = engine.observe(
            OrderIdentityEvidence(null, "alex"),
            "ARRIVED_STORE",
            100L
        )

        assertEquals(
            OrderIdentityState.UNVERIFIED,
            result.state
        )
    }

    @Test
    fun rejectsConflictingRecipient() {

        val engine = MultiOrderSessionEngine()

        engine.observe(
            OrderIdentityEvidence("order-a", "alex"),
            "ARRIVED_STORE",
            100L
        )

        val result = engine.observe(
            OrderIdentityEvidence("order-a", "sam"),
            "DELIVERY_CONTEXT",
            200L
        )

        assertEquals(
            OrderIdentityState.CONFLICT,
            result.state
        )
    }

    @Test
    fun expiresOldSessions() {

        val engine = MultiOrderSessionEngine(
            expirationMs = 1000L
        )

        engine.observe(
            OrderIdentityEvidence("order-a", "alex"),
            "ARRIVED_STORE",
            100L
        )

        val result = engine.observe(
            OrderIdentityEvidence(null, null),
            "UNKNOWN",
            1100L
        )

        assertEquals(0, result.activeSessions)
    }

    @Test
    fun readsReceiptEvidence() {

        val evidence =
            MultiOrderSessionEngine.extractEvidence(
                texts = listOf(
                    "Escanear el nombre del cliente",
                    "Centrarse en Alex P",
                    "#ab123 · DoorDash",
                    "Sin recibo"
                ),
                stage = "RECEIPT_SCAN"
            )

        assertEquals("ab123", evidence.orderKey)
        assertEquals("alex p", evidence.recipientKey)
    }

    @Test
    fun doesNotReuseOrderWhenIdIsMissing() {

        val evidence =
            MultiOrderSessionEngine.extractEvidence(
                texts = listOf(
                    "Entregar a Alex P",
                    "Mensaje",
                    "Continuar",
                    "Indicaciones"
                ),
                stage = "DELIVERY_CONTEXT"
            )

        assertNull(evidence.orderKey)
        assertEquals("alex p", evidence.recipientKey)
    }

    @Test
    fun ignoresUnverifiedChatText() {

        val evidence =
            MultiOrderSessionEngine.extractEvidence(
                texts = listOf(
                    "Order ID: ab123",
                    "Order for Alex P"
                ),
                stage = "UNKNOWN"
            )

        assertNull(evidence.orderKey)
        assertNull(evidence.recipientKey)
    }

    @Test
    fun rejectsMultipleOrderIds() {

        val evidence =
            MultiOrderSessionEngine.extractEvidence(
                texts = listOf(
                    "Centrarse en Alex P",
                    "#ab123 · DoorDash",
                    "#cd456 · DoorDash"
                ),
                stage = "RECEIPT_SCAN"
            )

        assertNull(evidence.orderKey)
    }
}
