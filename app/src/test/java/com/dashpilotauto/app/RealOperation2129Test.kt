package com.dashpilotauto.app

import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RealOperation2129Test {
    @Test fun storeIconAndHeader() {
        val controls = listOf("Orden para", "Cliente A", "Comenzar retiro").map { SmartChatControl(text = it) } +
            SmartChatControl(resourceId = "app:id/btnChat", clickable = true)
        assertEquals("ARRIVED_STORE", RealScreenProbeEngine.inspect(controls, true, false).stage)
        assertTrue(RealButtonSemantics.isChatEntry("Chatear con el cliente"))
        assertFalse(RealButtonSemantics.isEntryId("app:id/btnCall"))
        assertTrue(RealButtonSemantics.forbiddenChatTarget(listOf("Llamar al cliente")))
    }
    @Test fun sendEvidence() {
        assertTrue(RealButtonSemantics.isSendId("app:id/btnSendMessage"))
        assertFalse(RealButtonSemantics.isSendId("app:id/resend"))
        assertFalse(RealButtonSemantics.isChatSend("Enviar foto"))
        assertTrue(RealButtonSemantics.isChatSend("Enviar un mensaje"))
        val msg = "Ya salí"
        assertEquals(1,RealMessageVisibility.confirmedOutgoingCount(listOf("$msg, Enviado el justo ahora"),msg))
        assertEquals(0,RealMessageVisibility.confirmedOutgoingCount(listOf(msg,"Recibido"),msg))
    }
    @Test fun voiceFailureAndStaleCompletion() {
        val seq = RealDecisionSequence()
        seq.observe("A",true,500L,0L)
        val previous = seq.token()
        seq.voiceResult(previous,false,10L)
        assertEquals(RealDecisionSequence.State.VOICE_FAILED,seq.observe("A",true,500L,20L))
        seq.observe("B",true,500L,40L)
        seq.voiceResult(previous,true,60L)
        assertEquals(RealDecisionSequence.State.WAIT_VOICE,seq.observe("B",true,500L,1000L))
        seq.voiceResult(seq.token(),true,1200L)
        assertEquals(RealDecisionSequence.State.WAIT_DELAY,seq.observe("B",true,500L,1699L))
        assertEquals(RealDecisionSequence.State.READY,seq.observe("B",true,500L,1700L))
    }
    @Test fun directionsNeedContext() {
        assertTrue(RouteLaunchProEngine.isDirectionsLabel("Iniciar navegación"))
        assertFalse(RouteLaunchProEngine.isDirectionsLabel("Fotos e indicaciones para la entrega"))
        assertNull(RouteLaunchProEngine.createRealDoorDashPlan("UNKNOWN",listOf("Indicaciones")))
    }
}
