package com.dashpilotauto.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.bloque1.AdaptiveVisualEnginePro
import com.dashpilotauto.app.bloque1.AudioDuckingController
import com.dashpilotauto.app.bloque1.Bloque1ProHubCard
import com.dashpilotauto.app.bloque1.BubbleStructurePro
import com.dashpilotauto.app.bloque1.SecurityAndMultiAppProEngine
import com.dashpilotauto.app.bloque2.Bloque2ProHubCard
import com.dashpilotauto.app.bloque2.CommunitySocialProEngine
import com.dashpilotauto.app.bloque2.RewardsPerformanceEngine
import com.dashpilotauto.app.data.AppThemeStyle

/**
 * Panel Operativo PRO integrado directamente en la Pantalla de Inicio.
 * Expone en 1 toque las funciones reales de los Bloques 1 y 2 sin ocultarlas en Diagnóstico.
 */
@Composable
fun HomeProSuiteLauncherCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    LaunchedEffect(context) { AdaptiveVisualEnginePro.init(context) }
    val hud by AdaptiveVisualEnginePro.state.collectAsState()
    val rw by RewardsPerformanceEngine.state.collectAsState()
    var expandedPanel by remember { mutableStateOf(0) } // 0 = compacto, 1 = Bloque 1, 2 = Bloque 2

    Surface(
        color = theme.cardSurface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, theme.primaryAccent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            theme.primaryAccent.copy(alpha = 0.14f),
                            theme.cardSurface
                        )
                    )
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "⚡ Centro Operativo PRO",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        "HUD: ${hud.structure.title}",
                        color = theme.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(theme.secondaryAccent.copy(alpha = 0.18f))
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        "${rw.totalXp} XP · 💎 ${rw.totalDiamonds}",
                        color = theme.secondaryAccent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp
                    )
                }
            }

            // Controles rápidos en vivo (1 toque)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionChip(
                    label = if (hud.positionLocked) "🔒 Burbuja Fija" else "🔓 Burbuja Libre",
                    active = hud.positionLocked,
                    theme = theme
                ) {
                    AdaptiveVisualEnginePro.update(context) { it.copy(positionLocked = !it.positionLocked) }
                }
                QuickActionChip(
                    label = if (hud.autoNightModeEnabled) "🌙 Nocturno ON" else "☀️ Nocturno OFF",
                    active = hud.autoNightModeEnabled,
                    theme = theme
                ) {
                    AdaptiveVisualEnginePro.update(context) { it.copy(autoNightModeEnabled = !it.autoNightModeEnabled) }
                }
                QuickActionChip(
                    label = "🔊 Probar Ducking",
                    active = false,
                    theme = theme
                ) {
                    val d = AudioDuckingController(context)
                    val ok = d.requestDucking()
                    d.releaseDucking()
                    Toast.makeText(context, if (ok) "Audio Ducking activo ✓" else "Audio Focus ocupado", Toast.LENGTH_SHORT).show()
                }
                QuickActionChip(
                    label = "🆘 SOS 911",
                    active = false,
                    theme = theme
                ) {
                    SecurityAndMultiAppProEngine.openEmergencyDialer(context)
                }
                QuickActionChip(
                    label = "🏁 Compartir Turno",
                    active = false,
                    theme = theme
                ) {
                    val txt = CommunitySocialProEngine.buildShareableShiftSummaryText(142.50, 24.00, 11, "Oro")
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, txt), "Compartir turno"))
                }
            }

            // Selector rápido de estructura de burbuja + paneles completos Bloque 1 y Bloque 2
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionChip(
                    label = if (expandedPanel == 1) "▲ Ocultar Inteligencia PRO" else "🧭 Inteligencia & HUD PRO",
                    active = expandedPanel == 1,
                    theme = theme
                ) { expandedPanel = if (expandedPanel == 1) 0 else 1 }

                QuickActionChip(
                    label = if (expandedPanel == 2) "▲ Ocultar XP & Misiones" else "🏆 XP, Misiones & Social",
                    active = expandedPanel == 2,
                    theme = theme
                ) { expandedPanel = if (expandedPanel == 2) 0 else 2 }
            }

            if (expandedPanel == 1) {
                Bloque1ProHubCard(theme)
            } else if (expandedPanel == 2) {
                Bloque2ProHubCard(theme)
            }
        }
    }
}

@Composable
private fun QuickActionChip(
    label: String,
    active: Boolean,
    theme: AppThemeStyle,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (active) theme.primaryAccent else theme.elevatedSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = if (active) Color.White else theme.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun ProScreenTopBanner(
    badge: String,
    title: String,
    subtitle: String,
    accent: Color = Color(0xFF38BDF8)
) {
    Surface(
        color = Color(0xFF0F172A),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.16f), Color(0xFF0F172A))))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = badge.uppercase(),
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Text(
                text = title,
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = subtitle,
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
        }
    }
}
