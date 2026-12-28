package com.dashpilotauto.app

import com.dashpilotauto.app.engine.RealDecisionSequence
import com.dashpilotauto.app.engine.RealDecisionSequence.State
import org.junit.Assert.assertEquals
import org.junit.Test

class RealDecisionSequenceTest {
    @Test fun waitsForActualVoiceAndDelay() {
        val q = RealDecisionSequence()
        assertEquals(State.START_VOICE, q.observe("one", true, 2000, 0))
        val token = q.token()
        assertEquals(State.WAIT_VOICE, q.observe("one", true, 2000, 9000))
        q.voiceResult(token, true, 9000)
        assertEquals(State.WAIT_DELAY, q.observe("one", true, 2000, 10999))
        assertEquals(State.READY, q.observe("one", true, 2000, 11000))
    }
    @Test fun failureNeverAuthorizesClick() {
        val q = RealDecisionSequence()
        q.observe("one", true, 0, 0)
        q.voiceResult(q.token(), false, 1000)
        assertEquals(State.VOICE_FAILED, q.observe("one", true, 0, 99999))
    }
    @Test fun newOfferInvalidatesOldSpeechCallback() {
        val q = RealDecisionSequence()
        q.observe("one", true, 0, 0)
        val old = q.token()
        q.observe("two", true, 0, 10)
        q.voiceResult(old, true, 20)
        assertEquals(State.WAIT_VOICE, q.observe("two", true, 0, 10000))
    }
    @Test fun silentModeHonorsDelay() {
        val q = RealDecisionSequence()
        assertEquals(State.WAIT_DELAY, q.observe("one", false, 3000, 100))
        assertEquals(State.WAIT_DELAY, q.observe("one", false, 3000, 3099))
        assertEquals(State.READY, q.observe("one", false, 3000, 3100))
    }
}
