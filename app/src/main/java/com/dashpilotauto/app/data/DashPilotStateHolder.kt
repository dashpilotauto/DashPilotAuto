package com.dashpilotauto.app.data

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.speech.tts.TextToSpeech
import com.dashpilotauto.app.engine.BubbleVerdictState
import com.dashpilotauto.app.engine.ExtractedDeliveryIntel
import com.dashpilotauto.app.engine.FilterProfile
import com.dashpilotauto.app.engine.GateRecord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

data class DashPilotUiState(
    val versionName: String = "v0.1.1",
    val versionCode: Int = 2,
    val autoPilotEnabled: Boolean = true,
    val isPausedByKillSwitch: Boolean = false,
    val bubbleVisible: Boolean = true,
    val bubbleSizeDp: Int = 64,
    val lastArCurrentPercent: Int? = null,
    val lastArProjectedPercent: Int? = null,
    val lastStatusText: String = "Listo para escuchar ofertas de DoorDash",
    val lastDecisionReason: String = "Sin decisiones aún",
    val verdictState: BubbleVerdictState = BubbleVerdictState.IDLE_LISTENING,
    val activeProfileIndex: Int = 0,
    val profiles: List<FilterProfile> = defaultProfiles(),
    val gateRecords: List<GateRecord> = emptyList(),
    val latestIntel: ExtractedDeliveryIntel? = null,
    val acceptedCount: Int = 0,
    val declinedCount: Int = 0
) {
    val activeProfile: FilterProfile
        get() = profiles.getOrElse(activeProfileIndex) { profiles.first() }
}

private fun defaultProfiles(): List<FilterProfile> = listOf(
    FilterProfile(
        id = "peak_dfw",
        name = "Hora Pico DFW",
        minPayoutDollars = 8.00,
        minDollarsPerMile = 1.90,
        minMiles = 1.0,
        maxMiles = 15.0,
        minMinutes = 1,
        maxMinutes = 40,
        apartmentExtraDollars = 2.00,
        arFloorPercent = 25,
        activeWindowLabel = "11:00–14:00 / 17:00–21:30"
    ),
    FilterProfile(
        id = "custom_open",
        name = "Rango Abierto 1–500",
        minPayoutDollars = 6.00,
        minDollarsPerMile = 1.50,
        minMiles = 1.0,
        maxMiles = 500.0,
        minMinutes = 1,
        maxMinutes = 500,
        apartmentExtraDollars = 0.0,
        arFloorPercent = 10,
        activeWindowLabel = "Personalizado"
    )
)

object DashPilotStateHolder {

    private val _state = MutableStateFlow(DashPilotUiState())
    val state: StateFlow<DashPilotUiState> = _state.asStateFlow()

    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var initializedFromStorage = false

