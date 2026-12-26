package com.dashpilotauto.app

import com.dashpilotauto.app.engine.MessageStudioEngine
import com.dashpilotauto.app.data.ProfessionalMessageLibrary
import org.junit.Assert.*
import org.junit.Test

class MessageStudioEngineTest {

    @Test
    fun acceptsValidMessage() {
        val result = MessageStudioEngine.validate(
            "Saludo",
            "Hello! Thank you."
        )

        assertTrue(result.valid)
        assertFalse(result.hasVariables)
    }

    @Test
    fun rejectsBlankMessage() {
        assertFalse(
            MessageStudioEngine.validate("Saludo", "").valid
        )
    }

    @Test
    fun rejectsUnknownVariables() {
        assertFalse(
            MessageStudioEngine.validate(
                "Saludo",
                "Hola {desconocido}"
            ).valid
        )
    }

    @Test
    fun recognizesSupportedVariables() {
        val result = MessageStudioEngine.validate(
            "Saludo",
            "Hola {cliente}, estoy en {tienda}."
        )

        assertTrue(result.valid)
        assertTrue(result.hasVariables)
    }

    @Test
    fun replacesOnlyKnownPreviewVariables() {
        assertEquals(
            "Hola Alex, estoy en Panda Express.",
            MessageStudioEngine.preview(
                "Hola {cliente}, estoy en {tienda}."
            )
        )
    }

    @Test
    fun rejectsMalformedVariables() {
        assertFalse(
            MessageStudioEngine.validate(
                "Saludo", "Hola {cliente"
            ).valid
        )
    }

    @Test
    fun detectsDuplicateBody() {
        assertTrue(
            MessageStudioEngine.isDuplicate(
                "New title",
                "  HELLO!  Thank you. ",
                listOf("Old title" to "Hello! Thank you.")
            )
        )
    }

    @Test
    fun detectsDuplicateTitle() {
        assertTrue(
            MessageStudioEngine.isDuplicate(
                "saludo",
                "Nuevo contenido",
                listOf("Saludo" to "Texto original")
            )
        )
    }

    @Test
    fun rejectsExcessivelyLongBody() {
        assertFalse(
            MessageStudioEngine.validate(
                "Título",
                "a".repeat(501)
            ).valid
        )
    }

    @Test
    fun libraryContainsValidMessages() {
        ProfessionalMessageLibrary.messages.forEach {
            assertTrue(
                MessageStudioEngine.validate(
                    it.title, it.english
                ).valid
            )

            assertTrue(
                MessageStudioEngine.validate(
                    it.title, it.spanish
                ).valid
            )
        }
    }
}
