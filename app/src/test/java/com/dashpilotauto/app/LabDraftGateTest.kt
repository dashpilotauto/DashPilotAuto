package com.dashpilotauto.app

import org.junit.Assert.*
import org.junit.Test
import com.dashpilotauto.app.engine.LabDraftGate

class LabDraftGateTest {
    @Test fun exactVerifiedDraftAllowed() {
        assertTrue(LabDraftGate.canSend(true, "Hola", "Hola", true, true))
    }
    @Test fun missingEditorBlocksEvenWithEnabledSend() {
        assertFalse(LabDraftGate.canSend(false, null, "Hola", true, true))
    }
    @Test fun wrongOrPartialDraftBlocks() {
        assertFalse(LabDraftGate.canSend(true, "Hola otro", "Hola", true, true))
    }
    @Test fun controlsMustBeVerified() {
        assertFalse(LabDraftGate.canSend(true, "Hola", "Hola", false, true))
        assertFalse(LabDraftGate.canSend(true, "Hola", "Hola", true, false))
    }
    @Test fun emptyDraftBlocks() {
        assertFalse(LabDraftGate.canSend(true, "", "", true, true))
    }

    @Test fun imeRecoveryDoesNotRequireMissingEditorOrBack() {
        assertTrue(LabDraftGate.canDismissIme(true, true, true, true))
    }

    @Test fun imeRecoveryBlockedOutsideVerifiedChat() {
        assertFalse(LabDraftGate.canDismissIme(false, true, true, true))
        assertFalse(LabDraftGate.canDismissIme(true, false, true, true))
        assertFalse(LabDraftGate.canDismissIme(true, true, false, true))
        assertFalse(LabDraftGate.canDismissIme(true, true, true, false))
    }
}
