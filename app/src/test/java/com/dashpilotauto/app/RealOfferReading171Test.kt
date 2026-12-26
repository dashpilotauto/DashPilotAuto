package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealOfferReading171Test {
    @Test fun ignoresExplicitAuxiliaryAmounts() {
        val probe = RealOfferReadOnlyEngine.inspect(listOf("$25.10", "Propina: $4.00",
            "Pago base $5.00", "Este dash $151.37", "7.1 mi · 33 min"))
        assertEquals(RealOfferReadOnly(25.10, 7.1, 33), probe.metrics)
        assertEquals("pay=1 miles=1 minutes=1", probe.summary)
    }
    @Test fun commaDecimalAndSingularUnits() {
        assertEquals(RealOfferReadOnly(12.5, 1.0, 20),
            RealOfferReadOnlyEngine.read(listOf("$12,50", "1 milla", "20 mins")))
    }
    @Test fun distinctTotalsNeverSelectHighestOrLowest() {
        val probe = RealOfferReadOnlyEngine.inspect(listOf("$9.00", "$12.00", "3 mi", "15 min"))
        assertNull(probe.metrics)
        assertTrue(probe.contradictory)
        assertFalse(RealOfferDisplayPolicy.mayHold(probe, true, 1000, 2000))
    }
    @Test fun incompleteDataNeverProducesActionMetrics() {
        val probe = RealOfferReadOnlyEngine.inspect(listOf("$12.00", "3 mi"))
        assertNull(probe.metrics)
        assertEquals(0, probe.minutesCount)
        assertTrue(RealOfferDisplayPolicy.mayHold(probe, true, 1000L, 4000L))
    }
    @Test fun displayGraceExpiresAndRequiresSameWindow() {
        val partial = RealOfferReadOnlyEngine.inspect(listOf("Aceptar", "Rechazar"))
        assertFalse(RealOfferDisplayPolicy.mayHold(partial, false, 1000L, 2000L))
        assertFalse(RealOfferDisplayPolicy.mayHold(partial, true, 1000L, 5001L))
        assertFalse(RealOfferDisplayPolicy.mayHold(partial, true, 1000L, 999L))
    }
    @Test fun duplicatedAccessibilityLabelsDoNotCreateConflict() {
        val probe = RealOfferReadOnlyEngine.inspect(listOf("$12.00", "$12.00", "3 mi", "3 mi", "15 min"))
        assertEquals(RealOfferReadOnly(12.0, 3.0, 15), probe.metrics)
    }
}
