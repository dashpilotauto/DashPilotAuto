package com.dashpilotauto.app.ui

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.RouteTelemetryProRuntime
import com.dashpilotauto.app.engine.RouteEconomicsProCalculator
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun RouteIntelligenceHudCard(
    isLightSurface: Boolean,
    accentColor: Color,
    payout: Double,
    miles: Double,
    minutes: Int,
    hasOffer: Boolean,
    capturedAtMs: Long,
    fontScale: Float = 1f
) {

    val state by
        RouteTelemetryProRuntime.state.collectAsState()

    val t = state.telemetry
    var clock by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    var wallClock by remember { mutableStateOf(System.currentTimeMillis()) }

    LaunchedEffect(t.observedAtMs, state.lastRequestAtMs, capturedAtMs, hasOffer) {
        while (true) {
            clock = SystemClock.elapsedRealtime()
            wallClock = System.currentTimeMillis()
            val policy = com.dashpilotauto.app.engine.VisualRefreshPolicy
            val next = listOfNotNull(
                policy.remainingUntilExpiry(clock, t.observedAtMs, 12001L),
                policy.remainingUntilExpiry(clock, state.lastRequestAtMs, 60001L),
                if (hasOffer) policy.remainingUntilExpiry(wallClock, capturedAtMs, 45001L) else null
            ).minOrNull() ?: break
            delay(next)
        }
    }
    val sampleAge = maxOf(clock, t.observedAtMs) - t.observedAtMs
    val fresh = t.observedAtMs > 0L && sampleAge <= 12000L
    val offerAge = wallClock - capturedAtMs
    val freshOffer = hasOffer && capturedAtMs > 0L && offerAge in 0L..45000L

    val direct = remember(freshOffer, payout, miles, minutes) { if (freshOffer) {
        RouteEconomicsProCalculator.calculate(
            payout,
            miles,
            minutes.toDouble()
        )
    } else null }

    val returnScenario = remember(freshOffer, payout, miles, minutes) { if (freshOffer) {
        RouteEconomicsProCalculator.calculate(
            payout = payout,
            miles = miles,
            minutes = minutes.toDouble(),
            additionalMiles = miles,
            additionalMinutes = minutes.toDouble()
        )
    } else null }

    val text = if (isLightSurface) {
        Color(0xFF0F172A)
    } else {
        Color(0xFFE2E8F0)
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

    val scale =
        fontScale.coerceIn(0.85f, 1.4f)

    fun duration(ms: Long): String {

        val seconds = ms.coerceAtLeast(0L) / 1000L

        return String.format(
            Locale.US,
            "%02d:%02d",
            seconds / 60L,
            seconds % 60L
        )
    }

    fun money(value: Double): String {
        return "$" + String.format(
            Locale.US,
            "%.2f",
            value
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = background,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            1.dp,
            accent.copy(alpha = 0.45f)
        )
    ) {

        Column(
            modifier = Modifier.padding(9.dp),
            verticalArrangement =
                Arrangement.spacedBy(5.dp)
        ) {

            Text(
                text = "Route Intelligence PRO",
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = (13f * scale).sp
            )

            Text(
                text = if (fresh) {
                    t.phase.label +
                        " | " +
                        duration(t.currentPhaseMs)
                } else {
                    "Sin lectura reciente"
                },
                color = text,
                fontSize = (12f * scale).sp
            )

            Text(
                text =
                    "Tienda: ${duration(t.storeWaitMs)}" +
                    " | Navegacion: " +
                    duration(t.navigationMs),
                color = secondary,
                fontSize = (11f * scale).sp
            )

            if (direct != null) {

                Text(
                    text =
                        "Oferta: " +
                            money(direct.grossPerMile) +
                            "/mi | " +
                            money(direct.grossPerHour) +
                            "/h",
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (11f * scale).sp
                )
            }

            if (returnScenario != null) {

                Text(
                    text =
                        "Regreso igual: " +
                            money(
                                returnScenario.grossPerMile
                            ) +
                            "/mi | " +
                            money(
                                returnScenario.grossPerHour
                            ) +
                            "/h",
                    color = text,
                    fontSize = (11f * scale).sp
                )
            }

            val requestAge =
                maxOf(clock, state.lastRequestAtMs) - state.lastRequestAtMs

            if (
                state.lastRequestAtMs > 0L &&
                requestAge in 0L..60000L
            ) {

                Text(
                    text = if (
                        state.lastRequestAccepted == true
                    ) {
                        "Indicaciones solicitadas"
                    } else {
                        "Solicitud no aceptada"
                    },
                    color = secondary,
                    fontSize = (10f * scale).sp
                )
            }

            Text(
                text =
                    "Tiempos observados en pantalla.",
                color = secondary,
                fontSize = (9f * scale).sp
            )
        }
    }
}
