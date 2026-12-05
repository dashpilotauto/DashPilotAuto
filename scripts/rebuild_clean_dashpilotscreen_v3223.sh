#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.22.3 (versionCode 32203)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32203", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.3{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Escribiendo DashPilotScreen.kt limpio y estable para v3.22.3..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt
package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.service.FloatingOfferBubbleService
import com.dashpilotauto.app.util.ApkReleaseInfo
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotVoiceCopilot

data class ScreenThemeSpec(
    val bg: Color,
    val card: Color,
    val elevated: Color,
    val border: Color,
    val primary: Color,
    val secondary: Color,
    val textPrimary: Color,
    val textSecondary: Color
)

private val DefaultDarkSpec = ScreenThemeSpec(
    bg = Color(0xFF06080D),
    card = Color(0xFF101624),
    elevated = Color(0xFF182236),
    border = Color(0xFF263552),
    primary = Color(0xFF2563EB),
    secondary = Color(0xFF38BDF8),
    textPrimary = Color(0xFFF8FAFC),
    textSecondary = Color(0xFF94A3B8)
)

private data class MenuBoxItem(
    val title: String,
    val icon: ImageVector,
    val badge: String = "",
    val onClick: () -> Unit
)

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit = {},
    onOpenOverlayPermission: () -> Unit = {}
) {
    val context = LocalContext.current
    val spec = DefaultDarkSpec

    var masterActive by remember { mutableStateOf(AppPrefs.isMasterAppActive(context)) }
    var currentPanel by remember { mutableStateOf("MENU") } // MENU, INICIO, FILTROS, MENSAJES, HISTORIAL, BURBUJA, AJUSTES, UPDATES
    var customTiles by remember {
        mutableStateOf(
            DashPilotAdvancedStore.getCustomGridTiles(context)
                .filter { it.id.startsWith("user_") }
                .map { Triple(it.label, it.iconKey, it.tabKey) }
        )
    }
    var showAddTileForm by remember { mutableStateOf(false) }
    var newTileName by remember { mutableStateOf("") }
    var newTileTarget by remember { mutableStateOf("UPDATES") }
    var statusNote by remember { mutableStateOf("") }

    fun resolveIcon(key: String): ImageVector = when (key.lowercase()) {
        "update" -> Icons.Rounded.SystemUpdate
        "bubble" -> Icons.Rounded.BubbleChart
        "msg" -> Icons.Rounded.Chat
        "history" -> Icons.Rounded.History
        "settings" -> Icons.Rounded.Settings
        "speed" -> Icons.Rounded.Bolt
        "pin" -> Icons.Rounded.Key
        "voice" -> Icons.Rounded.RecordVoiceOver
        "gas" -> Icons.Rounded.LocalGasStation
        else -> Icons.Rounded.Tune
    }

    val primaryBoxes = listOf(
        MenuBoxItem("Inicio", Icons.Rounded.Home) { currentPanel = "INICIO" },
        MenuBoxItem("Filtros", Icons.Rounded.Tune) { currentPanel = "FILTROS" },
        MenuBoxItem("Mensajes", Icons.Rounded.Chat) { currentPanel = "MENSAJES" },
        MenuBoxItem("Historial", Icons.Rounded.History) { currentPanel = "HISTORIAL" },
        MenuBoxItem("Usuarios", Icons.Rounded.Group) { currentPanel = "AJUSTES" },
        MenuBoxItem("Burbuja", Icons.Rounded.BubbleChart) { currentPanel = "BURBUJA" },
        MenuBoxItem("Paquetes", Icons.Rounded.Apps) { currentPanel = "FILTROS" },
        MenuBoxItem("Temas", Icons.Rounded.Palette) { currentPanel = "AJUSTES" },
        MenuBoxItem("Simulador", Icons.Rounded.Speed) {
            try {
                val launchSim = context.packageManager.getLaunchIntentForPackage("com.dashersim.pro")
                if (launchSim != null) {
                    launchSim.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchSim)
                } else {
                    statusNote = "Dasher Sim Pro no instalado en este dispositivo"
                }
            } catch (_: Exception) {
                statusNote = "No se pudo abrir Dasher Sim Pro"
            }
        }
    )

    val extraBoxes = mutableListOf(
        MenuBoxItem("Updates", Icons.Rounded.SystemUpdate, "APK") { currentPanel = "UPDATES" },
        MenuBoxItem("Sniper", Icons.Rounded.Bolt, if (DashPilotAdvancedStore.isFastSniperEnabled(context)) "ON" else "OFF") {
            val next = !DashPilotAdvancedStore.isFastSniperEnabled(context)
            DashPilotAdvancedStore.setFastSniperEnabled(context, next)
            statusNote = "Sniper Auto: ${if (next) "ACTIVADO" else "APAGADO"}"
        },
        MenuBoxItem("Voz TTS", Icons.Rounded.RecordVoiceOver, if (DashPilotAdvancedStore.isVoiceTtsEnabled(context)) "ES" else "OFF") {
            val next = !DashPilotAdvancedStore.isVoiceTtsEnabled(context)
            DashPilotAdvancedStore.setVoiceTtsEnabled(context, next)
            if (next) DashPilotVoiceCopilot.speak(context, "Copiloto por voz listo", force = true)
            statusNote = "Voz TTS: ${if (next) "ACTIVADA" else "APAGADA"}"
        },
        MenuBoxItem("PIN Portón", Icons.Rounded.Key, "COPIAR") {
            val pin = DashPilotAdvancedStore.getLastDetectedPin(context)
            if (pin.isNotBlank()) {
                try {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("PIN", pin))
                } catch (_: Exception) {}
                statusNote = "PIN copiado: $pin"
            } else {
                statusNote = "Aún no hay PIN guardado"
            }
        },
        MenuBoxItem("+$15 Gas", Icons.Rounded.LocalGasStation, "GASTO") {
            DashPilotAdvancedStore.addRouteExpense(context, "Gasolina", 15.0, "Acceso rápido")
            statusNote = "Gasto +$15.00 Gasolina registrado"
        },
        MenuBoxItem("Solo Rechazo", Icons.Rounded.Block, if (DashPilotAdvancedStore.isOnlyAutoRejectMode(context)) "ON" else "OFF") {
            val next = !DashPilotAdvancedStore.isOnlyAutoRejectMode(context)
            DashPilotAdvancedStore.setOnlyAutoRejectMode(context, next)
            statusNote = "Modo Solo Auto-Rechazo: ${if (next) "ON" else "OFF"}"
        }
    )

    customTiles.forEach { (title, iconKey, target) ->
        extraBoxes.add(
            MenuBoxItem(title, resolveIcon(iconKey), "EXTRA") {
                if (target == "UPDATES") currentPanel = "UPDATES"
                else if (target == "BURBUJA") currentPanel = "BURBUJA"
                else if (target == "FILTROS") currentPanel = "FILTROS"
                else if (target == "MENSAJES") currentPanel = "MENSAJES"
                else if (target == "HISTORIAL") currentPanel = "HISTORIAL"
                else currentPanel = "AJUSTES"
            }
        )
    }

    extraBoxes.add(
        MenuBoxItem("+ Nuevo Cuadro", Icons.Rounded.Add, "CREAR") {
            showAddTileForm = !showAddTileForm
        }
    )

    val allMenuBoxes = primaryBoxes + extraBoxes

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(spec.bg)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        // Cabecera superior con versión v3.22.3 y retorno rápido al menú
        Surface(
            color = spec.card,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, spec.border, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DashPilotAuto • v3.22.3",
                        color = spec.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (currentPanel == "MENU") "3 columnas deslizables • Desliza abajo para más cuadros" else "Sección: $currentPanel",
                        color = spec.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (currentPanel != "MENU") {
                        Surface(
                            color = spec.elevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.clickable { currentPanel = "MENU" }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.ArrowBack, contentDescription = null, tint = spec.secondary, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Menú", color = spec.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Surface(
                        color = if (masterActive) Color(0xFF16A34A) else spec.elevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.clickable {
                            masterActive = !masterActive
                            AppPrefs.setMasterAppActive(context, masterActive)
                        }
                    ) {
                        Text(
                            text = if (masterActive) "ACTIVO" else "OFF",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (statusNote.isNotBlank()) {
            Surface(
                color = spec.elevated,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clickable { statusNote = "" }
            ) {
                Text(
                    text = statusNote,
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        if (showAddTileForm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = spec.card),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .border(1.dp, spec.border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Crear Nuevo Cuadro", color = spec.secondary, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    OutlinedTextField(
                        value = newTileName,
                        onValueChange = { newTileName = it },
                        label = { Text("Título del cuadro", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("UPDATES" to "Updates", "BURBUJA" to "Burbuja", "FILTROS" to "Filtros", "HISTORIAL" to "Caja").forEach { (k, lbl) ->
                            Button(
                                onClick = { newTileTarget = k },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (newTileTarget == k) spec.primary else spec.elevated
                                )
                            ) {
                                Text(lbl, fontSize = 10.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Button(
                        onClick = {
                            val title = newTileName.trim().ifBlank { "Updates" }
                            val updated = customTiles + Triple(title, "update", newTileTarget)
                            customTiles = updated
                            DashPilotAdvancedStore.saveCustomGridTiles(
                                context,
                                updated.mapIndexed { idx, item ->
                                    DashPilotAdvancedStore.CustomGridTile("user_$idx", item.first, item.third, item.second)
                                }
                            )
                            newTileName = ""
                            showAddTileForm = false
                            statusNote = "Cuadro '$title' agregado al final (desliza abajo)"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Guardar Cuadro", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        when (currentPanel) {
            "MENU" -> {
                // Cuadrícula abierta de 3 columnas: muestra 3 filas en pantalla y permite deslizar hacia abajo sin límite
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    items(allMenuBoxes) { box ->
                        Surface(
                            color = spec.card,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .border(1.dp, spec.border, RoundedCornerShape(20.dp))
                                .clickable { box.onClick() }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    color = spec.elevated,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(
                                        imageVector = box.icon,
                                        contentDescription = box.title,
                                        tint = spec.secondary,
                                        modifier = Modifier
                                            .padding(10.dp)
                                            .size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = box.title,
                                    color = spec.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (box.badge.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = box.badge,
                                        color = Color(0xFF4ADE80),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }
                }
            }

            "BURBUJA" -> {
                BubbleControlsTabPanel(
                    spec = spec,
                    onOpenOverlayPermission = onOpenOverlayPermission,
                    onStatus = { statusNote = it }
                )
            }

            "FILTROS" -> {
                FiltersProTabPanel(spec = spec, onStatus = { statusNote = it })
            }

            "UPDATES" -> {
                UpdatesApkTabPanel(spec = spec)
            }

            "HISTORIAL" -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HistoryTabSection(theme = CurrentAppTheme)
                }
            }

            else -> {
                GeneralCopilotTabPanel(
                    spec = spec,
                    panelTitle = currentPanel,
                    onOpenAccessibility = onOpenAccessibilitySettings,
                    onOpenOverlay = onOpenOverlayPermission,
                    onStatus = { statusNote = it }
                )
            }
        }
    }
}

@Composable
private fun SwitchRowItem(
    spec: ScreenThemeSpec,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = spec.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun BubbleControlsTabPanel(
    spec: ScreenThemeSpec,
    onOpenOverlayPermission: () -> Unit,
    onStatus: (String) -> Unit
) {
    val context = LocalContext.current
    var showPinBtn by remember { mutableStateOf(DashPilotAdvancedStore.isBubblePinButtonEnabled(context)) }
    var showSnoozeBtn by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSnoozeButtonEnabled(context)) }
    var showExpenseBtn by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleExpenseButtonEnabled(context)) }
    var swipeGestures by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSwipeGesturesEnabled(context)) }
    var autoDock by remember { mutableStateOf(DashPilotAdvancedStore.isAutoDockBubbleEnabled(context)) }
    var nightGlare by remember { mutableStateOf(DashPilotAdvancedStore.isNightGlareGuardEnabled(context)) }
    var stageLeds by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleStageLedsEnabled(context)) }
    var payoutTint by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSmartPayoutTintEnabled(context)) }
    var edgeSnap by remember { mutableStateOf(DashPilotAdvancedStore.isEdgeSnapSafeZoneEnabled(context)) }
    var inlineCfg by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleInlineSettingsEnabled(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = spec.card),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, spec.border, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Control de Burbuja Flotante", color = spec.secondary, fontSize = 15.sp, fontWeight = FontWeight.Black)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            try {
                                if (Settings.canDrawOverlays(context)) {
                                    context.startService(Intent(context, FloatingOfferBubbleService::class.java))
                                    onStatus("Burbuja activada")
                                } else {
                                    onOpenOverlayPermission()
                                }
                            } catch (_: Exception) {
                                onOpenOverlayPermission()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) { Text("Mostrar Burbuja", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                    OutlinedButton(
                        onClick = {
                            try {
                                context.stopService(Intent(context, FloatingOfferBubbleService::class.java))
                                onStatus("Burbuja ocultada")
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Ocultar", color = spec.textSecondary, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                }

                SwitchRowItem(spec, "Botón Copiar PIN de portón en burbuja", showPinBtn) {
                    showPinBtn = it; DashPilotAdvancedStore.setBubblePinButtonEnabled(context, it)
                }
                SwitchRowItem(spec, "Botón Pausa rápida 5 minutos en burbuja", showSnoozeBtn) {
                    showSnoozeBtn = it; DashPilotAdvancedStore.setBubbleSnoozeButtonEnabled(context, it)
                }
                SwitchRowItem(spec, "Botón Gasto rápido (+$15 Gas) en burbuja", showExpenseBtn) {
                    showExpenseBtn = it; DashPilotAdvancedStore.setBubbleExpenseButtonEnabled(context, it)
                }
                SwitchRowItem(spec, "Panel Ajuste interno dentro de la burbuja", inlineCfg) {
                    inlineCfg = it; DashPilotAdvancedStore.setBubbleInlineSettingsEnabled(context, it)
                }
                SwitchRowItem(spec, "Gestos direccionales en píldora (subir/bajar/doble toque)", swipeGestures) {
                    swipeGestures = it; DashPilotAdvancedStore.setBubbleSwipeGesturesEnabled(context, it)
                }
                SwitchRowItem(spec, "Auto-Colapso inteligente al borde tras 4s", autoDock) {
                    autoDock = it; DashPilotAdvancedStore.setAutoDockBubbleEnabled(context, it)
                }
                SwitchRowItem(spec, "Silencio nocturno y brillo atenuado (8 PM - 6 AM)", nightGlare) {
                    nightGlare = it; DashPilotAdvancedStore.setNightGlareGuardEnabled(context, it)
                }
                SwitchRowItem(spec, "Mini-semáforo LED de etapas de mensaje", stageLeds) {
                    stageLeds = it; DashPilotAdvancedStore.setBubbleStageLedsEnabled(context, it)
                }
                SwitchRowItem(spec, "Color dinámico de rentabilidad en monto", payoutTint) {
                    payoutTint = it; DashPilotAdvancedStore.setBubbleSmartPayoutTintEnabled(context, it)
                }
                SwitchRowItem(spec, "Snap magnético evitando botones inferiores", edgeSnap) {
                    edgeSnap = it; DashPilotAdvancedStore.setEdgeSnapSafeZoneEnabled(context, it)
                }
            }
        }
    }
}

@Composable
private fun FiltersProTabPanel(
    spec: ScreenThemeSpec,
    onStatus: (String) -> Unit
) {
    val context = LocalContext.current
    var autoDir by remember { mutableStateOf(DashPilotAdvancedStore.isAutoDirectionsEnabled(context)) }
    var antiFalse by remember { mutableStateOf(DashPilotAdvancedStore.isAntiFalseTouchEnabled(context)) }
    var sniperOn by remember { mutableStateOf(DashPilotAdvancedStore.isFastSniperEnabled(context)) }
    var sniperPay by remember { mutableStateOf("%.2f".format(DashPilotAdvancedStore.getFastSniperMinPayout(context))) }
    var doubleCheckOn by remember { mutableStateOf(DashPilotAdvancedStore.isDoubleCheckDelayEnabled(context)) }
    var doubleCheckSec by remember { mutableStateOf("%.1f".format(DashPilotAdvancedStore.getDoubleCheckDelaySec(context))) }
    var autoDeclineReason by remember { mutableStateOf(DashPilotAdvancedStore.isAutoDeclineReasonEnabled(context)) }
    var onlyRejectMode by remember { mutableStateOf(DashPilotAdvancedStore.isOnlyAutoRejectMode(context)) }
    var dynamicArOn by remember { mutableStateOf(DashPilotAdvancedStore.isDynamicArFloorEnabled(context)) }
    var addOnOn by remember { mutableStateOf(DashPilotAdvancedStore.isMidRouteAddOnEnabled(context)) }
    var humanJitter by remember { mutableStateOf(DashPilotAdvancedStore.isHumanJitterEnabled(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = spec.card),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, spec.border, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Autoclick Pro y Navegación", color = Color(0xFF4ADE80), fontSize = 15.sp, fontWeight = FontWeight.Black)
                SwitchRowItem(spec, "Auto-click en botón Indicaciones al aceptar", autoDir) {
                    autoDir = it; DashPilotAdvancedStore.setAutoDirectionsEnabled(context, it)
                }
                SwitchRowItem(spec, "Protección anti-toques en falso y espera de carga", antiFalse) {
                    antiFalse = it; DashPilotAdvancedStore.setAntiFalseTouchEnabled(context, it)
                }
                SwitchRowItem(spec, "Modo Solo Auto-Rechazo (Semi-Automático)", onlyRejectMode) {
                    onlyRejectMode = it; DashPilotAdvancedStore.setOnlyAutoRejectMode(context, it)
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sniperPay,
                        onValueChange = {
                            sniperPay = it
                            it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setFastSniperMinPayout(context, v) }
                        },
                        label = { Text("Sniper pago mín ($)", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = sniperOn, onCheckedChange = { sniperOn = it; DashPilotAdvancedStore.setFastSniperEnabled(context, it) })
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = doubleCheckSec,
                        onValueChange = {
                            doubleCheckSec = it
                            it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setDoubleCheckDelaySec(context, v) }
                        },
                        label = { Text("Segundo vistazo (seg)", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = doubleCheckOn, onCheckedChange = { doubleCheckOn = it; DashPilotAdvancedStore.setDoubleCheckDelayEnabled(context, it) })
                }

                SwitchRowItem(spec, "Confirmación automática de motivo de rechazo", autoDeclineReason) {
                    autoDeclineReason = it; DashPilotAdvancedStore.setAutoDeclineReasonEnabled(context, it)
                }
                SwitchRowItem(spec, "Escudo dinámico de Tasa de Aceptación (AR)", dynamicArOn) {
                    dynamicArOn = it; DashPilotAdvancedStore.setDynamicArFloorEnabled(context, it)
                }
                SwitchRowItem(spec, "Evaluador inteligente de Add-On en ruta", addOnOn) {
                    addOnOn = it; DashPilotAdvancedStore.setMidRouteAddOnEnabled(context, it)
                }
                SwitchRowItem(spec, "Retardo humanizado + anti-bucle de 8s", humanJitter) {
                    humanJitter = it; DashPilotAdvancedStore.setHumanJitterEnabled(context, it)
                }
            }
        }
    }
}

@Composable
private fun UpdatesApkTabPanel(spec: ScreenThemeSpec) {
    val context = LocalContext.current
    var manifestUrl by remember { mutableStateOf(DashPilotAdvancedStore.getSavedUpdateManifestUrl(context)) }
    var statusText by remember { mutableStateOf("Versión instalada: v3.22.3 (32203)") }
    var checking by remember { mutableStateOf(false) }
    var releaseInfo by remember { mutableStateOf<ApkReleaseInfo?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = spec.card),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, spec.border, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Updates APK (Actualizar / Omitir)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 16.sp)
                Text(statusText, color = spec.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = manifestUrl,
                    onValueChange = { manifestUrl = it; DashPilotAdvancedStore.setSavedUpdateManifestUrl(context, it) },
                    label = { Text("URL de manifiesto version.json", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        checking = true
                        statusText = "Consultando nueva release..."
                        Thread {
                            val res = DashPilotAdvancedStore.fetchLatestReleaseSync(manifestUrl)
                            Handler(Looper.getMainLooper()).post {
                                checking = false
                                res.onSuccess { info ->
                                    releaseInfo = info
                                    statusText = if (info.latestVersionCode > 32203) {
                                        "Nueva versión disponible: v${info.latestVersionName}"
                                    } else {
                                        "Versión al día: v${info.latestVersionName}"
                                    }
                                }.onFailure { err ->
                                    statusText = "Error: ${err.message ?: "Verifica conexión"}"
                                }
                            }
                        }.start()
                    },
                    enabled = !checking,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = spec.primary)
                ) {
                    Text(if (checking) "Comprobando..." else "Buscar Actualización", color = Color.White, fontWeight = FontWeight.Bold)
                }

                val rel = releaseInfo
                if (rel != null) {
                    Text(rel.changelog, color = spec.textSecondary, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                if (rel.apkUrl.isNotBlank()) {
                                    DashPilotAdvancedStore.enqueueApkDownload(context, rel.apkUrl, rel.latestVersionName)
                                    statusText = "Descargando APK... Ábrelo desde notificaciones para instalar."
                                } else {
                                    statusText = "El manifiesto no indica apkUrl."
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                        ) { Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold) }

                        OutlinedButton(onClick = { releaseInfo = null }, modifier = Modifier.weight(1f)) {
                            Text("Omitir", color = spec.textSecondary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneralCopilotTabPanel(
    spec: ScreenThemeSpec,
    panelTitle: String,
    onOpenAccessibility: () -> Unit,
    onOpenOverlay: () -> Unit,
    onStatus: (String) -> Unit
) {
    val context = LocalContext.current
    var ttsOn by remember { mutableStateOf(DashPilotAdvancedStore.isVoiceTtsEnabled(context)) }
    var waitTimerOn by remember { mutableStateOf(DashPilotAdvancedStore.isStoreWaitTimerEnabled(context)) }
    var waitMins by remember { mutableStateOf(DashPilotAdvancedStore.getStoreWaitMinutes(context).toString()) }
    var appCooldown by remember { mutableStateOf(DashPilotAdvancedStore.isAppSwitchCooldownEnabled(context)) }
    var autoStopGoal by remember { mutableStateOf(DashPilotAdvancedStore.isAutoStopOnGoalEnabled(context)) }
    var thermalGuard by remember { mutableStateOf(DashPilotAdvancedStore.isThermalBatteryGuardEnabled(context)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = spec.card),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, spec.border, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Copiloto y Permisos • $panelTitle", color = spec.secondary, fontSize = 15.sp, fontWeight = FontWeight.Black)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onOpenAccessibility,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = spec.primary)
                    ) { Text("Accesibilidad", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    Button(
                        onClick = onOpenOverlay,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                    ) { Text("Superposición", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }

                SwitchRowItem(spec, "Lectura por voz en español (TTS ofertas y alertas ID/PIN)", ttsOn) {
                    ttsOn = it; DashPilotAdvancedStore.setVoiceTtsEnabled(context, it)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waitMins,
                        onValueChange = {
                            waitMins = it
                            it.trim().toIntOrNull()?.let { v -> DashPilotAdvancedStore.setStoreWaitMinutes(context, v) }
                        },
                        label = { Text("Espera en tienda (min)", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = waitTimerOn, onCheckedChange = { waitTimerOn = it; DashPilotAdvancedStore.setStoreWaitTimerEnabled(context, it) })
                }
                SwitchRowItem(spec, "Pausa automática al cambiar de app (Cooldown)", appCooldown) {
                    appCooldown = it; DashPilotAdvancedStore.setAppSwitchCooldownEnabled(context, it)
                }
                SwitchRowItem(spec, "Apagar sistema automáticamente al cumplir Meta Hoy", autoStopGoal) {
                    autoStopGoal = it; DashPilotAdvancedStore.setAutoStopOnGoalEnabled(context, it)
                }
                SwitchRowItem(spec, "Protección inteligente de batería y temperatura", thermalGuard) {
                    thermalGuard = it; DashPilotAdvancedStore.setThermalBatteryGuardEnabled(context, it)
                }
            }
        }
    }
}
KTEOF

log_green "[3/3] Compilando APK v3.22.3 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FIX v3.22.3: Clean crash-free DashPilotScreen with 3-column scrollable launcher grid, Updates tab, bubble switches, and Pro filters" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.3 COMPILADO"
log_green "=========================================================="
