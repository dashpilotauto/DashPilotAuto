package com.dashpilotauto.app

import com.dashpilotauto.app.engine.RealRejectConfirmation
import org.junit.Assert.*
import org.junit.Test

class RealRejectConfirmationTest {
    @Test fun bareOfferIsNotConfirmation() {
        assertFalse(RealRejectConfirmation.dialog(listOf("Aceptar", "Rechazar", "$12")))
        assertFalse(RealRejectConfirmation.dialog(listOf("Rechazar oferta")))
    }
    @Test fun confirmsExplicitDialogInSpanishAndEnglish() {
        assertTrue(RealRejectConfirmation.dialog(listOf("¿Estás seguro de que quieres rechazar esta oferta?", "Rechazar")))
        assertTrue(RealRejectConfirmation.dialog(listOf("Decline offer", "Cancel", "Decline")))
        assertTrue(RealRejectConfirmation.dialog(listOf("¿Rechazar esta oferta?", "Mantener la oferta", "Rechazar")))
    }
    @Test fun distinguishesCancelFromConfirm() {
        assertFalse(RealRejectConfirmation.isConfirm("No rechazar"))
        assertTrue(RealRejectConfirmation.isCancel("No rechazar"))
        assertTrue(RealRejectConfirmation.isConfirm("Decline anyway"))
    }
    @Test fun pendingIsBounded() {
        assertTrue(RealRejectConfirmation.active(1000L, 30000L))
        assertFalse(RealRejectConfirmation.active(1000L, 31000L))
        assertFalse(RealRejectConfirmation.active(1000L, 0L))
    }
}
