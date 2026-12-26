package com.dashpilotauto.app.ui

import androidx.compose.runtime.*
import com.dashpilotauto.app.engine.OfferLifecycleAndOptimizationEngine
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.voice.TimeoutExpireBehavior
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay

@Composable
fun PresetsAndOfferTimerControlCard() {
    // Configuraciones de voz y temporizadores restringidas exclusivamente a la pestaña Comando de Voz
}

@Composable
fun ConnectedSimulatorVoiceAndTimerCard(
    hasSimulatedOrder: Boolean,
    onAcceptSimulatedOrder: () -> Unit,
    onRejectSimulatedOrder: () -> Unit,
    onHideSimulatedOrderWhenAutoOff: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        OfferLifecycleAndOptimizationEngine.init(context)
        VoiceCommandEngine.init(context)
    }

    val features by VoiceCommandEngine.bubbleFeatures.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val autoDisappearOn by OfferLifecycleAndOptimizationEngine.autoDisappearEnabled.collectAsState()
    val disappearSec by OfferLifecycleAndOptimizationEngine.disappearAfterSeconds.collectAsState()
    val voiceIsolatedOn by OfferLifecycleAndOptimizationEngine.voiceIsolatedEnabled.collectAsState()

    val bothAutoOff = !features.autoAcceptEnabled && !features.autoRejectEnabled

    LaunchedEffect(bothAutoOff, voiceIsolatedOn, hasSimulatedOrder) {
        if (bothAutoOff && !voiceIsolatedOn && hasSimulatedOrder) {
            onHideSimulatedOrderWhenAutoOff()
        }
    }

    LaunchedEffect(hasSimulatedOrder, windowSec, expireBehavior) {
        if (!hasSimulatedOrder) return@LaunchedEffect
        var actionLeft = windowSec
        while (actionLeft > 0 && hasSimulatedOrder) {
            delay(1000L)
            actionLeft -= 1
        }
        if (actionLeft <= 0 && hasSimulatedOrder) {
            when (expireBehavior) {
                TimeoutExpireBehavior.AUTO_REJECT_ON_EXPIRE -> onRejectSimulatedOrder()
                TimeoutExpireBehavior.AUTO_ACCEPT_IF_PROFITABLE -> onAcceptSimulatedOrder()
                TimeoutExpireBehavior.DO_NOTHING -> Unit
            }
        }
    }

    LaunchedEffect(hasSimulatedOrder, autoDisappearOn, disappearSec) {
        if (!hasSimulatedOrder || !autoDisappearOn) return@LaunchedEffect
        var disappearLeft = disappearSec
        while (disappearLeft > 0 && hasSimulatedOrder) {
            delay(1000L)
            disappearLeft -= 1
        }
        if (disappearLeft <= 0 && hasSimulatedOrder) {
            onHideSimulatedOrderWhenAutoOff()
        }
    }
}
