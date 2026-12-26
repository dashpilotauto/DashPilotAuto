package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class LabPersistentHistoryTest {
    private class MemoryBackend : LabHistoryBackend {
        val values = mutableMapOf<String, String>()
        var failWrites = false
        override fun read(key: String): String? = values[key]
        override fun commit(key: String, value: String): Boolean {
            if (failWrites) return false
            values[key] = value
            return true
        }
    }

    private val a = LabOrderIdentity("DD-10001", "Ana", "Tienda A")
    private val b = LabOrderIdentity("DD-10002", "Luis", "Tienda B")
    private val stage = AutoMessageProStage.ARRIVAL
    private val event = LabHistoryEvent.RESERVED

    @Test fun reservationSurvivesNewHistoryInstance() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        assertNotNull(h.open(a))
        assertTrue(h.record(a, h.messageAction(stage), event, 100L))
        val restarted = LabPersistentHistory(backend)
        assertTrue(stage in restarted.open(a)!!.messageAttempts)
        assertFalse(restarted.record(a, h.messageAction(stage), event, 200L))
    }

    @Test fun independentRecipientAndOrderRecords() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        assertNotNull(h.open(a))
        assertNotNull(h.open(b))
        assertTrue(h.record(a, h.messageAction(stage), event, 100L))
        assertTrue(h.open(b)!!.messageAttempts.isEmpty())
        assertNull(h.open(a.copy(recipient = "Otra persona")))
        assertFalse(h.record(a.copy(recipient = "Otra persona"), h.messageAction(stage), event, 200L))
    }

    @Test fun writeFailureBlocksReservation() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        assertNotNull(h.open(a))
        backend.failWrites = true
        assertFalse(h.record(a, h.messageAction(stage), event, 100L))
        assertNull(h.open(b))
    }

    @Test fun verifiedMessageTimelineAndReturn() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        h.open(a)
        val action = h.messageAction(stage)
        assertFalse(h.record(a, action, LabHistoryEvent.VISIBLE, 99L))
        assertTrue(h.record(a, action, event, 100L))
        assertTrue(h.record(a, action, LabHistoryEvent.VISIBLE, 200L))
        assertTrue(h.record(a, action, LabHistoryEvent.RETURNED, 300L))
        assertEquals("RESERVED@100;VISIBLE@200;RETURNED@300", backend.values["DD-10001.$action"])
        assertFalse(h.record(a, action, event, 400L))
    }

    @Test fun uncertainAndObservedAreNotRetried() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        h.open(a)
        val action = h.messageAction(stage)
        assertTrue(h.record(a, action, event, 100L))
        assertTrue(h.record(a, action, LabHistoryEvent.UNCERTAIN, 200L))
        val pickup = h.messageAction(AutoMessageProStage.PICKUP)
        assertTrue(h.record(a, pickup, LabHistoryEvent.OBSERVED, 300L))
        assertEquals(setOf(stage, AutoMessageProStage.PICKUP), h.open(a)!!.messageAttempts)
        assertFalse(h.record(a, action, event, 400L))
    }

    @Test fun routeNavigationSurvivesRestart() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        h.open(a)
        val action = h.routeAction("TO_CUSTOMER")
        assertTrue(h.record(a, action, event, 100L))
        assertFalse(h.open(a)!!.customerNavigation)
        assertTrue(h.record(a, action, LabHistoryEvent.NAVIGATION_VISIBLE, 200L))
        val snap = LabPersistentHistory(backend).open(a)!!
        assertTrue(snap.customerNavigation)
        assertEquals(setOf("TO_CUSTOMER"), snap.routeAttempts)
    }

    @Test fun corruptedHistoryBlocksRatherThanResends() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        h.open(a)
        backend.values["DD-10001.${h.messageAction(stage)}"] = "invalid"
        assertNull(h.open(a))
        assertFalse(h.record(a, h.messageAction(stage), event, 100L))
    }

    @Test fun rawIdentityFieldsAreNotStored() {
        val backend = MemoryBackend()
        val h = LabPersistentHistory(backend)
        h.open(a)
        assertFalse(backend.values.values.any { "Ana" in it || "Tienda A" in it })
        assertEquals(64, backend.values["DD-10001.identity"]!!.length)
    }
}
