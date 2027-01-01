package com.dashpilotauto.app

import com.dashpilotauto.app.engine.DoorDashParser
import com.dashpilotauto.app.engine.RealOfferReadOnlyEngine
import org.junit.Assert.assertEquals
import org.junit.Test

/** El nombre de la tienda confirma la aceptación; un aviso de la tarjeta nunca puede ocupar su lugar. */
class OfferMerchantNoise2129Test {
    private fun merchant(vararg lines: String) =
        DoorDashParser.parseOffer(RealOfferReadOnlyEngine.offerLines(lines.toList()))?.merchantName

    @Test fun simulatorCard() = assertEquals("Chick-fil-A", merchant("Rechazar", "Con mucha demanda +${"$"}1",
        "Pago elevado para Platinum", "${"$"}12.50+", "incl. propinas • Total será mayor",
        "2 paradas (8.1 mi) • 30 min", "Chick-fil-A", "Punto de entrega al cliente", "Aceptar", "0:41"))

    @Test fun spanishDeadlineBeforeStore() = listOf("Entregar antes de las 7:45 p. m.", "Entrega antes de las 7:45 PM",
        "Entregar para las 7:45 p.m.", "Garantizado", "Total garantizado", "El total puede ser mayor",
        "Total será mayor", "41 s", "41", "Pedido para llevar", "Entrega", "Nueva oferta de entrega", "Tarjeta Roja").forEach {
        assertEquals(it, "Chipotle", merchant("${"$"}9.25", it, "4.2 mi", "22 min", "Chipotle", "Aceptar", "Rechazar"))
    }

    @Test fun englishDeadlineBeforeStore() = listOf("Deliver by 7:45 PM", "Deliver before 7:45 PM", "Guaranteed",
        "Guaranteed total", "Total may be higher", "Total will be higher", "Est. total", "41s", "Red Card required",
        "Restaurant pickup", "Accept order").forEach {
        assertEquals(it, "Chipotle", merchant("${"$"}9.25", it, "4.2 mi", "22 min", "Chipotle", "Accept", "Decline"))
    }

    @Test fun realStoresAreKept() = listOf("7-Eleven", "Total Wine & More", "Deli Express", "Red Lobster",
        "Target", "McDonald's", "Entre Amigos", "85C Bakery Cafe", "Express Market").forEach {
        assertEquals(it, merchant("${"$"}9.25", "4.2 mi", "22 min", it, "Customer dropoff", "Accept", "Decline"))
    }

    @Test fun mapControlsNeverBecomeTheStore() {
        val card = arrayOf("${"$"}11.25", "incl. propinas", "2 paradas (14.0 mi) • 108 min", "7-Eleven",
            "6102 Greenville Ave, Dallas, TX 75206", "Punto de entrega al cliente", "Aceptar", "0:39")
        assertEquals("7-Eleven", merchant(*card))
        listOf("Filtros", "Filters", "Ajustes", "Mi ubicación", "Zona de Dallas").forEach {
            assertEquals(it, "7-Eleven", merchant(it, "Rechazar", "Con mucha demanda", *card))
        }
        assertEquals("Velvet Taco + 7-Eleven", merchant("${"$"}12.75", "4 paradas (5.9 mi) • 25 min",
            "Velvet Taco + 7-Eleven", "2 puntos de entrega al cliente", "Aceptar"))
    }

    @Test fun acceptanceRateAfterDecline() {
        fun ar(vararg l: String) = DoorDashParser.parseArProjection(l.toList())?.projectedAfterDeclinePercent
        assertEquals(34, ar("Tu índice de aceptación pasará a", "34%"))
        assertEquals(34, ar("Your acceptance rate will drop to 34%"))
        assertEquals(69, ar("70% → 69%"))
        assertEquals(null, ar("Tu índice de aceptación", "34%"))
        assertEquals(null, ar("Rechazar oferta"))
    }
}
