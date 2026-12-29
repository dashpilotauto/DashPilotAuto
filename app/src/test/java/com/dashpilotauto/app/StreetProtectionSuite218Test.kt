package com.dashpilotauto.app

import com.dashpilotauto.app.engine.CrossAppMutex
import com.dashpilotauto.app.engine.DelicateItemsAlertEngine
import com.dashpilotauto.app.engine.WatchdogHealthState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StreetProtectionSuite218Test {

    @Before
    fun setup() {
        DelicateItemsAlertEngine.resetDedupeForTest()
        CrossAppMutex.release()
    }

    @Test
    fun delicateItemsDetectsDrinksSoupAndDedupes() {
        val t0 = 1_000_000L
        val r1 = DelicateItemsAlertEngine.evaluateTexts(listOf("2x Large Soda", "Chicken Soup"), nowMs = t0)
        assertTrue(r1.shouldAlert)
        assertTrue(r1.matchedKeywords.contains("soda"))
        assertTrue(r1.matchedKeywords.contains("soup"))

        val r2 = DelicateItemsAlertEngine.evaluateTexts(listOf("2x Large Soda", "Chicken Soup"), nowMs = t0 + 5_000L)
        assertFalse(r2.shouldAlert)

        val r3 = DelicateItemsAlertEngine.evaluateTexts(listOf("2x Large Soda", "Chicken Soup"), nowMs = t0 + 35_000L)
        assertTrue(r3.shouldAlert)
    }

    @Test
    fun crossAppMutexBlocksDifferentAppAndAllowsSameApp() {
        val (ok1, _) = CrossAppMutex.evaluateAndAcquire("com.doordash.driverapp", nowMs = 10_000L)
        assertTrue(ok1)
        val (okSame, _) = CrossAppMutex.evaluateAndAcquire("com.doordash.driverapp", nowMs = 15_000L)
        assertTrue(okSame)
        val (okOther, warn) = CrossAppMutex.evaluateAndAcquire("com.ubercab.driver", nowMs = 20_000L)
        assertFalse(okOther)
        assertTrue(warn.contains("DoorDash"))
        assertTrue(warn.contains("Uber Eats"))

        CrossAppMutex.release()
        val (okAfter, _) = CrossAppMutex.evaluateAndAcquire("com.ubercab.driver", nowMs = 25_000L)
        assertTrue(okAfter)
        assertEquals("Uber Eats", CrossAppMutex.state.value.activePlatformLabel)
    }

    @Test
    fun watchdogDetectsStaleHeartbeat() {
        val h = WatchdogHealthState(lastEventAtMs = 1_000_000L, staleThresholdSec = 180)
        assertFalse(h.isHeartbeatStale(1_060_000L))
        assertTrue(h.isHeartbeatStale(1_250_000L))
    }
}
