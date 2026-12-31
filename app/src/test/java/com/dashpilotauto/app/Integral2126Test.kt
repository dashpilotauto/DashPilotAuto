package com.dashpilotauto.app
import com.dashpilotauto.app.engine.RealDecisionSequence
import com.dashpilotauto.app.engine.RealDecisionSequence.State
import org.junit.Assert.*
import org.junit.Test
class Integral2126Test {
    @Test fun timeoutNeverAuthorizesClick() {
        val s = RealDecisionSequence()
        assertEquals(State.START_VOICE, s.observe("A",true,2000,100))
        val token = s.token()
        assertEquals(2000L,s.remaining(2000,200))
        assertEquals(State.VOICE_FAILED,s.observe("A",true,2000,16100))
        s.voiceResult(token,true,16200)
        assertEquals(State.VOICE_FAILED,s.observe("A",true,2000,20000))
    }
    @Test fun lateCallbackCannotAuthorize() {
        val s = RealDecisionSequence()
        s.observe("A",true,1000,0)
        s.voiceResult(s.token(),true,16000)
        assertEquals(State.VOICE_FAILED,s.observe("A",true,1000,20000))
    }
    @Test fun silentDelayAndFreshOffer() {
        val s = RealDecisionSequence()
        assertEquals(State.WAIT_DELAY,s.observe("A",false,2000,100))
        assertEquals(1000L,s.remaining(2000,1100))
        assertEquals(State.READY,s.observe("A",false,2000,2100))
        assertEquals(State.WAIT_DELAY,s.observe("B",false,2000,2100))
    }
}
