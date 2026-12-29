package com.dashpilotauto.app
import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test
class Training212Test {
    @Test fun requiresAllCorrect() {
        assertTrue(Training212.earnedBadge(listOf(true,false,false)))
        assertFalse(Training212.earnedBadge(listOf(true,false,true)))
        assertFalse(Training212.earnedBadge(emptyList()))
    }
    @Test fun invalidOfferNeverPasses() {
        assertFalse(PracticeOffer212(12.0,0.0,20).passes())
        assertFalse(PracticeOffer212(Double.NaN,2.0,20).passes())
        assertFalse(PracticeOffer212(12.0,3.0,0).passes())
    }
}
