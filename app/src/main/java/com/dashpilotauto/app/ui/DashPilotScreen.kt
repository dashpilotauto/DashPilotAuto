package com.dashpilotauto.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.R
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.SimulationStage

@Composable
fun DashPilotBrandHeader(versionLabel: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFFD91B24))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_dashpilot_logo),
            contentDescription = "Logo DashPilot",
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "DashPilot",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Auto-Piloto DoorDash • $versionLabel",
                color = Color(0xFFFFE4E6),
                fontSize = 12.sp
            )
        }
    }
}

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onRequestOverlayAndStartBubble: () -> Unit
) {
    val context = LocalContext.current
    val uiState by DashPilotStateHolder.state.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Inicio", "Simulador DD", "Filtros y AR", "Acciones y Toggles", "Portones", "Historial")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0F172A))
            .padding(14.dp)
    ) {
        DashPilotBrandHeader(versionLabel = "${uiState.versionName} (Build ${uiState.versionCode})")

        Spacer(modifier = Modifier.height(10.dp))

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = Color(0xFF1E293B),
            contentColor = Color.White
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, fontSize = 12.sp) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (selectedTab) {
            0 -> InicioTab(
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onRequestOverlayAndStartBubble = onRequestOverlayAndStartBubble
            )

            1 -> SimuladorDoorDashTab()
            2 -> FiltrosYArTab()
            3 -> AccionesYTogglesTab()
            4 -> PortonesTab(onCopyCode = { code ->
                DashPilotStateHolder.copyGateCodeToClipboard(context, code)
            })

            5 -> HistorialTab()
        }
    }
}