    fun initContext(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx

        if (!initializedFromStorage) {
            val (loadedProfiles, loadedIdx) = DashPilotStorage.loadProfiles(ctx, defaultProfiles())
            val loadedGates = DashPilotStorage.loadGateRecords(ctx)
            _state.update {
                it.copy(
                    profiles = loadedProfiles,
                    activeProfileIndex = loadedIdx,
                    gateRecords = loadedGates
                )
            }
            initializedFromStorage = true
        }

        if (tts == null) {
            tts = TextToSpeech(ctx) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.getDefault()
                    ttsReady = true
                }
            }
        }
    }

    fun speak(message: String) {
        val current = _state.value
        if (!current.activeProfile.voiceAlertsEnabled || !ttsReady) return
        tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun setAutoPilotEnabled(enabled: Boolean) {
        _state.update {
            it.copy(
                autoPilotEnabled = enabled,
                isPausedByKillSwitch = !enabled,
                verdictState = if (enabled) BubbleVerdictState.IDLE_LISTENING else BubbleVerdictState.PAUSED_AMBER,
                lastStatusText = if (enabled) "Piloto automático activo" else "Piloto automático detenido"
            )
        }
    }

    fun toggleKillSwitchPause() {
        _state.update { current ->
            val nextPaused = !current.isPausedByKillSwitch
            current.copy(
                isPausedByKillSwitch = nextPaused,
                verdictState = if (nextPaused) BubbleVerdictState.PAUSED_AMBER else BubbleVerdictState.IDLE_LISTENING,
                lastStatusText = if (nextPaused) "Pausado desde burbuja (Kill-Switch)" else "Reanudado desde burbuja"
            )
        }
    }

    fun setBubbleVisible(visible: Boolean) {
        _state.update { it.copy(bubbleVisible = visible) }
    }

    fun setBubbleSizeDp(size: Int) {
        val clamped = size.coerceIn(44, 110)
        _state.update { it.copy(bubbleSizeDp = clamped) }
    }

    fun selectProfile(index: Int) {
        _state.update { current ->
            if (index !in current.profiles.indices) return@update current
            appContext?.let { DashPilotStorage.saveProfiles(it, current.profiles, index) }
            current.copy(
                activeProfileIndex = index,
                lastStatusText = "Perfil activo: ${current.profiles[index].name}"
            )
        }
    }

    fun updateActiveProfile(updated: FilterProfile) {
        _state.update { current ->
            val list = current.profiles.toMutableList()
            if (current.activeProfileIndex in list.indices) {
                list[current.activeProfileIndex] = updated
            }
            appContext?.let { DashPilotStorage.saveProfiles(it, list, current.activeProfileIndex) }
            current.copy(profiles = list)
        }
    }

    fun recordAccepted(reason: String) {
        _state.update { current ->
            current.copy(
                acceptedCount = current.acceptedCount + 1,
                verdictState = BubbleVerdictState.ACCEPTED_GREEN,
                lastStatusText = "AUTO-ACEPTADA",
                lastDecisionReason = reason
            )
        }
    }

    fun recordDeclined(reason: String, currentAr: Int?, projectedAr: Int?) {
        _state.update { current ->
            current.copy(
                declinedCount = current.declinedCount + 1,
                lastArCurrentPercent = currentAr ?: current.lastArCurrentPercent,
                lastArProjectedPercent = projectedAr ?: current.lastArProjectedPercent,
                verdictState = BubbleVerdictState.DECLINED_RED,
                lastStatusText = "AUTO-RECHAZADA (DOBLE TOQUE)",
                lastDecisionReason = reason
            )
        }
    }

    fun recordArProjection(currentAr: Int?, projectedAr: Int?, reason: String) {
        _state.update { current ->
            current.copy(
                lastArCurrentPercent = currentAr ?: current.lastArCurrentPercent,
                lastArProjectedPercent = projectedAr ?: current.lastArProjectedPercent,
                verdictState = BubbleVerdictState.PAUSED_AMBER,
                lastStatusText = "AR LEÍDO DE DOORDASH",
                lastDecisionReason = reason
            )
        }
    }

    fun saveExtractedDeliveryIntel(intel: ExtractedDeliveryIntel) {
        if (intel.fullAddress.isNullOrBlank() && intel.gateCodes.isEmpty() && intel.deliveryNotes.isNullOrBlank()) {
            return
        }
        val addressLabel = intel.fullAddress ?: "Dirección en nota"
        val primaryCode = intel.gateCodes.firstOrNull() ?: "Sin código"
        val notesLabel = intel.deliveryNotes ?: ""

        _state.update { current ->
            val existingIndex = current.gateRecords.indexOfFirst {
                it.address.equals(addressLabel, ignoreCase = true)
            }
            val updatedList = current.gateRecords.toMutableList()
            if (existingIndex >= 0) {
                val prev = updatedList[existingIndex]
                val mergedCode = if (primaryCode != "Sin código") primaryCode else prev.gateCode
                updatedList[existingIndex] = prev.copy(
                    gateCode = mergedCode,
                    notes = notesLabel.ifBlank { prev.notes },
                    timestampMillis = System.currentTimeMillis()
                )
            } else if (intel.gateCodes.isNotEmpty() || intel.apartmentOrUnit != null) {
                updatedList.add(
                    0,
                    GateRecord(
                        id = UUID.randomUUID().toString(),
                        address = addressLabel,
                        gateCode = primaryCode,
                        notes = notesLabel,
                        timestampMillis = System.currentTimeMillis()
                    )
                )
            }

            appContext?.let { DashPilotStorage.saveGateRecords(it, updatedList) }

            current.copy(
                latestIntel = intel,
                gateRecords = updatedList,
                verdictState = if (intel.gateCodes.isNotEmpty()) BubbleVerdictState.GATE_ALERT else current.verdictState,
                lastStatusText = if (intel.gateCodes.isNotEmpty()) "Portón guardado: $primaryCode" else "Dirección extraída"
            )
        }
    }

    fun addManualGateRecord(address: String, code: String, notes: String) {
        if (address.isBlank() && code.isBlank()) return
        _state.update { current ->
            val newRecord = GateRecord(
                id = UUID.randomUUID().toString(),
                address = address.trim().ifBlank { "Sin dirección" },
                gateCode = code.trim().ifBlank { "N/A" },
                notes = notes.trim(),
                timestampMillis = System.currentTimeMillis()
            )
            val updated = listOf(newRecord) + current.gateRecords
            appContext?.let { DashPilotStorage.saveGateRecords(it, updated) }
            current.copy(gateRecords = updated)
        }
    }

    fun copyGateCodeToClipboard(context: Context, code: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("DashPilotGateCode", code))
        _state.update {
            it.copy(lastStatusText = "Copiado al portapapeles: $code")
        }
    }
}