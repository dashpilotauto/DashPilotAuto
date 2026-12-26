package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class LabOrderLedgerTest {
    private val a = LabOrderIdentity("DD-10001", "Ana", "Tienda A")
    private val b = LabOrderIdentity("DD-10002", "Luis", "Tienda B")

    @Test fun independentAttemptsAndRoutes() {
        val ledger = LabOrderLedger()
        assertTrue(ledger.select(a))
        ledger.state!!.messageAttempts.add(AutoMessageProStage.ARRIVAL)
        ledger.state!!.chatStarts[AutoMessageProStage.ARRIVAL] = 1
        ledger.state!!.routeAttempts.add("TO_STORE")
        ledger.state!!.customerNavigation = true
        assertTrue(ledger.select(b))
        assertTrue(ledger.state!!.messageAttempts.isEmpty())
        assertTrue(ledger.state!!.routeAttempts.isEmpty())
        assertFalse(ledger.state!!.customerNavigation)
        ledger.state!!.messageAttempts.add(AutoMessageProStage.PICKUP)
        assertTrue(ledger.select(a))
        assertEquals(setOf(AutoMessageProStage.ARRIVAL), ledger.state!!.messageAttempts)
        assertEquals(1, ledger.state!!.chatStarts[AutoMessageProStage.ARRIVAL])
        assertEquals(setOf("TO_STORE"), ledger.state!!.routeAttempts)
        assertTrue(ledger.state!!.customerNavigation)
    }

    @Test fun sameIdDifferentRecipientIsBlocked() {
        val ledger = LabOrderLedger()
        assertTrue(ledger.select(a))
        assertFalse(ledger.select(a.copy(recipient = "Otra persona")))
        assertNull(ledger.active)
        assertNull(ledger.state)
    }

    @Test fun deactivationPreservesAttempts() {
        val ledger = LabOrderLedger()
        ledger.select(a)
        ledger.state!!.messageAttempts.add(AutoMessageProStage.COMPLETED)
        ledger.deactivate()
        assertNull(ledger.state)
        ledger.select(a)
        assertTrue(AutoMessageProStage.COMPLETED in ledger.state!!.messageAttempts)
    }

    @Test fun exactIdentityMarkerRequired() {
        val marker = "LAB pedido: DD-10001 | Ana | Tienda A"
        assertEquals(a, LabOrderIdentity.read(listOf(marker, marker)))
        assertNull(LabOrderIdentity.read(listOf("Artículos (DD-10001)", "Ana")))
        assertNull(LabOrderIdentity.read(listOf(marker, "LAB pedido: DD-10002 | Luis | Tienda B")))
        assertNull(LabOrderIdentity.read(listOf("LAB pedido: DD-10001 |  | Tienda A")))
    }
}
