package com.dashpilotauto.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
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
    val isActiveNow = uiState.autoPilotEnabled && !uiState.isPausedByKillSwitch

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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isActiveNow) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = null,
                                tint = if (isActiveNow) Color(0xFF22C55E) else Color(0xFFFACC15),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isActiveNow) "Piloto Automático (Reproduciendo)" else "Piloto Automático (En Pausa)",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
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
                        text = if (uiState.isPausedByKillSwitch) "Reanudar (▶)" else "Pausar (❚❚)",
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
                text = "Órdenes simuladas: ${sim.simulatedOrdersCount} • Este dash: $${"%.2f".format(uiState.dashEarningsDollars)}" +
                    if (sim.stage == SimulationStage.WAITING_NEXT_10S) " • Siguiente en ${sim.countdownSeconds}s" else "",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
        }

        if (offer != null && (sim.stage == SimulationStage.OFFER_RINGING || sim.stage == SimulationStage.DECLINE_CONFIRM_MODAL)) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFFCBD5E1))
                                .padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                if (!offer.badgeLabel.isNullOrBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(Color(0xFF991B1B))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = offer.badgeLabel,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(Color.White)
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "¡Nueva entrega!",
                                            color = Color(0xFF0F172A),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { DashPilotStateHolder.confirmSimulatedDecline() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White)
                                ) {
                                    Text("Rechazar", color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        Card(
                            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (offer.badgeLabel == "Pago elevado para Platinum") {
                                    Text(
                                        text = "★ Pago elevado para Platinum",
                                        color = Color(0xFF1D4ED8),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                                Text(
                                    text = "$${"%.2f".format(offer.totalPayout ?: 0.0)} incl. propinas",
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 26.sp
                                )
                                Text(
                                    text = "${offer.stopsCount} paradas (${"%.1f".format(offer.totalMiles ?: 0.0)} mi) • ${offer.estimatedMinutes ?: 0} min",
                                    color = Color(0xFF1E293B),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = offer.merchantName,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = offer.addressLine,
                                    color = Color(0xFF475569),
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "◦ Punto de entrega al cliente",
                                    color = Color(0xFF334155),
                                    fontSize = 13.sp
                                )

                                if (sim.stage == SimulationStage.DECLINE_CONFIRM_MODAL) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Card(
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "¿Confirmas que quieres rechazar esta oferta?",
                                                color = Color(0xFF0F172A),
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 17.sp
                                            )
                                            Text(
                                                text = sim.declineProjectionText,
                                                color = if (sim.declineProjectionText.startsWith("No reduce")) Color(0xFF0F172A) else Color(0xFFB91C1C),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp
                                            )
                                            Text(
                                                text = "Mantener un índice de aceptación alto te ayuda a calificar para las Recompensas para Dashers.",
                                                color = Color(0xFF475569),
                                                fontSize = 12.sp
                                            )
                                            Button(
                                                onClick = { DashPilotStateHolder.confirmSimulatedDecline() },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text("Rechazar oferta", color = Color.White, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = { DashPilotStateHolder.triggerNextSimulatedOffer() },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Aceptar   0:45", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    }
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
                            modifier = Modifier.size(38.dp)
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
                                    text = "Buscando ofertas • Siguiente en ${sim.countdownSeconds}s...",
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
    var maxMinPerMileText by remember(profile.id) { mutableStateOf(profile.maxMinutesPerMile.toString()) }
    var aptExtraText by remember(profile.id) { mutableStateOf(profile.apartmentExtraDollars.toString()) }
    var arFloorText by remember(profile.id) { mutableStateOf(profile.arFloorPercent.toString()) }
    var arTargetText by remember(profile.id) { mutableStateOf(profile.arTargetLevelPercent.toString()) }
    var badgeDurationText by remember(profile.id) { mutableStateOf(profile.bubbleBadgeDurationSeconds.toString()) }
    var safeZoneText by remember(profile.id) { mutableStateOf(profile.safeHomeZoneKeyword) }
    var homeRatioText by remember(profile.id) { mutableStateOf(profile.homeReturnMinDollarsPerMile.toString()) }
    var startHourText by remember(profile.id) { mutableStateOf(profile.scheduleStartHour.toString()) }
    var endHourText by remember(profile.id) { mutableStateOf(profile.scheduleEndHour.toString()) }
    var shiftEndHourText by remember(profile.id) { mutableStateOf(profile.shiftEndHour.toString()) }
    var shiftMaxMilesText by remember(profile.id) { mutableStateOf(profile.endOfShiftMaxMiles.toString()) }
    var hiddenMinPayText by remember(profile.id) { mutableStateOf(profile.hiddenTipMinPayout.toString()) }
    var hiddenMerchantsText by remember(profile.id) { mutableStateOf(profile.hiddenTipMerchants) }
    var corridorsText by remember(profile.id) { mutableStateOf(profile.bottleneckCorridors) }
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
                        text = "Parámetros Libres y Evoluciones (1–500+)",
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
                            label = { Text("Mín $/hora", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minMilesText,
                            onValueChange = { minMilesText = it },
                            label = { Text("Millas mín", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMilesText,
                            onValueChange = { maxMilesText = it },
                            label = { Text("Millas máx", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxMinsText,
                            onValueChange = { maxMinsText = it },
                            label = { Text("Minutos máx", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxStopsText,
                            onValueChange = { maxStopsText = it },
                            label = { Text("Paradas máx", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = maxMinPerMileText,
                            onValueChange = { maxMinPerMileText = it },
                            label = { Text("Máx min/milla (Cuello botella)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = aptExtraText,
                            onValueChange = { aptExtraText = it },
                            label = { Text("Extra Apt ($)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = arFloorText,
                            onValueChange = { arFloorText = it },
                            label = { Text("Piso AR (%)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = arTargetText,
                            onValueChange = { arTargetText = it },
                            label = { Text("Meta Nivel AR (%)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = badgeDurationText,
                        onValueChange = { badgeDurationText = it },
                        label = { Text("Duración pestaña derecha en burbuja (seg)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = safeZoneText,
                            onValueChange = { safeZoneText = it },
                            label = { Text("Zona Segura (ej. Plano)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = homeRatioText,
                            onValueChange = { homeRatioText = it },
                            label = { Text("Rescate Casa $/mi", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startHourText,
                            onValueChange = { startHourText = it },
                            label = { Text("Horario inicio (0–23)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endHourText,
                            onValueChange = { endHourText = it },
                            label = { Text("Horario fin (0–23)", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = shiftEndHourText,
                            onValueChange = { shiftEndHourText = it },
                            label = { Text("Hora cierre jornada", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = shiftMaxMilesText,
                            onValueChange = { shiftMaxMilesText = it },
                            label = { Text("Máx mi cierre", color = Color.LightGray) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = hiddenMinPayText,
                        onValueChange = { hiddenMinPayText = it },
                        label = { Text("Hidden Tip pago mín ($)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = hiddenMerchantsText,
                        onValueChange = { hiddenMerchantsText = it },
                        label = { Text("Tiendas Hidden Tip (coma)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = corridorsText,
                        onValueChange = { corridorsText = it },
                        label = { Text("Corredores congestionados (coma)", color = Color.LightGray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = blockedZonesText,
                        onValueChange = { blockedZonesText = it },
                        label = { Text("Zonas/Comercios bloqueados (coma)", color = Color.LightGray) },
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
                                    maxMinutesPerMile = maxMinPerMileText.toDoubleOrNull() ?: profile.maxMinutesPerMile,
                                    apartmentExtraDollars = aptExtraText.toDoubleOrNull() ?: profile.apartmentExtraDollars,
                                    arFloorPercent = arFloorText.toIntOrNull() ?: profile.arFloorPercent,
                                    arTargetLevelPercent = arTargetText.toIntOrNull() ?: profile.arTargetLevelPercent,
                                    bubbleBadgeDurationSeconds = (badgeDurationText.toIntOrNull() ?: profile.bubbleBadgeDurationSeconds).coerceAtLeast(1),
                                    safeHomeZoneKeyword = safeZoneText.trim(),
                                    homeReturnMinDollarsPerMile = homeRatioText.toDoubleOrNull() ?: profile.homeReturnMinDollarsPerMile,
                                    scheduleStartHour = (startHourText.toIntOrNull() ?: profile.scheduleStartHour).coerceIn(0, 23),
                                    scheduleEndHour = (endHourText.toIntOrNull() ?: profile.scheduleEndHour).coerceIn(0, 23),
                                    shiftEndHour = (shiftEndHourText.toIntOrNull() ?: profile.shiftEndHour).coerceIn(0, 23),
                                    endOfShiftMaxMiles = shiftMaxMilesText.toDoubleOrNull() ?: profile.endOfShiftMaxMiles,
                                    hiddenTipMinPayout = hiddenMinPayText.toDoubleOrNull() ?: profile.hiddenTipMinPayout,
                                    hiddenTipMerchants = hiddenMerchantsText,
                                    bottleneckCorridors = corridorsText,
                                    blockedMerchantsOrZones = blockedZonesText
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD91B24)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar Parámetros y Evoluciones", color = Color.White)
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
        item { ToggleRow("Detector de Cuellos de Botella", "Rechaza órdenes con muchos min/milla o tráfico lento", t.bottleneckDetectorEnabled) { DashPilotStateHolder.updateToggles(t.copy(bottleneckDetectorEnabled = it)) } }
        item { ToggleRow("Escudo Racha AR", "Frena auto-rechazo si baja AR debajo de tu meta de nivel", t.arStreakShieldEnabled) { DashPilotStateHolder.updateToggles(t.copy(arStreakShieldEnabled = it)) } }
        item { ToggleRow("Rescate Retorno a Zona Segura", "Acepta órdenes rumbo a tu zona base con umbral flexible", t.homeReturnRescueEnabled) { DashPilotStateHolder.updateToggles(t.copy(homeReturnRescueEnabled = it)) } }
        item { ToggleRow("Detector de Hidden Tip", "Rescata órdenes cortas de tiendas de ticket alto", t.hiddenTipDetectorEnabled) { DashPilotStateHolder.updateToggles(t.copy(hiddenTipDetectorEnabled = it)) } }
        item { ToggleRow("Alerta Complejo Laberinto y Portones", "Avisa por voz y captura códigos de edificios/portones", t.mazeComplexAlertEnabled) { DashPilotStateHolder.updateToggles(t.copy(mazeComplexAlertEnabled = it)) } }
        item { ToggleRow("Modo Estricto Cierre de Jornada", "Limita millas máximas en la última hora de jornada", t.endOfShiftStrictEnabled) { DashPilotStateHolder.updateToggles(t.copy(endOfShiftStrictEnabled = it)) } }
        item { ToggleRow("Perfil automático por horario", "Cambia perfil automáticamente según franja horaria", t.autoScheduleEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoScheduleEnabled = it)) } }
        item { ToggleRow("Zona Segura Estricta", "Solo acepta entregas dentro de tu zona segura", t.safeHomeZoneEnabled) { DashPilotStateHolder.updateToggles(t.copy(safeHomeZoneEnabled = it)) } }
        item { ToggleRow("Filtro de zonas / comercios", "Bloquea tiendas o zonas listadas en el perfil", t.merchantZoneFilterEnabled) { DashPilotStateHolder.updateToggles(t.copy(merchantZoneFilterEnabled = it)) } }
        item { ToggleRow("Expansión interactiva de burbuja", "Permite expandir panel rápido desde la burbuja", t.bubbleExpansionEnabled) { DashPilotStateHolder.updateToggles(t.copy(bubbleExpansionEnabled = it)) } }
        item { ToggleRow("Copia en 1 toque de código de portón", "Copia el código al portapapeles con 1 toque", t.oneTapGateCopyEnabled) { DashPilotStateHolder.updateToggles(t.copy(oneTapGateCopyEnabled = it)) } }
        item { ToggleRow("Resumen de última oferta", "Muestra tienda, pago, millas y tiempo de la última orden", t.lastOfferSummaryEnabled) { DashPilotStateHolder.updateToggles(t.copy(lastOfferSummaryEnabled = it)) } }
        item { ToggleRow("Acceso rápido a perfiles", "Permite cambiar perfil rápido desde la burbuja expandida", t.quickProfileSwitchEnabled) { DashPilotStateHolder.updateToggles(t.copy(quickProfileSwitchEnabled = it)) } }
        item { ToggleRow("Pestaña derecha temporizada", "Despliega 'Aceptada' o 'Rechazada' a la derecha", t.rightBadgeEnabled) { DashPilotStateHolder.updateToggles(t.copy(rightBadgeEnabled = it)) } }
        item { ToggleRow("Alertas de voz (TTS)", "Anuncia aceptaciones, rechazos y alertas por voz", t.voiceAlertsEnabled) { DashPilotStateHolder.updateToggles(t.copy(voiceAlertsEnabled = it)) } }
        item { ToggleRow("Auto-Aceptar órdenes", "Acepta automáticamente las órdenes que cumplen filtros", t.autoAcceptEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoAcceptEnabled = it)) } }
        item { ToggleRow("Auto-Rechazar (Doble toque)", "Rechaza y confirma automáticamente las órdenes no rentables", t.autoDeclineEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoDeclineEnabled = it)) } }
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
    val acceptedEntries = uiState.decisionHistory.filter { it.actionLabel == "ACEPTADA" }
    val acceptedTotalPay = acceptedEntries.sumOf { it.payout ?: 0.0 }
    val acceptedTotalMins = acceptedEntries.sumOf { it.minutes ?: 0 }
    val avgHourly = if (acceptedTotalMins > 0) (acceptedTotalPay / acceptedTotalMins) * 60.0 else 0.0

    val topReasons = uiState.decisionHistory
        .groupingBy { it.reason.substringBefore("•").trim() }
        .eachCount()
        .entries
        .sortedByDescending { it.value }
        .take(3)

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Métricas y Rendimiento Real", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                text = "Total: $total • Aceptadas: $accepted • Rechazadas: $declined",
                                color = Color(0xFF38BDF8),
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Ganancia aceptada: $${"%.2f".format(acceptedTotalPay)} • Ritmo: $${"%.1f".format(avgHourly)}/h",
                                color = Color(0xFF22C55E),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedButton(onClick = { DashPilotStateHolder.clearHistory() }) {
                            Text("Limpiar", color = Color.White, fontSize = 12.sp)
                        }
                    }
                    if (topReasons.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Principales motivos: " + topReasons.joinToString(" | ") { "${it.key} (${it.value})" },
                            color = Color(0xFFFACC15),
                            fontSize = 11.sp
                        )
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
                            color = when (entry.actionLabel) {
                                "ACEPTADA" -> Color(0xFF22C55E)
                                "PROTEGIDA AR" -> Color(0xFFFACC15)
                                else -> Color(0xFFEF4444)
                            },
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
