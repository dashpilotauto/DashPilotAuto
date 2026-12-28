package com.dashpilotauto.app

import com.dashpilotauto.app.engine.FeatureAudience
import org.junit.Assert.*
import org.junit.Test

class CoreFeatureAudienceTest {
    @Test fun explicitDisableStaysDisabled() {
        listOf(false, 0, "0", "false", null, "invalid").forEach { assertFalse(FeatureAudience.enabledValue(it)) }
        listOf(true, 1, "1", "true").forEach { assertTrue(FeatureAudience.enabledValue(it)) }
    }
    @Test fun audienceAndVersionAreConjunctive() {
        assertTrue(FeatureAudience.permits("flag",32615,"DP-1","Plano","doordash",32615,32620,100,
            setOf("dp-1"),setOf("plano"),setOf("doordash")))
        assertFalse(FeatureAudience.permits("flag",32614,"DP-1","Plano","doordash",32615))
        assertFalse(FeatureAudience.permits("flag",32615,"DP-2",null,null,users=setOf("dp-1")))
        assertFalse(FeatureAudience.permits("flag",32615,"DP-1",null,null,cities=setOf("plano")))
    }
    @Test fun rolloutIsStableAndFailClosed() {
        val result=FeatureAudience.permits("flag",32615,"DP-1",null,null,percent=50)
        repeat(100) { assertEquals(result,FeatureAudience.permits("flag",32615,"DP-1",null,null,percent=50)) }
        assertFalse(FeatureAudience.permits("flag",32615,null,null,null,percent=50))
        assertFalse(FeatureAudience.permits("flag",32615,"DP-1",null,null,percent=0))
        assertFalse(FeatureAudience.permits("flag",32615,"DP-1",null,null,percent=101))
    }
}
