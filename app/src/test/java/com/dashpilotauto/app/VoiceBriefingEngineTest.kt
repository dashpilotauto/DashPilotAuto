package com.dashpilotauto.app

import com.dashpilotauto.app.voice.*
import org.junit.Assert.*
import org.junit.Test

class VoiceBriefingEngineTest {

    @Test
    fun formatsOfferData() {
        val phrase = VoiceBriefingEngine.build(
            VoiceProConfig(),
            12.75,
            4.2,
            22
        )

        assertTrue(phrase.contains("12.75 dólares"))
        assertTrue(phrase.contains("4.2 millas"))
        assertTrue(phrase.contains("3.04 dólares por milla"))
    }

    @Test
    fun disabledDataIsNotRead() {
        val phrase = VoiceBriefingEngine.build(
            VoiceProConfig(
                readMiles = false,
                readDpm = false
            ),
            12.75,
            4.2,
            22
        )

        assertFalse(phrase.contains("millas"))
        assertFalse(phrase.contains("por milla"))
    }

    @Test
    fun missingValuesAreNotInvented() {
        val phrase = VoiceBriefingEngine.build(
            VoiceProConfig(),
            null,
            null,
            null
        )

        assertTrue(phrase.contains("Pago no disponible"))
        assertTrue(phrase.contains("Distancia no disponible"))
    }

    @Test
    fun invalidNumbersAreNotSpoken() {
        val phrase = VoiceBriefingEngine.build(
            VoiceProConfig(),
            Double.NaN,
            Double.POSITIVE_INFINITY,
            0
        )

        assertFalse(phrase.contains("NaN"))
        assertFalse(phrase.contains("Infinity"))
    }

    @Test
    fun sportsProfileChangesOpening() {
        val phrase = VoiceBriefingEngine.build(
            VoiceProConfig(
                style = VoiceProStyle.SPORT
            ),
            12.0,
            4.0,
            20
        )

        assertTrue(
            phrase.startsWith("¡Tenemos una oferta!")
        )
    }

    @Test
    fun previewCooldownWorks() {
        assertTrue(
            VoiceBriefingEngine.canPreview(1000L, null)
        )

        assertFalse(
            VoiceBriefingEngine.canPreview(2000L, 1000L)
        )

        assertTrue(
            VoiceBriefingEngine.canPreview(4000L, 1000L)
        )
    }
}
