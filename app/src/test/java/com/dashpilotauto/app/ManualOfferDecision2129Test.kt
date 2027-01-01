package com.dashpilotauto.app

import com.dashpilotauto.app.engine.AutoMessageBodyChoice
import com.dashpilotauto.app.engine.ManualOfferDecision
import com.dashpilotauto.app.engine.RealOfferReadOnly
import org.junit.Assert.*
import org.junit.Test

class ManualOfferDecision2129Test {
    private fun from(button: String = "ACCEPT", hasOffer: Boolean = true, phase: String = "ANTES",
                     verdict: String = "ANALISIS_REAL_OPERATIVO", payout: Double = 9.25) =
        ManualOfferDecision.from(button, hasOffer, phase, verdict, payout, 4.2, 22, 1000L)
    private val shown = RealOfferReadOnly(9.25, 4.2, 22)

    @Test fun bubbleButtonsMapToRealActions() {
        assertEquals("ACCEPT", from("ACCEPT")!!.action)
        assertEquals("DECLINE", from("REJECT")!!.action)
        assertNull(from("OTHER"))
    }
    @Test fun onlyAVisibleRealOfferCanBeDecided() {
        assertNull(from(hasOffer = false)); assertNull(from(phase = "DESPUES_REAL"))
        assertNull(from(verdict = "ACEPTAR")); assertNull(from(payout = 0.0))
    }
    @Test fun neverAppliesToAnotherOfferOrAfterExpiry() {
        val d = from()!!
        assertTrue(d.matches(shown, 1000L)); assertTrue(d.matches(shown, 9000L))
        assertFalse(d.matches(shown, 9001L)); assertFalse(d.matches(shown, 999L))
        assertFalse(d.matches(shown.copy(payout = 4.0), 1500L))
    }
    @Test fun proRuleWithoutTemplateKeepsActiveClassicMessage() {
        assertEquals("clásico", AutoMessageBodyChoice.choose(true, null, null, true, "clásico"))
        assertEquals("clásico", AutoMessageBodyChoice.choose(false, null, null, true, "clásico"))
        assertEquals("pro", AutoMessageBodyChoice.choose(true, 7L, "pro", true, "clásico"))
    }
    @Test fun neverInventsAMessage() {
        assertNull(AutoMessageBodyChoice.choose(true, null, null, false, "clásico"))
        assertNull(AutoMessageBodyChoice.choose(true, 7L, null, true, "clásico"))
        assertNull(AutoMessageBodyChoice.choose(false, 7L, "pro", false, "clásico"))
        assertNull(AutoMessageBodyChoice.choose(true, null, null, true, " "))
    }
}