@Composable
private fun InicioTab(
    onOpenAccessibilitySettings: () -> Unit,
    onRequestOverlayAndStartBubble: () -> Unit
) {
    val uiState by DashPilotStateHolder.state.collectAsState()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Piloto Automático",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Switch(
                            checked = uiState.autoPilotEnabled,
                            onCheckedChange = { DashPilotStateHolder.setAutoPilotEnabled(it) }
                        )
                    }
                    Text(
                        text = "Estado: ${uiState.lastStatusText}",
                        color = Color(0xFF38BDF8),
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Detalle: ${uiState.lastDecisionReason}",
                        color = Color(0xFFCBD5E1),
                        fontSize = 12.sp
                    )
                    if (uiState.toggles.lastOfferSummaryEnabled) {
                        Text(
                            text = "Última oferta: ${uiState.lastOfferSummaryText}",
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Aceptadas: ${uiState.acceptedCount}  |  Rechazadas: ${uiState.declinedCount}",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Último AR DoorDash: Actual ${uiState.lastArCurrentPercent?.let { "$it%" } ?: "--"}  |  Al rechazar ${uiState.lastArProjectedPercent?.let { "$it%" } ?: "--"}",
                        color = Color(0xFFFACC15),
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenAccessibilitySettings,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD91B24)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Accesibilidad", color = Color.White, fontSize = 12.sp)
                }
                Button(
                    onClick = onRequestOverlayAndStartBubble,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Iniciar Burbuja", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { DashPilotStateHolder.toggleKillSwitchPause() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (uiState.isPausedByKillSwitch) "Reanudar" else "Pausar (Kill-Switch)",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(
                    onClick = { DashPilotStateHolder.toggleBubbleExpanded() },
                    enabled = uiState.toggles.bubbleExpansionEnabled,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (uiState.bubbleExpanded) "Contraer Burbuja" else "Expandir Burbuja",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SimuladorDoorDashTab() {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val sim = uiState.simulation
    val offer = sim.currentOffer

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        if (sim.isRunningLoop) {
                            DashPilotStateHolder.stopSimulationLoop()
                        } else {
                            DashPilotStateHolder.startSimulationLoop()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (sim.isRunningLoop) Color(0xFFDC2626) else Color(0xFF16A34A)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (sim.isRunningLoop) "Detener Bucle (10s)" else "Iniciar Bucle (10s)",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(
                    onClick = { DashPilotStateHolder.triggerNextSimulatedOffer() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simular 1 Orden", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        item {
            Text(
                text = "Órdenes simuladas: ${sim.simulatedOrdersCount}" +
                    if (sim.stage == SimulationStage.WAITING_NEXT_10S) " • Próxima en ${sim.countdownSeconds}s" else "",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
        }

        if (offer != null && (sim.stage == SimulationStage.OFFER_RINGING || sim.stage == SimulationStage.DECLINE_CONFIRM_MODAL)) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!offer.badgeLabel.isNullOrBlank()) {
                            Text(
                                text = "★ ${offer.badgeLabel}",
                                color = Color(0xFF1D4ED8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                        Text(
                            text = "$${"%.2f".format(offer.totalPayout ?: 0.0)} incl. propinas",
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 24.sp
                        )
                        Text(
                            text = "${offer.stopsCount} paradas (${"%.1f".format(offer.totalMiles ?: 0.0)} mi) • ${offer.estimatedMinutes ?: 0} min",
                            color = Color(0xFF334155),
                            fontWeight = FontWeight.Medium,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "${offer.merchantName} — ${offer.addressLine}",
                            color = Color(0xFF475569),
                            fontSize = 13.sp
                        )

                        if (sim.stage == SimulationStage.DECLINE_CONFIRM_MODAL) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2))) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "¿Confirmas que quieres rechazar esta oferta?",
                                        color = Color(0xFF111827),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = sim.declineProjectionText,
                                        color = Color(0xFFB91C1C),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Button(
                                        onClick = { DashPilotStateHolder.confirmSimulatedDecline() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Rechazar oferta (2do toque)", color = Color.White)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { DashPilotStateHolder.confirmSimulatedDecline() },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Rechazar", color = Color(0xFFDC2626))
                                }
                                Button(
                                    onClick = { DashPilotStateHolder.triggerNextSimulatedOffer() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Aceptar", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (sim.stage == SimulationStage.RESULT_BANNER || sim.stage == SimulationStage.WAITING_NEXT_10S) {
            item {
                val containerBg = if (sim.resultIsAccepted) Color(0xFF052E16) else Color(0xFF1E293B)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = containerBg)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (sim.resultIsAccepted) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                            contentDescription = null,
                            tint = if (sim.resultIsAccepted) Color(0xFF22C55E) else Color(0xFFEF4444),
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = sim.resultTitle,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = sim.resultDetail,
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp
                            )
                            if (sim.stage == SimulationStage.WAITING_NEXT_10S) {
                                Text(
                                    text = "Esperando 10s para siguiente orden... (${sim.countdownSeconds}s)",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FiltrosYArTab() {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val profile = uiState.activeProfile

    var minPayText by remember(profile.id) { mutableStateOf(profile.minPayoutDollars.toString()) }
    var minRatioText by remember(profile.id) { mutableStateOf(profile.minDollarsPerMile.toString()) }
    var minHourlyText by remember(profile.id) { mutableStateOf(profile.minDollarsPerHour.toString()) }
    var minMilesText by remember(profile.id) { mutableStateOf(profile.minMiles.toString()) }
    var maxMilesText by remember(profile.id) { mutableStateOf(profile.maxMiles.toString()) }
    var maxMinsText by remember(profile.id) { mutableStateOf(profile.maxMinutes.toString()) }
    var maxStopsText by remember(profile.id) { mutableStateOf(profile.maxStops.toString()) }
    var aptExtraText by remember(profile.id) { mutableStateOf(profile.apartmentExtraDollars.toString()) }
    var arFloorText by remember(profile.id) { mutableStateOf(profile.arFloorPercent.toString()) }
    var badgeDurationText by remember(profile.id) { mutableStateOf(profile.bubbleBadgeDurationSeconds.toString()) }
    var safeZoneText by remember(profile.id) { mutableStateOf(profile.safeHomeZoneKeyword) }
    var startHourText by remember(profile.id) { mutableStateOf(profile.scheduleStartHour.toString()) }
    var endHourText by remember(profile.id) { mutableStateOf(profile.scheduleEndHour.toString()) }
    var blockedZonesText by remember(profile.id) { mutableStateOf(profile.blockedMerchantsOrZones) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                uiState.profiles.forEachIndexed { idx, p ->
                    Button(
                        onClick = { DashPilotStateHolder.selectProfile(idx) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (idx == uiState.activeProfileIndex) Color(0xFFD91B24) else Color(0xFF334155)
                        )
                    ) {
                        Text(p.name, fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        }

        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Parámetros Libres (1–500+ o número libre)",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    OutlinedTextField(
                        value = minPayText,
                        onValueChange = { minPayText = it },
                        label = { Text("Pago mínimo ($)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minRatioText,
                            onValueChange = { minRatioText = it },
                            label = { Text("Mín $/milla", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minHourlyText,
                            onValueChange = { minHourlyText = it },
                            label = { Text("Mín $/hora (1–500+)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minMilesText,
                            onValueChange = { minMilesText = it },
                            label = { Text("Millas mín (1–500+)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMilesText,
                            onValueChange = { maxMilesText = it },
                            label = { Text("Millas máx (1–500+)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxMinsText,
                            onValueChange = { maxMinsText = it },
                            label = { Text("Minutos máx (1–500+)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxStopsText,
                            onValueChange = { maxStopsText = it },
                            label = { Text("Paradas máx (1–500+)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = aptExtraText,
                            onValueChange = { aptExtraText = it },
                            label = { Text("Extra Apt ($)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = arFloorText,
                            onValueChange = { arFloorText = it },
                            label = { Text("Piso AR (%)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = badgeDurationText,
                        onValueChange = { badgeDurationText = it },
                        label = { Text("Duración pestaña derecha en burbuja (seg, 1–500+)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = safeZoneText,
                        onValueChange = { safeZoneText = it },
                        label = { Text("Regreso a casa / Zona segura (ej. Plano)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startHourText,
                            onValueChange = { startHourText = it },
                            label = { Text("Hora inicio (0–23)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endHourText,
                            onValueChange = { endHourText = it },
                            label = { Text("Hora fin (0–23)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = blockedZonesText,
                        onValueChange = { blockedZonesText = it },
                        label = { Text("Zonas/Comercios bloqueados (separados por coma)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Exigir Platinum / Alta demanda", color = Color.White, fontSize = 13.sp)
                        Switch(
                            checked = profile.requireBoostOrPlatinum,
                            onCheckedChange = {
                                DashPilotStateHolder.updateActiveProfile(
                                    profile.copy(requireBoostOrPlatinum = it)
                                )
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rechazar si AR baja del piso", color = Color.White, fontSize = 13.sp)
                        Switch(
                            checked = profile.blockDeclineIfArDropsBelowFloor,
                            onCheckedChange = {
                                DashPilotStateHolder.updateActiveProfile(
                                    profile.copy(blockDeclineIfArDropsBelowFloor = it)
                                )
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Rechazar normal si AR se mantiene igual", color = Color.White, fontSize = 13.sp)
                        Switch(
                            checked = profile.allowDeclineWhenArStaysSame,
                            onCheckedChange = {
                                DashPilotStateHolder.updateActiveProfile(
                                    profile.copy(allowDeclineWhenArStaysSame = it)
                                )
                            }
                        )
                    }

                    Button(
                        onClick = {
                            DashPilotStateHolder.updateActiveProfile(
                                profile.copy(
                                    minPayoutDollars = minPayText.toDoubleOrNull() ?: profile.minPayoutDollars,
                                    minDollarsPerMile = minRatioText.toDoubleOrNull() ?: profile.minDollarsPerMile,
                                    minDollarsPerHour = minHourlyText.toDoubleOrNull() ?: profile.minDollarsPerHour,
                                    minMiles = minMilesText.toDoubleOrNull() ?: profile.minMiles,
                                    maxMiles = maxMilesText.toDoubleOrNull() ?: profile.maxMiles,
                                    maxMinutes = maxMinsText.toIntOrNull() ?: profile.maxMinutes,
                                    maxStops = maxStopsText.toIntOrNull() ?: profile.maxStops,
                                    apartmentExtraDollars = aptExtraText.toDoubleOrNull() ?: profile.apartmentExtraDollars,
                                    arFloorPercent = arFloorText.toIntOrNull() ?: profile.arFloorPercent,
                                    bubbleBadgeDurationSeconds = (badgeDurationText.toIntOrNull() ?: profile.bubbleBadgeDurationSeconds).coerceAtLeast(1),
                                    safeHomeZoneKeyword = safeZoneText.trim(),
                                    scheduleStartHour = (startHourText.toIntOrNull() ?: profile.scheduleStartHour).coerceIn(0, 23),
                                    scheduleEndHour = (endHourText.toIntOrNull() ?: profile.scheduleEndHour).coerceIn(0, 23),
                                    blockedMerchantsOrZones = blockedZonesText
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD91B24)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar Parámetros del Perfil", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccionesYTogglesTab() {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val t = uiState.toggles

    @Composable
    fun ToggleRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(subtitle, color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(checked = checked, onCheckedChange = onToggle)
            }
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item { ToggleRow("Expansión interactiva de burbuja", "Permite expandir panel rápido desde la burbuja", t.bubbleExpansionEnabled) { DashPilotStateHolder.updateToggles(t.copy(bubbleExpansionEnabled = it)) } }
        item { ToggleRow("Copia en 1 toque de código de portón", "Copia el código al portapapeles con 1 toque", t.oneTapGateCopyEnabled) { DashPilotStateHolder.updateToggles(t.copy(oneTapGateCopyEnabled = it)) } }
        item { ToggleRow("Resumen de última oferta", "Muestra tienda, pago, millas y tiempo de la última orden", t.lastOfferSummaryEnabled) { DashPilotStateHolder.updateToggles(t.copy(lastOfferSummaryEnabled = it)) } }
        item { ToggleRow("Acceso rápido a perfiles", "Permite cambiar perfil rápido desde la burbuja expandida", t.quickProfileSwitchEnabled) { DashPilotStateHolder.updateToggles(t.copy(quickProfileSwitchEnabled = it)) } }
        item { ToggleRow("Pestaña derecha temporizada", "Despliega 'Aceptada' o 'Rechazada' a la derecha", t.rightBadgeEnabled) { DashPilotStateHolder.updateToggles(t.copy(rightBadgeEnabled = it)) } }
        item { ToggleRow("Alertas de voz (TTS)", "Anuncia aceptaciones y rechazos por voz", t.voiceAlertsEnabled) { DashPilotStateHolder.updateToggles(t.copy(voiceAlertsEnabled = it)) } }
        item { ToggleRow("Auto-Aceptar órdenes", "Acepta automáticamente las órdenes que cumplen filtros", t.autoAcceptEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoAcceptEnabled = it)) } }
        item { ToggleRow("Auto-Rechazar (Doble toque)", "Rechaza y confirma automáticamente las órdenes no rentables", t.autoDeclineEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoDeclineEnabled = it)) } }
        item { ToggleRow("Regreso a casa / Zona segura", "Filtra o exige coincidencia con zona segura configurada", t.safeHomeZoneEnabled) { DashPilotStateHolder.updateToggles(t.copy(safeHomeZoneEnabled = it)) } }
        item { ToggleRow("Perfil automático por horario", "Aplica franja horaria configurada en el perfil", t.autoScheduleEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoScheduleEnabled = it)) } }
        item { ToggleRow("Filtro de zonas / comercios", "Bloquea tiendas o zonas listadas en el perfil", t.merchantZoneFilterEnabled) { DashPilotStateHolder.updateToggles(t.copy(merchantZoneFilterEnabled = it)) } }
    }
}

@Composable
private fun PortonesTab(onCopyCode: (String) -> Unit) {
    val uiState by DashPilotStateHolder.state.collectAsState()
    var addressInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Guardar Código de Portón / Nota",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        label = { Text("Dirección o complejo", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text("Código (#1234, *4589, 4+ dígitos)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Nota de entrega", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            DashPilotStateHolder.addManualGateRecord(addressInput, codeInput, notesInput)
                            addressInput = ""
                            codeInput = ""
                            notesInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD91B24)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar Portón", color = Color.White)
                    }
                }
            }
        }

        items(uiState.gateRecords, key = { it.id }) { record ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(record.address, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Código: ${record.gateCode}", color = Color(0xFFFACC15), fontSize = 13.sp)
                        if (record.notes.isNotBlank()) {
                            Text(record.notes, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onCopyCode(record.gateCode) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        enabled = uiState.toggles.oneTapGateCopyEnabled
                    ) {
                        Text("Copiar", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorialTab() {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val total = uiState.decisionHistory.size
    val accepted = uiState.acceptedCount
    val declined = uiState.declinedCount

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Métricas de Sesión", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            text = "Total: $total • Aceptadas: $accepted • Rechazadas: $declined",
                            color = Color(0xFF38BDF8),
                            fontSize = 12.sp
                        )
                    }
                    OutlinedButton(onClick = { DashPilotStateHolder.clearHistory() }) {
                        Text("Limpiar", color = Color.White, fontSize = 12.sp)
                    }
                }
            }
        }

        items(uiState.decisionHistory, key = { it.id }) { entry ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(entry.merchantName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            text = entry.actionLabel,
                            color = if (entry.actionLabel == "ACEPTADA") Color(0xFF22C55E) else Color(0xFFEF4444),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "Pago: ${entry.payout?.let { "$${"%.2f".format(it)}" } ?: "--"} • ${entry.miles?.let { "${"%.1f".format(it)} mi" } ?: "--"} • ${entry.minutes ?: 0} min",
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Motivo: ${entry.reason}",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
