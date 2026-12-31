package com.dashpilotauto.app
import com.dashpilotauto.app.engine.DeliveryStageDetectionEngine
import com.dashpilotauto.app.engine.DeliveryObservedStage
import com.dashpilotauto.app.engine.RealMessageVisibility
import org.junit.Assert.*
import org.junit.Test
class RealScreens2126Test {
    @Test fun storeAndDeliveryScreens() {
        assertEquals(DeliveryObservedStage.ARRIVED_STORE, DeliveryStageDetectionEngine.detect(
            listOf("Llegaste a tiempo","Orden para","Cliente A","Comenzar retiro"),true).stage)
        assertEquals(DeliveryObservedStage.DELIVERY_CONTEXT, DeliveryStageDetectionEngine.detect(
            listOf("Entregar a Cliente B","Mensaje","Indicaciones"),true).stage)
    }
    @Test fun outgoingRequiresEvidence() {
        val body = "Hola, ya recogí tu pedido."
        assertEquals(1,RealMessageVisibility.confirmedOutgoingCount(listOf(body,"Enviado el justo ahora"),body))
        assertEquals(0,RealMessageVisibility.confirmedOutgoingCount(listOf(body,"Escribir mensaje"),body))
    }
}
