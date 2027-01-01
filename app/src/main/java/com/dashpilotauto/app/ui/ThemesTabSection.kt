package com.dashpilotauto.app.ui
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import com.dashpilotauto.app.theme.ThemePresetsPro
import com.dashpilotauto.app.theme.ProThemePreset

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleExpandEffect
import com.dashpilotauto.app.data.ThemeSource

@Composable
fun ThemesTabSection(theme: AppThemeStyle? = null, onOpenWallet: () -> Unit = {}) {
    val context = LocalContext.current
    val flowTheme by AppPrefs.themeStyleFlow.collectAsState()
    val activeTheme = rememberActiveTheme()
    val selectedTheme = theme ?: activeTheme
    val selectedEffect by AppPrefs.bubbleEffectFlow.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DesignStudio222Panel(theme = selectedTheme, onOpenWallet = onOpenWallet)
        Card(colors = CardDefaults.cardColors(containerColor = selectedTheme.cardSurface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.5.dp, selectedTheme.borderColor, RoundedCornerShape(18.dp))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, tint = selectedTheme.primaryAccent)
                        Text("Paletas de Diseño", color = selectedTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }
                    OutlinedButton(onClick = { AppPrefs.setThemeStyle(context, flowTheme); AppPrefs.setBubbleExpandEffect(context, selectedEffect) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp), shape = RoundedCornerShape(10.dp)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = selectedTheme.secondaryAccent); Spacer(Modifier.width(4.dp))
                        Text("Forzar", fontSize = 11.sp, color = selectedTheme.textPrimary)
                    }
                }
                AppThemeStyle.entries.filter { it.isBase }.forEach { style ->
                    val isSelected = selectedTheme == style
                    Card(colors = CardDefaults.cardColors(containerColor = style.elevatedSurface), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth().border(if (isSelected) 2.dp else 1.dp, if (isSelected) style.primaryAccent else style.borderColor.copy(alpha = 0.6f), RoundedCornerShape(14.dp)).clickable { AppPrefs.setThemeStyle(context, style) }) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(style.primaryAccent))
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(style.secondaryAccent))
                                    Text(style.title, color = style.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Text(style.subtitle, color = style.textSecondary, fontSize = 11.sp)
                            }
                            if (isSelected) Icon(Icons.Rounded.CheckCircle, contentDescription = "Aplicado", tint = style.secondaryAccent)
                            else Button(onClick = { AppPrefs.setThemeStyle(context, style) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = style.primaryAccent)) {
                                Text("Aplicar", fontSize = 11.sp, color = style.textPrimary)
                            }
                        }
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = selectedTheme.cardSurface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.5.dp, selectedTheme.borderColor, RoundedCornerShape(18.dp))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.ViewQuilt, contentDescription = null, tint = selectedTheme.secondaryAccent)
                    Text("Efecto de Desplegamiento de la Burbuja", color = selectedTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
                BubbleExpandEffect.entries.forEach { effect ->
                    val active = selectedEffect == effect
                    Card(colors = CardDefaults.cardColors(containerColor = selectedTheme.elevatedSurface), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().border(if (active) 2.dp else 1.dp, if (active) selectedTheme.primaryAccent else selectedTheme.borderColor.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).clickable { AppPrefs.setBubbleExpandEffect(context, effect) }) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(effect.title, color = selectedTheme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(effect.description, color = selectedTheme.textSecondary, fontSize = 11.sp)
                            }
                            RadioButton(selected = active, onClick = { AppPrefs.setBubbleExpandEffect(context, effect) }, colors = RadioButtonDefaults.colors(selectedColor = selectedTheme.primaryAccent))
                        }
                    }
                }
            }
        }
    
        // Fase 4: 4 Temas PRO (AMOLED, Carbon, Daylight, Glass)
        val themeSource by AppPrefs.themeSourceFlow.collectAsState()
        val selectedProPreset by AppPrefs.proThemePresetFlow.collectAsState()
        val microHudEnabled by AppPrefs.microHudEnabledFlow.collectAsState()
        Card(
            colors = CardDefaults.cardColors(containerColor = selectedTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, selectedTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Temas PRO (AMOLED / Carbon / Daylight / Glass)",
                    color = selectedTheme.textPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp
                )
                OutlinedButton(
                    onClick = { AppPrefs.setMicroHudEnabled(context, !microHudEnabled) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (microHudEnabled) "Micro-HUD Píldora: ACTIVO" else "Micro-HUD Píldora: APAGADO",
                        color = selectedTheme.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                ThemePresetsPro.allPalettes().forEach { palette ->
                    val active = themeSource == ThemeSource.PRO && selectedProPreset == palette.preset
                    Card(
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                if (active) 2.dp else 1.dp,
                                if (active) palette.accent else palette.cardBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable { AppPrefs.setProThemePreset(context, palette.preset) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(modifier = Modifier.size(16.dp).background(palette.accent, CircleShape))
                                Text(palette.preset.displayName, color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                            Text(
                                if (active) "ACTIVO" else "Usar",
                                color = palette.accent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

}
}
