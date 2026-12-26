package com.dashpilotauto.app.ui

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.SmartChatProRuntime
import kotlinx.coroutines.delay

@Composable
fun SmartChatBubbleStatusCard(
    isLightSurface: Boolean,
    accentColor: Color,
    fontScale: Float = 1f
) {

    val snapshot by
        SmartChatProRuntime.state.collectAsState()

    var clock by remember {
        mutableStateOf(SystemClock.elapsedRealtime())
    }

    LaunchedEffect(Unit) {
        while (true) {
            clock = SystemClock.elapsedRealtime()
            delay(1000L)
        }
    }

    val fresh =
        snapshot.observedAtMs > 0L &&
            SystemClock.elapsedRealtime() -
                snapshot.observedAtMs <= 12000L &&
            clock > 0L

    val foreground = if (isLightSurface) {
        Color(0xFF0F172A)
    } else {
        Color(0xFFF1F5F9)
    }

    val secondary = if (isLightSurface) {
        Color(0xFF475569)
    } else {
        Color(0xFFB6C9DE)
    }

    val background = if (isLightSurface) {
        Color(0xFFF1F5F9)
    } else {
        Color(0xFF10263D)
    }

    val accent = if (isLightSurface) {
        Color(0xFF075985)
    } else {
        accentColor
    }

    val positive = if (isLightSurface) {
        Color(0xFF166534)
    } else {
        Color(0xFF86EFAC)
    }

    val warning = if (isLightSurface) {
        Color(0xFF92400E)
    } else {
        Color(0xFFFDE68A)
    }

    val danger = if (isLightSurface) {
        Color(0xFFB91C1C)
    } else {
        Color(0xFFFCA5A5)
    }

    val scale = fontScale.coerceIn(0.85f, 1.4f)

    val stageText = if (!fresh) {
        "Esperando lectura"
    } else if (snapshot.ambiguousStage) {
        "Etapa ambigua"
    } else {
        when (snapshot.stage) {
            "TO_STORE" -> "Hacia restaurante"
            "ARRIVED_STORE" -> "En restaurante"
            "WAITING_ORDER" -> "Esperando pedido"
            "PICKED_UP" -> "Pedido recogido"
            "RECEIPT_SCAN" -> "Escaneo de recibo"
            "NAVIGATION" -> "Navegando"
            "EN_ROUTE" -> "En camino"
            "DELIVERY_CONTEXT" -> "Contexto de entrega"
            "ARRIVED_DESTINATION" -> "Llegada a destino"
            "DELIVERY_CHECKLIST" -> "Verificacion"
            "PHOTO_PENDING" -> "Fotografia pendiente"
            "FINALIZATION_PENDING" -> "Finalizando"
            "DELIVERED" -> "Entrega detectada"
            "ACCESS_NOTICE" -> "Aviso de acceso"
            "LOCATION_ISSUE" -> "Problema de ubicacion"
            else -> "Sin etapa reconocida"
        }
    }

    val chatText = if (!fresh) {
        "Sin lectura reciente"
    } else {
        when (snapshot.chatState) {
            "ENTRY_CANDIDATE" ->
                "Posible boton de chat"
            "CHAT_CANDIDATE" ->
                "Posible conversacion"
            "AMBIGUOUS" ->
                "Controles ambiguos"
            "PROTECTED_SCREEN" ->
                "Pantalla protegida"
            else -> "No detectado"
        }
    }

    val identityText = if (!fresh) {
        "Sin datos recientes"
    } else {
        when (snapshot.identityState) {
            "IDENTIFIED" -> "Pedido identificado"
            "CONFLICT" -> "Conflicto"
            else -> "No verificada"
        }
    }

    val identityColor = if (
        fresh && snapshot.identityState == "CONFLICT"
    ) {
        danger
    } else if (
        fresh && snapshot.identityState == "IDENTIFIED"
    ) {
        positive
    } else {
        warning
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = background,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            1.dp,
            accent.copy(alpha = 0.55f)
        )
    ) {

        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement =
                Arrangement.spacedBy(6.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment =
                    Alignment.CenterVertically,
                horizontalArrangement =
                    Arrangement.SpaceBetween
            ) {

                Text(
                    text = "Smart Messages PRO",
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    fontSize = (13f * scale).sp
                )

                Text(
                    text = if (fresh) {
                        "RECIENTE"
                    } else {
                        "SIN DATOS"
                    },
                    color = if (fresh) {
                        positive
                    } else {
                        secondary
                    },
                    fontSize = (9f * scale).sp,
                    fontWeight = FontWeight.Bold
                )
            }

            SmartChatStatusLine(
                "Etapa",
                stageText,
                secondary,
                foreground,
                scale
            )

            SmartChatStatusLine(
                "Chat",
                chatText,
                secondary,
                accent,
                scale
            )

            SmartChatStatusLine(
                "Identidad",
                identityText,
                secondary,
                identityColor,
                scale
            )

            SmartChatStatusLine(
                "Sesiones observadas",
                if (fresh) {
                    snapshot.activeSessions.toString()
                } else {
                    "--"
                },
                secondary,
                foreground,
                scale
            )

            if (fresh) {
                SmartChatStatusLine(
                    "Reglas",
                    "${snapshot.configuredStageCount}/7",
                    secondary, foreground, scale
                )
                SmartChatStatusLine(
                    "Candidato",
                    snapshot.candidateStage.ifBlank { "Ninguno" },
                    secondary, accent, scale
                )
                SmartChatStatusLine(
                    "Retraso",
                    "${snapshot.dispatchDelaySeconds} s",
                    secondary, foreground, scale
                )
                SmartChatStatusLine(
                    "Bloqueo",
                    snapshot.dispatchReason,
                    secondary, warning, scale
                )
            }

            if (fresh) {
                SmartChatStatusLine(
                    "Campo / Enviar",
                    "${snapshot.inputCount} / " +
                        snapshot.sendCount,
                    secondary,
                    foreground,
                    scale
                )
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = warning.copy(alpha = 0.12f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text =
                        "Envio real en revision. " +
                        "Textos rapidos disponibles.",
                    color = warning,
                    fontSize = (11f * scale).sp,
                    modifier = Modifier.padding(7.dp)
                )
            }
        }
    }
}

@Composable
private fun SmartChatStatusLine(
    label: String,
    value: String,
    labelColor: Color,
    valueColor: Color,
    scale: Float
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement =
            Arrangement.spacedBy(6.dp),
        verticalAlignment =
            Alignment.CenterVertically
    ) {

        Text(
            text = label,
            modifier = Modifier.weight(1f),
            color = labelColor,
            fontSize = (11f * scale).sp
        )

        Text(
            text = value,
            modifier = Modifier.weight(1.4f),
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = (11f * scale).sp,
            textAlign =
                androidx.compose.ui.text.style.TextAlign.End
        )
    }
}
