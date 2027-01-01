package com.dashpilotauto.app
import com.dashpilotauto.app.engine.*
import org.junit.Assert.*
import org.junit.Test

class RecognitionR2Test {
    private fun screen(vararg labels: String) = RealScreenProbeEngine.inspect(
        labels.map { SmartChatControl(text = it, clickable = true) }, true, false)

    @Test fun countdownAndRoles() {
        assertEquals("OFFER", screen("Aceptar oferta, botón", "Rechazar", "6.5 mi", "45 min").stage)
        assertNotEquals("OFFER", screen("No aceptar", "Rechazar").stage)
        assertFalse(RealRejectConfirmation.dialog(listOf("Rechazar, botón", "Aceptar")))
        assertTrue(RealRejectConfirmation.dialog(listOf("¿Rechazar esta oferta?", "Cancelar, botón")))
        assertFalse(RealRejectConfirmation.isConfirm("No rechazar, botón"))
    }
    @Test fun differentStages() {
        assertEquals("ARRIVED_STORE", screen("Orden para: A", "Iniciar retiro", "Mensaje").stage)
        assertEquals("DELIVERY_CONTEXT", screen("Entregar a Cliente A", "Indicaciones, botón").stage)
        assertTrue(screen("Entregar a Cliente A", "Recoger en Local", "Indicaciones").ambiguous)
        assertFalse(RouteLaunchProEngine.isDirectionsLabel("Fotos e indicaciones para la entrega"))
    }
    @Test fun chatEvidence() {
        assertTrue(RealButtonSemantics.isSendId("app:id/sendIconButton"))
        assertTrue(RealButtonSemantics.isEntryId("app:id/customerMessageIcon"))
        assertTrue(RealButtonSemantics.forbiddenChatTarget(listOf("Enviar foto")))
        assertEquals("ana a",RealActionEvidence.chatIdentity(listOf("Tu cliente: Ana A")).recipientKey)
        assertNull(RealActionEvidence.chatIdentity(listOf("Tu cliente: Ana A","Tu cliente: Ana B")).recipientKey)
        assertFalse(DoorDashLabels.compatible(true,false,true,false,false))
    }
}
