package com.dashpilotauto.app.engine

/** Only used by the synthetic chat transaction. Exact draft equality is mandatory. */
object LabDraftGate {
    fun canDismissIme(
        correctWindow: Boolean,
        imeVisible: Boolean,
        uniqueSend: Boolean,
        entryAbsent: Boolean
    ): Boolean = correctWindow && imeVisible && uniqueSend && entryAbsent

    fun canSend(
        editorPresent: Boolean,
        observed: String?,
        expected: String,
        sendEnabled: Boolean,
        backPresent: Boolean
    ): Boolean =
        editorPresent && expected.isNotBlank() && observed == expected &&
            sendEnabled && backPresent
}
