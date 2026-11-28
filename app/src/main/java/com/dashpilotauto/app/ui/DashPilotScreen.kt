package com.dashpilotauto.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonPinCircle
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.R
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.AccentPalette
import com.dashpilotauto.app.engine.AppThemeConfig
import com.dashpilotauto.app.engine.SimulationScenario
import com.dashpilotauto.app.engine.SimulationStage
import com.dashpilotauto.app.engine.StorePickupScreenDetector
import com.dashpilotauto.app.engine.UiDesignStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ResolvedThemeColors(
    val background: Color,
    val cardBackground: Color,
    val secondaryCardBackground: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val accent: Color,
    val cardCorner: Dp,
    val buttonCorner: Dp,
    val borderColor: Color,
    val isIosStyle: Boolean
)

@Composable
private fun rememberResolvedTheme(theme: AppThemeConfig): ResolvedThemeColors {
    val accent = Color(theme.accentPalette.hexColor)
    val isIos = theme.designStyle == UiDesignStyle.IPHONE_IOS
    val cardCorner = if (isIos) 15.dp else 24.dp
    val buttonCorner = if (isIos) 13.dp else 22.dp

    return if (theme.isLightMode) {
        ResolvedThemeColors(
            background = if (isIos) Color(0xFFF2F2F7) else Color(0xFFF3F4F6),
            cardBackground = Color(0xFFFFFFFF),
            secondaryCardBackground = if (isIos) Color(0xFFE5E5EA) else Color(0xFFE5E7EB),
            primaryText = Color(0xFF0F172A),
            secondaryText = Color(0xFF475569),
            accent = accent,
            cardCorner = cardCorner,
            buttonCorner = buttonCorner,
            borderColor = if (isIos) Color(0xFFD1D1D6) else Color(0xFFCBD5E1),
            isIosStyle = isIos
        )
    } else {
        ResolvedThemeColors(
            background = if (isIos) Color(0xFF000000) else Color(0xFF090D16),
            cardBackground = if (isIos) Color(0xFF1C1C1E) else Color(0xFF151C2C),
            secondaryCardBackground = if (isIos) Color(0xFF2C2C2E) else Color(0xFF1E293B),
            primaryText = Color(0xFFF8FAFC),
            secondaryText = Color(0xFF94A3B8),
            accent = accent,
            cardCorner = cardCorner,
            buttonCorner = buttonCorner,
            borderColor = if (isIos) Color(0xFF3A3A3C) else Color(0xFF334155),
            isIosStyle = isIos
        )
    }
}

@Composable
fun DashPilotBrandHeader(versionLabel: String, colors: ResolvedThemeColors, styleLabel: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(colors.cardCorner))
            .background(colors.accent)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_dashpilot_logo),
            contentDescription = "Logo DashPilot",
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF991B1B))
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "DashPilot",
                color = Color.White,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "$versionLabel • $styleLabel",
                color = Color.White.copy(alpha = 0.92f),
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
    val colors = rememberResolvedTheme(uiState.theme)
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Inicio",
        "Simulador DD",
        "Filtros y AR",
        "Textos Rápidos",
        "Acciones y Toggles",
        "Temas y Colores",
        "Portones",
        "Historial"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        DashPilotBrandHeader(
            versionLabel = "${uiState.versionName} (Build ${uiState.versionCode})",
            colors = colors,
            styleLabel = uiState.theme.designStyle.label
        )

        Spacer(modifier = Modifier.height(10.dp))

        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            containerColor = colors.cardBackground,
            contentColor = colors.accent,
            modifier = Modifier.clip(RoundedCornerShape(colors.buttonCorner))
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == index) colors.accent else colors.secondaryText
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when (selectedTab) {
            0 -> InicioTab(
                colors = colors,
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
                onRequestOverlayAndStartBubble = onRequestOverlayAndStartBubble
            )

            1 -> SimuladorDoorDashTab(colors = colors)
            2 -> FiltrosYArTab(colors = colors)
            3 -> TextosRapidosTab(colors = colors)
            4 -> AccionesYTogglesTab(colors = colors)
            5 -> TemasYColoresTab(colors = colors)
            6 -> PortonesTab(
                colors = colors,
                onCopyCode = { code ->
                    DashPilotStateHolder.copyGateCodeToClipboard(context, code)
                }
            )

            7 -> HistorialTab(colors = colors)
        }
    }
}

@Composable
private fun TextosRapidosTab(colors: ResolvedThemeColors) {
    val context = LocalContext.current
    val uiState by DashPilotStateHolder.state.collectAsState()
    val profile = uiState.activeProfile
    val t = uiState.toggles

    var sampleName by remember { mutableStateOf("Anna M") }
    var arrivalTpl by remember(profile.id) { mutableStateOf(profile.storeArrivalMessageTemplate) }
    var wayTpl by remember(profile.id) { mutableStateOf(profile.onTheWayMessageTemplate) }
    var delayTpl by remember(profile.id) { mutableStateOf(profile.delayWaitMessageTemplate) }
    var deliveredTpl by remember(profile.id) { mutableStateOf(profile.deliveredBlessingsMessageTemplate) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Botón en Burbuja Extendida", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Muestra o esconde el botón de Texto Rápido al expandir la burbuja", color = colors.secondaryText, fontSize = 12.sp)
                    }
                    Switch(
                        checked = t.bubbleQuickTextsButtonEnabled,
                        onCheckedChange = {
                            DashPilotStateHolder.updateToggles(t.copy(bubbleQuickTextsButtonEnabled = it))
                        }
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Textos Predeterminados y Ajustes Avanzados", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    OutlinedTextField(
                        value = sampleName,
                        onValueChange = { sampleName = it },
                        label = { Text("Nombre de prueba ({nombre})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = arrivalTpl,
                        onValueChange = { arrivalTpl = it },
                        label = { Text("1. Llegada a tienda (Bendiciones + Calificación)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val built = StorePickupScreenDetector.buildEmotionalArrivalMessage(arrivalTpl, sampleName)
                            DashPilotStateHolder.copyTextToClipboard(context, "ArrivalMsg", built)
                        },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondaryCardBackground),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Copiar Texto 1 (Llegada Tienda)", color = colors.primaryText, fontSize = 12.sp)
                    }

                    OutlinedTextField(
                        value = wayTpl,
                        onValueChange = { wayTpl = it },
                        label = { Text("2. En camino tras Comenzar retiro") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val built = StorePickupScreenDetector.buildEmotionalArrivalMessage(wayTpl, sampleName)
                            DashPilotStateHolder.copyTextToClipboard(context, "OnWayMsg", built)
                        },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.secondaryCardBackground),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Copiar Texto 2 (En Camino)", color = colors.primaryText, fontSize = 12.sp)
                    }

                    OutlinedTextField(
                        value = delayTpl,
                        onValueChange = { delayTpl = it },
                        label = { Text("3. Espera en tienda / preparación") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = deliveredTpl,
                        onValueChange = { deliveredTpl = it },
                        label = { Text("4. Entrega completada (Bendiciones)") },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            DashPilotStateHolder.updateActiveProfile(
                                profile.copy(
                                    storeArrivalMessageTemplate = arrivalTpl.ifBlank { profile.storeArrivalMessageTemplate },
                                    onTheWayMessageTemplate = wayTpl.ifBlank { profile.onTheWayMessageTemplate },
                                    delayWaitMessageTemplate = delayTpl.ifBlank { profile.delayWaitMessageTemplate },
                                    deliveredBlessingsMessageTemplate = deliveredTpl.ifBlank { profile.deliveredBlessingsMessageTemplate }
                                )
                            )
                        },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar Textos Predeterminados", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun InicioTab(
    colors: ResolvedThemeColors,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestOverlayAndStartBubble: () -> Unit
) {
    val context = LocalContext.current
    val uiState by DashPilotStateHolder.state.collectAsState()
    val isActiveNow = !DashPilotStateHolder.isGestureSafetyPaused()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isActiveNow) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                                contentDescription = null,
                                tint = if (isActiveNow) Color(0xFF16A34A) else Color(0xFFD97706),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isActiveNow) "Piloto Automático (Activo)" else "Piloto Automático (En Pausa)",
                                color = colors.primaryText,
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
                        text = "Estado: ${uiState.lastStatusText} (${uiState.lastScreenContext.name})",
                        color = colors.accent,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Regla / Detalle: ${uiState.lastDecisionReason}",
                        color = colors.secondaryText,
                        fontSize = 12.sp
                    )
                    if (uiState.toggles.lastOfferSummaryEnabled) {
                        Text(
                            text = "Última oferta: ${uiState.lastOfferSummaryText}",
                            color = colors.primaryText,
                            fontSize = 12.sp
                        )
                    }
                    if (colors.isIosStyle) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = colors.borderColor)
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Text(
                        text = "Hoy Auto-Aceptadas: ${uiState.dailyAutoAcceptedCount} ($${"%.2f".format(uiState.dailyAutoAcceptedEarnings)}) • Rechazadas: ${uiState.dailyDeclinedCount}",
                        color = colors.primaryText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "AR100: ${uiState.rolling100ArPercent}% • Último AR: ${uiState.lastArCurrentPercent?.let { "$it%" } ?: "--"} → ${uiState.lastArProjectedPercent?.let { "$it%" } ?: "--"}",
                        color = colors.accent,
                        fontSize = 12.sp
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Abrir DoorDash al llegar ¡Nueva entrega!", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Salta desde cualquier app al recibir notificación aunque estés en silencio", color = colors.secondaryText, fontSize = 12.sp)
                    }
                    Switch(
                        checked = uiState.toggles.autoOpenDoorDashOnNotificationEnabled,
                        onCheckedChange = {
                            DashPilotStateHolder.updateToggles(
                                uiState.toggles.copy(autoOpenDoorDashOnNotificationEnabled = it)
                            )
                        }
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Modo Lluvia / Noche (+$${"%.2f".format(uiState.activeProfile.rainNightExtraDollars)})", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Sube mínimo de pago, exige mayor $/milla y evita apartamentos", color = colors.secondaryText, fontSize = 12.sp)
                    }
                    Switch(
                        checked = uiState.toggles.rainNightModeEnabled,
                        onCheckedChange = {
                            DashPilotStateHolder.updateToggles(uiState.toggles.copy(rainNightModeEnabled = it))
                        }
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
                    shape = RoundedCornerShape(colors.buttonCorner),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Accesibilidad", color = Color.White, fontSize = 11.sp)
                }
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        }
                    },
                    shape = RoundedCornerShape(colors.buttonCorner),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Notificaciones", color = Color.White, fontSize = 11.sp)
                }
                Button(
                    onClick = onRequestOverlayAndStartBubble,
                    shape = RoundedCornerShape(colors.buttonCorner),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Burbuja", color = Color.White, fontSize = 11.sp)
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
                    shape = RoundedCornerShape(colors.buttonCorner),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (uiState.isPausedByKillSwitch) "Reanudar (▶)" else "Pausar (❚❚)",
                        color = colors.primaryText,
                        fontSize = 12.sp
                    )
                }
                OutlinedButton(
                    onClick = { DashPilotStateHolder.toggleBubbleExpanded() },
                    enabled = uiState.toggles.bubbleExpansionEnabled,
                    shape = RoundedCornerShape(colors.buttonCorner),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (uiState.bubbleExpanded) "Contraer Burbuja" else "Expandir Burbuja",
                        color = colors.primaryText,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun DoorDashRealisticMapCanvas(
    zoneTitle: String,
    surgeLabel: String?,
    isDeclineModal: Boolean,
    onDeclineClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(215.dp)
            .background(Color(0xFFE5E7EB))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            val gridColor = Color(0xFFD1D5DB)
            for (i in 1..8) {
                val x = (w / 9f) * i
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 2f)
            }
            for (j in 1..6) {
                val y = (h / 7f) * j
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 2f)
            }

            drawLine(Color(0xFFFDE68A), Offset(w * 0.25f, 0f), Offset(w * 0.65f, h), strokeWidth = 7f)
            drawLine(Color(0xFFFCD34D), Offset(0f, h * 0.45f), Offset(w, h * 0.35f), strokeWidth = 6f)

            val surgePolygon = Path().apply {
                moveTo(w * 0.08f, h * 0.35f)
                lineTo(w * 0.48f, h * 0.25f)
                lineTo(w * 0.78f, h * 0.38f)
                lineTo(w * 0.72f, h * 0.88f)
                lineTo(w * 0.14f, h * 0.85f)
                close()
            }
            drawPath(surgePolygon, color = Color(0x38DC2626))
            drawPath(surgePolygon, color = Color(0xFFDC2626), style = Stroke(width = 3f))

            val driverPos = Offset(w * 0.56f, h * 0.36f)
            val storePos = Offset(w * 0.68f, h * 0.32f)
            val elbowPos = Offset(w * 0.68f, h * 0.66f)
            val customerPos = Offset(w * 0.80f, h * 0.66f)

            val routePath = Path().apply {
                moveTo(driverPos.x, driverPos.y)
                lineTo(storePos.x, storePos.y)
                lineTo(elbowPos.x, elbowPos.y)
                lineTo(customerPos.x, customerPos.y)
            }
            drawPath(
                path = routePath,
                color = Color(0xFF1E293B),
                style = Stroke(width = 7f, cap = StrokeCap.Round)
            )

            drawCircle(Color.White, radius = 14f, center = driverPos)
            drawCircle(Color(0xFF2563EB), radius = 10f, center = driverPos)

            drawCircle(Color(0xFF0F172A), radius = 22f, center = storePos)
            drawCircle(Color.White, radius = 6f, center = Offset(storePos.x, storePos.y + 24f))

            drawCircle(Color(0xFF0F172A), radius = 22f, center = customerPos)
            drawCircle(Color.White, radius = 6f, center = Offset(customerPos.x, customerPos.y + 24f))
        }

        Text(
            text = zoneTitle,
            color = Color(0xFF475569),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 14.dp, top = 46.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.White)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isDeclineModal) "Confirmación de rechazo" else "🛍 ¡Nueva entrega!",
                    color = Color(0xFF0F172A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            if (!isDeclineModal) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.White)
                        .clickable { onDeclineClick() }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Rechazar",
                        color = Color(0xFF0F172A),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (!surgeLabel.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp, top = 36.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF991B1B))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = surgeLabel,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SimuladorDoorDashTab(colors: ResolvedThemeColors) {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val sim = uiState.simulation
    val offer = sim.currentOffer
    val profile = uiState.activeProfile

    var waitSecInput by remember(sim.waitBetweenOrdersSeconds) { mutableStateOf(sim.waitBetweenOrdersSeconds.toString()) }
    var simMinPayText by remember(profile.id, profile.minPayoutDollars) { mutableStateOf(profile.minPayoutDollars.toString()) }
    var simMinRatioText by remember(profile.id, profile.minDollarsPerMile) { mutableStateOf(profile.minDollarsPerMile.toString()) }
    var simMaxMilesText by remember(profile.id, profile.maxMiles) { mutableStateOf(profile.maxMiles.toString()) }
    var simMaxMinsText by remember(profile.id, profile.maxMinutes) { mutableStateOf(profile.maxMinutes.toString()) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { DashPilotStateHolder.toggleSimulationControlsExpanded() },
                    shape = RoundedCornerShape(colors.buttonCorner),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.secondaryCardBackground),
                    modifier = Modifier.weight(1.1f)
                ) {
                    Icon(
                        imageVector = if (sim.controlsExpanded) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = null,
                        tint = colors.primaryText,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (sim.controlsExpanded) "Ocultar" else "Filtros",
                        color = colors.primaryText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = {
                        if (sim.isRunningLoop) {
                            DashPilotStateHolder.stopSimulationLoop()
                        } else {
                            DashPilotStateHolder.startSimulationLoop()
                        }
                    },
                    shape = RoundedCornerShape(colors.buttonCorner),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (sim.isRunningLoop) Color(0xFFDC2626) else Color(0xFF16A34A)
                    ),
                    modifier = Modifier.weight(1.1f)
                ) {
                    Text(
                        text = if (sim.isRunningLoop) "Detener" else "Bucle (${sim.waitBetweenOrdersSeconds}s)",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }

                OutlinedButton(
                    onClick = { DashPilotStateHolder.triggerNextSimulatedOffer() },
                    shape = RoundedCornerShape(colors.buttonCorner),
                    modifier = Modifier.weight(0.85f)
                ) {
                    Text("Orden", color = colors.primaryText, fontSize = 11.sp)
                }

                OutlinedButton(
                    onClick = { DashPilotStateHolder.simulateStorePickupScreen("Anna M") },
                    shape = RoundedCornerShape(colors.buttonCorner),
                    modifier = Modifier.weight(0.95f)
                ) {
                    Text("Recogida", color = colors.primaryText, fontSize = 11.sp)
                }
            }
        }

        if (sim.controlsExpanded) {
            item {
                Card(
                    shape = RoundedCornerShape(colors.cardCorner),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Escenario y Parámetros Avanzados de Simulación", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SimulationScenario.entries.take(3).forEach { sc ->
                                Button(
                                    onClick = { DashPilotStateHolder.setSimulationScenario(sc) },
                                    shape = RoundedCornerShape(colors.buttonCorner),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (sim.scenario == sc) colors.accent else colors.secondaryCardBackground
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = sc.label,
                                        fontSize = 10.sp,
                                        color = if (sim.scenario == sc) Color.White else colors.primaryText
                                    )
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SimulationScenario.entries.drop(3).forEach { sc ->
                                Button(
                                    onClick = { DashPilotStateHolder.setSimulationScenario(sc) },
                                    shape = RoundedCornerShape(colors.buttonCorner),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (sim.scenario == sc) colors.accent else colors.secondaryCardBackground
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = sc.label,
                                        fontSize = 10.sp,
                                        color = if (sim.scenario == sc) Color.White else colors.primaryText
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = simMinPayText,
                                onValueChange = { simMinPayText = it },
                                label = { Text("Pago mín ($)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = simMinRatioText,
                                onValueChange = { simMinRatioText = it },
                                label = { Text("Mín $/mi", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = waitSecInput,
                                onValueChange = {
                                    waitSecInput = it
                                    it.toIntOrNull()?.let { sec -> DashPilotStateHolder.setSimulationWaitSeconds(sec) }
                                },
                                label = { Text("Espera (s)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = simMaxMilesText,
                                onValueChange = { simMaxMilesText = it },
                                label = { Text("Millas máx", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = simMaxMinsText,
                                onValueChange = { simMaxMinsText = it },
                                label = { Text("Minutos máx", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    DashPilotStateHolder.updateActiveProfile(
                                        profile.copy(
                                            minPayoutDollars = simMinPayText.toDoubleOrNull() ?: profile.minPayoutDollars,
                                            minDollarsPerMile = simMinRatioText.toDoubleOrNull() ?: profile.minDollarsPerMile,
                                            maxMiles = simMaxMilesText.toDoubleOrNull() ?: profile.maxMiles,
                                            maxMinutes = simMaxMinsText.toIntOrNull() ?: profile.maxMinutes
                                        )
                                    )
                                },
                                shape = RoundedCornerShape(colors.buttonCorner),
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Aplicar", color = Color.White, fontSize = 11.sp)
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("No-Tip Shield", color = colors.primaryText, fontSize = 11.sp)
                                Switch(
                                    checked = uiState.toggles.noTipShieldEnabled,
                                    onCheckedChange = {
                                        DashPilotStateHolder.updateToggles(uiState.toggles.copy(noTipShieldEnabled = it))
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Chat Recogida", color = colors.primaryText, fontSize = 11.sp)
                                Switch(
                                    checked = uiState.toggles.autoStoreArrivalMessageEnabled,
                                    onCheckedChange = {
                                        DashPilotStateHolder.updateToggles(uiState.toggles.copy(autoStoreArrivalMessageEnabled = it))
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        if (sim.stage == SimulationStage.STORE_PICKUP_PREVIEW) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(24.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = sim.pickupDueTimeText,
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = "Llegaste a tiempo",
                            color = Color(0xFF475569),
                            fontSize = 13.sp
                        )
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Orden para", color = Color(0xFFEB1700), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text(sim.pickupCustomerName, color = Color(0xFF0F172A), fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFF1F5F9)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Phone, contentDescription = "Llamar", tint = Color(0xFF0F172A))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFDCFCE7))
                                        .clickable { DashPilotStateHolder.sendSimulatedPickupChatMessage() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.ChatBubble, contentDescription = "Mensaje", tint = Color(0xFF15803D))
                                }
                            }
                        }

                        if (sim.pickupHasVipTipNote) {
                            Card(
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFDCFCE7))
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Haz que esta entrega cuente",
                                        color = Color(0xFF14532D),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    Text(
                                        text = "Este cliente tiende a dejar propinas y calificaciones más altas.",
                                        color = Color(0xFF166534),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.ShoppingBag, contentDescription = null, tint = Color(0xFF0F172A), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(sim.pickupItemsCountText, color = Color(0xFF0F172A), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }

                        Text(
                            text = "1× Dole® Lemonade (Bebida)\n1× Oven-Roasted Turkey • Hearty Multigrain",
                            color = Color(0xFF334155),
                            fontSize = 12.sp
                        )

                        Button(
                            onClick = { DashPilotStateHolder.sendSimulatedPickupChatMessage() },
                            shape = RoundedCornerShape(28.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Enviar Mensaje Auto (Bendiciones)", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (offer != null && (sim.stage == SimulationStage.OFFER_RINGING || sim.stage == SimulationStage.DECLINE_CONFIRM_MODAL)) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(24.dp))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        DoorDashRealisticMapCanvas(
                            zoneTitle = offer.mapZoneTitle,
                            surgeLabel = offer.mapSurgeLabel,
                            isDeclineModal = sim.stage == SimulationStage.DECLINE_CONFIRM_MODAL,
                            onDeclineClick = { DashPilotStateHolder.confirmSimulatedDecline() }
                        )

                        if (sim.stage == SimulationStage.DECLINE_CONFIRM_MODAL) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White)
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "¿Confirmas que quieres rechazar esta oferta?",
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 20.sp
                                )

                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = sim.declineProjectionText,
                                            color = Color(0xFF0F172A),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 17.sp
                                        )
                                        Text(
                                            text = "Mantener un índice de aceptación alto te ayuda a calificar para las Recompensas para Dashers.",
                                            color = Color(0xFF475569),
                                            fontSize = 12.sp
                                        )
                                        HorizontalDivider()
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Pausar ofertas de esta tienda",
                                                    color = Color(0xFF1D4ED8),
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                                Text(
                                                    text = "Gracias a tu estado Platinum",
                                                    color = Color(0xFF475569),
                                                    fontSize = 11.sp
                                                )
                                            }
                                            Switch(
                                                checked = sim.pauseStoreSwitchChecked,
                                                onCheckedChange = { DashPilotStateHolder.toggleSimulationPauseStoreSwitch(it) }
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(28.dp))
                                        .background(Color(0xFFEB1700))
                                        .clickable { DashPilotStateHolder.confirmSimulatedDecline() }
                                        .padding(horizontal = 20.dp, vertical = 14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Spacer(modifier = Modifier.width(24.dp))
                                        Text(
                                            text = "Rechazar oferta",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 16.sp
                                        )
                                        Text(
                                            text = "0:${sim.offerTimerSeconds}",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White)
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!offer.badgeLabel.isNullOrBlank()) {
                                    Text(
                                        text = "★ ${offer.badgeLabel}",
                                        color = Color(0xFF1D4ED8),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                }
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(
                                        text = "$${"%.2f".format(offer.totalPayout ?: 0.0)}",
                                        color = if (offer.badgeLabel?.contains("Platinum") == true) Color(0xFF1D4ED8) else Color(0xFF0F172A),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 32.sp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "incl. propinas",
                                        color = Color(0xFF475569),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        modifier = Modifier.padding(bottom = 4.dp)
                                    )
                                }
                                Text(
                                    text = "${offer.stopsCount} paradas (${"%.1f".format(offer.totalMiles ?: 0.0)} mi) • ${offer.estimatedMinutes ?: 0} min" +
                                        if (offer.isShopAndDeliver) " • ${offer.shopItemsCount} artículos" else "",
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )

                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(
                                        imageVector = Icons.Filled.Storefront,
                                        contentDescription = null,
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = offer.merchantName,
                                            color = Color(0xFF0F172A),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp
                                        )
                                        Text(
                                            text = offer.addressLine,
                                            color = Color(0xFF475569),
                                            fontSize = 13.sp
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.PersonPinCircle,
                                        contentDescription = null,
                                        tint = Color(0xFF0F172A),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (offer.stopsCount >= 3) "Varias entregas (${offer.stopsCount - 1} paradas)" else "Punto de entrega al cliente",
                                        color = Color(0xFF0F172A),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(28.dp))
                                        .background(Color(0xFFEB1700))
                                        .clickable { DashPilotStateHolder.triggerNextSimulatedOffer() }
                                        .padding(horizontal = 20.dp, vertical = 14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Spacer(modifier = Modifier.width(24.dp))
                                        Text(
                                            text = "Aceptar",
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 17.sp
                                        )
                                        Text(
                                            text = "0:${sim.offerTimerSeconds}",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (sim.stage == SimulationStage.IDLE || sim.stage == SimulationStage.RESULT_BANNER || sim.stage == SimulationStage.WAITING_NEXT_10S) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier.border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(22.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xFFF1F5F9))
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = "$${"%.2f".format(uiState.dashEarningsDollars)}",
                                        color = Color(0xFF15803D),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp
                                    )
                                    Text(
                                        text = "Este dash",
                                        color = Color(0xFF334155),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Text(
                                text = "Simuladas: ${sim.simulatedOrdersCount}",
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        if (sim.stage != SimulationStage.IDLE) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (sim.resultIsAccepted) Color(0xFFDCFCE7) else Color(0xFFFEE2E2))
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (sim.resultIsAccepted) Icons.Filled.CheckCircle else Icons.Filled.Cancel,
                                    contentDescription = null,
                                    tint = if (sim.resultIsAccepted) Color(0xFF16A34A) else Color(0xFFDC2626),
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sim.resultTitle,
                                        color = Color(0xFF0F172A),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp
                                    )
                                    Text(
                                        text = sim.resultDetail,
                                        color = Color(0xFF334155),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Buscando ofertas.",
                            color = Color(0xFF0F172A),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp
                        )
                        Text(
                            text = if (sim.stage == SimulationStage.WAITING_NEXT_10S) {
                                "Esperando ${sim.waitBetweenOrdersSeconds}s para simular siguiente orden... (${sim.countdownSeconds}s)"
                            } else {
                                "Es más probable que recibas ofertas en zonas populares (Richardson, Lakewood, Plano)."
                            },
                            color = Color(0xFF475569),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TemasYColoresTab(colors: ResolvedThemeColors) {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val theme = uiState.theme
    var importJsonInput by remember { mutableStateOf("") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Fondo de la Aplicación", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { DashPilotStateHolder.updateTheme(theme.copy(isLightMode = true)) },
                            shape = RoundedCornerShape(colors.buttonCorner),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (theme.isLightMode) colors.accent else colors.secondaryCardBackground
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Fondo Blanco (Claro)", color = if (theme.isLightMode) Color.White else colors.primaryText, fontSize = 12.sp)
                        }
                        Button(
                            onClick = { DashPilotStateHolder.updateTheme(theme.copy(isLightMode = false)) },
                            shape = RoundedCornerShape(colors.buttonCorner),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (!theme.isLightMode) colors.accent else colors.secondaryCardBackground
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Fondo Negro (Oscuro)", color = if (!theme.isLightMode) Color.White else colors.primaryText, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Aspecto de Interfaz (Samsung One UI 9 vs. iPhone)", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UiDesignStyle.entries.forEach { style ->
                            val selected = theme.designStyle == style
                            Button(
                                onClick = { DashPilotStateHolder.updateTheme(theme.copy(designStyle = style)) },
                                shape = RoundedCornerShape(colors.buttonCorner),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) colors.accent else colors.secondaryCardBackground
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(style.label, color = if (selected) Color.White else colors.primaryText, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Color Principal de Botones, Pestañas y Opciones", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    AccentPalette.entries.forEach { palette ->
                        val isSelected = theme.accentPalette == palette
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(colors.buttonCorner))
                                .background(if (isSelected) Color(palette.hexColor).copy(alpha = 0.16f) else colors.secondaryCardBackground)
                                .clickable {
                                    DashPilotStateHolder.updateTheme(
                                        theme.copy(accentPalette = palette, customButtonHex = palette.hexColor)
                                    )
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(palette.hexColor))
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(palette.label, color = colors.primaryText, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            }
                            if (isSelected) {
                                Text("Activo", color = Color(palette.hexColor), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Exportar / Importar Respaldo JSON", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Button(
                        onClick = { DashPilotStateHolder.generateBackupJson() },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Exportar Respaldo JSON", color = Color.White, fontSize = 12.sp)
                    }
                    OutlinedTextField(
                        value = importJsonInput,
                        onValueChange = { importJsonInput = it },
                        label = { Text("Pegar JSON para restaurar") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            val targetJson = importJsonInput.ifBlank { uiState.exportedBackupJson }
                            if (targetJson.isNotBlank()) {
                                DashPilotStateHolder.importBackupJson(targetJson)
                            }
                        },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Importar y Restaurar JSON", color = Color.White, fontSize = 12.sp)
                    }
                    if (uiState.exportedBackupJson.isNotBlank()) {
                        Text(
                            text = uiState.exportedBackupJson.take(260) + "...",
                            color = colors.secondaryText,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FiltrosYArTab(colors: ResolvedThemeColors) {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val profile = uiState.activeProfile

    var minPayEnabled by remember(profile.id) { mutableStateOf(profile.minPayoutEnabled) }
    var minPayText by remember(profile.id) { mutableStateOf(profile.minPayoutDollars.toString()) }
    var stackPayEnabled by remember(profile.id) { mutableStateOf(profile.stackMinPayoutEnabled) }
    var stackPayText by remember(profile.id) { mutableStateOf(profile.minDollarsForStackedOrders.toString()) }
    var minRatioEnabled by remember(profile.id) { mutableStateOf(profile.minDollarsPerMileEnabled) }
    var minRatioText by remember(profile.id) { mutableStateOf(profile.minDollarsPerMile.toString()) }
    var minHourlyEnabled by remember(profile.id) { mutableStateOf(profile.minDollarsPerHourEnabled) }
    var minHourlyText by remember(profile.id) { mutableStateOf(profile.minDollarsPerHour.toString()) }
    var milesRangeEnabled by remember(profile.id) { mutableStateOf(profile.milesRangeEnabled) }
    var minMilesText by remember(profile.id) { mutableStateOf(profile.minMiles.toString()) }
    var maxMilesText by remember(profile.id) { mutableStateOf(profile.maxMiles.toString()) }
    var minsRangeEnabled by remember(profile.id) { mutableStateOf(profile.minutesRangeEnabled) }
    var minMinsText by remember(profile.id) { mutableStateOf(profile.minMinutes.toString()) }
    var maxMinsText by remember(profile.id) { mutableStateOf(profile.maxMinutes.toString()) }
    var maxStopsEnabled by remember(profile.id) { mutableStateOf(profile.maxStopsEnabled) }
    var maxStopsText by remember(profile.id) { mutableStateOf(profile.maxStops.toString()) }
    var maxMinPerMileText by remember(profile.id) { mutableStateOf(profile.maxMinutesPerMile.toString()) }
    var minTipText by remember(profile.id) { mutableStateOf(profile.minEstimatedTipDollars.toString()) }
    var maxShopItemsText by remember(profile.id) { mutableStateOf(profile.maxShopItems.toString()) }
    var unicornPayText by remember(profile.id) { mutableStateOf(profile.unicornMinPayout.toString()) }
    var unicornRatioText by remember(profile.id) { mutableStateOf(profile.unicornMinDollarsPerMile.toString()) }
    var arTriggerText by remember(profile.id) { mutableStateOf(profile.arFarmingTriggerBelowPercent.toString()) }
    var arStopText by remember(profile.id) { mutableStateOf(profile.arFarmingStopAtPercent.toString()) }
    var consecDeclinesText by remember(profile.id) { mutableStateOf(profile.consecutiveDeclinesToPauseStore.toString()) }
    var gateRadiusText by remember(profile.id) { mutableStateOf(profile.gateRadiusMeters.toString()) }
    var routesApiKeyText by remember(profile.id) { mutableStateOf(profile.googleRoutesApiKey) }
    var safeZoneText by remember(profile.id) { mutableStateOf(profile.safeHomeZoneKeyword) }
    var homeRatioText by remember(profile.id) { mutableStateOf(profile.homeReturnMinDollarsPerMile.toString()) }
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
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (idx == uiState.activeProfileIndex) colors.accent else colors.secondaryCardBackground
                        )
                    ) {
                        Text(p.name, fontSize = 12.sp, color = if (idx == uiState.activeProfileIndex) Color.White else colors.primaryText)
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Ajustar y Activar/Desactivar Cada Parámetro (1–500+)",
                        color = colors.primaryText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(checked = minPayEnabled, onCheckedChange = { minPayEnabled = it })
                        OutlinedTextField(
                            value = minPayText,
                            onValueChange = { minPayText = it },
                            label = { Text("Pago mín ($)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(checked = stackPayEnabled, onCheckedChange = { stackPayEnabled = it })
                        OutlinedTextField(
                            value = stackPayText,
                            onValueChange = { stackPayText = it },
                            label = { Text("Pago mín Stacks ($)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(checked = minRatioEnabled, onCheckedChange = { minRatioEnabled = it })
                        OutlinedTextField(
                            value = minRatioText,
                            onValueChange = { minRatioText = it },
                            label = { Text("Mín $/milla") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = minHourlyEnabled, onCheckedChange = { minHourlyEnabled = it })
                        OutlinedTextField(
                            value = minHourlyText,
                            onValueChange = { minHourlyText = it },
                            label = { Text("Mín $/hora") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Switch(checked = milesRangeEnabled, onCheckedChange = { milesRangeEnabled = it })
                        OutlinedTextField(
                            value = minMilesText,
                            onValueChange = { minMilesText = it },
                            label = { Text("Mi mín") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMilesText,
                            onValueChange = { maxMilesText = it },
                            label = { Text("Mi máx") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Switch(checked = minsRangeEnabled, onCheckedChange = { minsRangeEnabled = it })
                        OutlinedTextField(
                            value = minMinsText,
                            onValueChange = { minMinsText = it },
                            label = { Text("Min mín") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMinsText,
                            onValueChange = { maxMinsText = it },
                            label = { Text("Min máx") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(checked = maxStopsEnabled, onCheckedChange = { maxStopsEnabled = it })
                        OutlinedTextField(
                            value = maxStopsText,
                            onValueChange = { maxStopsText = it },
                            label = { Text("Paradas máx") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxMinPerMileText,
                            onValueChange = { maxMinPerMileText = it },
                            label = { Text("Máx min/mi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = arTriggerText,
                            onValueChange = { arTriggerText = it },
                            label = { Text("Farming AR < %") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = arStopText,
                            onValueChange = { arStopText = it },
                            label = { Text("Salir Farm >= %") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = consecDeclinesText,
                            onValueChange = { consecDeclinesText = it },
                            label = { Text("Rechazos pausa tienda") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = gateRadiusText,
                            onValueChange = { gateRadiusText = it },
                            label = { Text("Radio GPS portón (m)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = minTipText,
                            onValueChange = { minTipText = it },
                            label = { Text("Propina mín ($)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxShopItemsText,
                            onValueChange = { maxShopItemsText = it },
                            label = { Text("Máx ítems Shop") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unicornPayText,
                            onValueChange = { unicornPayText = it },
                            label = { Text("Unicornio Pago ($)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unicornRatioText,
                            onValueChange = { unicornRatioText = it },
                            label = { Text("Unicornio $/mi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = routesApiKeyText,
                        onValueChange = { routesApiKeyText = it },
                        label = { Text("Google Routes API Key (Tráfico en vivo)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = safeZoneText,
                            onValueChange = { safeZoneText = it },
                            label = { Text("Zona Segura") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = homeRatioText,
                            onValueChange = { homeRatioText = it },
                            label = { Text("Rescate Casa $/mi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = blockedZonesText,
                        onValueChange = { blockedZonesText = it },
                        label = { Text("Zonas/Comercios bloqueados (coma)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            DashPilotStateHolder.updateActiveProfile(
                                profile.copy(
                                    minPayoutEnabled = minPayEnabled,
                                    minPayoutDollars = minPayText.toDoubleOrNull() ?: profile.minPayoutDollars,
                                    stackMinPayoutEnabled = stackPayEnabled,
                                    minDollarsForStackedOrders = stackPayText.toDoubleOrNull() ?: profile.minDollarsForStackedOrders,
                                    minDollarsPerMileEnabled = minRatioEnabled,
                                    minDollarsPerMile = minRatioText.toDoubleOrNull() ?: profile.minDollarsPerMile,
                                    minDollarsPerHourEnabled = minHourlyEnabled,
                                    minDollarsPerHour = minHourlyText.toDoubleOrNull() ?: profile.minDollarsPerHour,
                                    milesRangeEnabled = milesRangeEnabled,
                                    minMiles = minMilesText.toDoubleOrNull() ?: profile.minMiles,
                                    maxMiles = maxMilesText.toDoubleOrNull() ?: profile.maxMiles,
                                    minutesRangeEnabled = minsRangeEnabled,
                                    minMinutes = minMinsText.toIntOrNull() ?: profile.minMinutes,
                                    maxMinutes = maxMinsText.toIntOrNull() ?: profile.maxMinutes,
                                    maxStopsEnabled = maxStopsEnabled,
                                    maxStops = maxStopsText.toIntOrNull() ?: profile.maxStops,
                                    minEstimatedTipDollars = minTipText.toDoubleOrNull() ?: profile.minEstimatedTipDollars,
                                    maxShopItems = maxShopItemsText.toIntOrNull() ?: profile.maxShopItems,
                                    unicornMinPayout = unicornPayText.toDoubleOrNull() ?: profile.unicornMinPayout,
                                    unicornMinDollarsPerMile = unicornRatioText.toDoubleOrNull() ?: profile.unicornMinDollarsPerMile,
                                    arFarmingTriggerBelowPercent = (arTriggerText.toIntOrNull() ?: profile.arFarmingTriggerBelowPercent).coerceIn(0, 100),
                                    arFarmingStopAtPercent = (arStopText.toIntOrNull() ?: profile.arFarmingStopAtPercent).coerceIn(0, 100),
                                    consecutiveDeclinesToPauseStore = (consecDeclinesText.toIntOrNull() ?: profile.consecutiveDeclinesToPauseStore).coerceAtLeast(1),
                                    gateRadiusMeters = (gateRadiusText.toDoubleOrNull() ?: profile.gateRadiusMeters).coerceAtLeast(15.0),
                                    googleRoutesApiKey = routesApiKeyText.trim(),
                                    maxMinutesPerMile = maxMinPerMileText.toDoubleOrNull() ?: profile.maxMinutesPerMile,
                                    safeHomeZoneKeyword = safeZoneText.trim(),
                                    homeReturnMinDollarsPerMile = homeRatioText.toDoubleOrNull() ?: profile.homeReturnMinDollarsPerMile,
                                    blockedMerchantsOrZones = blockedZonesText
                                )
                            )
                        },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar Todos los Parámetros y Estados", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccionesYTogglesTab(colors: ResolvedThemeColors) {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val t = uiState.toggles

    @Composable
    fun ToggleRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
        Card(
            shape = RoundedCornerShape(colors.cardCorner),
            colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
            modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(subtitle, color = colors.secondaryText, fontSize = 12.sp)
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
        item { ToggleRow("Captura y Copia Auto de Portones", "Lee, guarda y copia automáticamente códigos de portón y edificios", t.autoGateCaptureEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoGateCaptureEnabled = it)) } }
        item { ToggleRow("Botón Texto Rápido en Burbuja", "Muestra el botón de Texto Rápido dentro de la burbuja extendida", t.bubbleQuickTextsButtonEnabled) { DashPilotStateHolder.updateToggles(t.copy(bubbleQuickTextsButtonEnabled = it)) } }
        item { ToggleRow("Guardia Anti-Mal-Pulsación", "Valida botones, áreas seguras y enfriamiento para evitar toques erróneos", t.antiMisTapGuardEnabled) { DashPilotStateHolder.updateToggles(t.copy(antiMisTapGuardEnabled = it)) } }
        item { ToggleRow("Pausa Inteligente Llamada / Teclado", "Pausa gestos automáticos si hay llamada telefónica o escritura manual", t.smartCallKeyboardPauseEnabled) { DashPilotStateHolder.updateToggles(t.copy(smartCallKeyboardPauseEnabled = it)) } }
        item { ToggleRow("Google Routes API Tráfico Real", "Consulta tráfico en vivo por coordenadas o corredores congestionados", t.liveRoutesTrafficEnabled) { DashPilotStateHolder.updateToggles(t.copy(liveRoutesTrafficEnabled = it)) } }
        item { ToggleRow("Alerta GPS Portón (Radio 150m)", "Avisa por voz y copia código cuando entras al radio GPS de un portón", t.gpsGateRadiusAlertEnabled) { DashPilotStateHolder.updateToggles(t.copy(gpsGateRadiusAlertEnabled = it)) } }
        item { ToggleRow("Segundo Mensaje al Comenzar Retiro", "Envía mensaje corto al pasar de recogida en tienda a entrega en camino", t.autoOnTheWayMessageEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoOnTheWayMessageEnabled = it)) } }
        item { ToggleRow("Auto-Pausa Tienda tras N Rechazos", "Activa pausa de tienda automáticamente al rechazar N veces seguidas", t.autoPauseStoreOnConsecutiveDeclinesEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoPauseStoreOnConsecutiveDeclinesEnabled = it)) } }
        item { ToggleRow("Farming de AR Automático por Umbral", "Enciende y apaga Farming AR solo según tu porcentaje AR configurado", t.autoArFarmingThresholdEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoArFarmingThresholdEnabled = it)) } }
        item { ToggleRow("Contexto Estricto de Oferta", "Evita leer horas, artículos o detalles de recogida como si fueran ofertas", t.strictOfferScreenRequired) { DashPilotStateHolder.updateToggles(t.copy(strictOfferScreenRequired = it)) } }
        item { ToggleRow("Aviso de Bebidas y Faltantes", "Avisa por voz al entrar en recogida para revisar bebidas y artículos", t.pickupDrinkReminderEnabled) { DashPilotStateHolder.updateToggles(t.copy(pickupDrinkReminderEnabled = it)) } }
        item { ToggleRow("Mensaje Auto al Cliente en Tienda", "Detecta nombre, artículos y chat para avisar llegada y pedir buena calificación", t.autoStoreArrivalMessageEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoStoreArrivalMessageEnabled = it)) } }
        item { ToggleRow("Abrir DoorDash al llegar ¡Nueva entrega!", "Trae DoorDash al frente desde cualquier app aunque estés en silencio", t.autoOpenDoorDashOnNotificationEnabled) { DashPilotStateHolder.updateToggles(t.copy(autoOpenDoorDashOnNotificationEnabled = it)) } }
        item { ToggleRow("Escáner No-Tip / Tip-Bait Shield", "Rechaza órdenes cuya propina estimada es menor al mínimo", t.noTipShieldEnabled) { DashPilotStateHolder.updateToggles(t.copy(noTipShieldEnabled = it)) } }
        item { ToggleRow("Unicornio Instantáneo (Bypass)", "Acepta de inmediato ofertas élite de alto pago y ratio", t.instantUnicornEnabled) { DashPilotStateHolder.updateToggles(t.copy(instantUnicornEnabled = it)) } }
        item { ToggleRow("Filtro Shop & Deliver", "Filtra compras de supermercado por cantidad de artículos", t.shopAndDeliverFilterEnabled) { DashPilotStateHolder.updateToggles(t.copy(shopAndDeliverFilterEnabled = it)) } }
        item { ToggleRow("Modo Lluvia / Noche", "Aumenta mínimo de pago/ratio y bloquea apartamentos", t.rainNightModeEnabled) { DashPilotStateHolder.updateToggles(t.copy(rainNightModeEnabled = it)) } }
        item { ToggleRow("Modo Farming de AR", "Acepta entregas cortas para subir tu índice de aceptación", t.arFarmingModeEnabled) { DashPilotStateHolder.updateToggles(t.copy(arFarmingModeEnabled = it)) } }
        item { ToggleRow("Detector de Cuellos de Botella", "Rechaza órdenes con muchos min/milla o tráfico lento", t.bottleneckDetectorEnabled) { DashPilotStateHolder.updateToggles(t.copy(bottleneckDetectorEnabled = it)) } }
        item { ToggleRow("Escudo Racha AR", "Frena auto-rechazo si baja AR debajo de tu meta de nivel", t.arStreakShieldEnabled) { DashPilotStateHolder.updateToggles(t.copy(arStreakShieldEnabled = it)) } }
        item { ToggleRow("Rescate Retorno a Zona Segura", "Acepta órdenes rumbo a tu zona base con umbral flexible", t.homeReturnRescueEnabled) { DashPilotStateHolder.updateToggles(t.copy(homeReturnRescueEnabled = it)) } }
        item { ToggleRow("Detector de Hidden Tip", "Rescata órdenes cortas de tiendas de ticket alto", t.hiddenTipDetectorEnabled) { DashPilotStateHolder.updateToggles(t.copy(hiddenTipDetectorEnabled = it)) } }
        item { ToggleRow("Alerta Complejo Laberinto y Portones", "Avisa por voz y captura códigos de edificios/portones", t.mazeComplexAlertEnabled) { DashPilotStateHolder.updateToggles(t.copy(mazeComplexAlertEnabled = it)) } }
        item { ToggleRow("HUD Telemetría en Burbuja", "Muestra ganancia Este Dash y AR100 al expandir burbuja", t.bubbleHudTelemetryEnabled) { DashPilotStateHolder.updateToggles(t.copy(bubbleHudTelemetryEnabled = it)) } }
        item { ToggleRow("Plantillas Rápidas en Burbuja", "Habilita textos rápidos desde la burbuja", t.quickTemplatesEnabled) { DashPilotStateHolder.updateToggles(t.copy(quickTemplatesEnabled = it)) } }
        item { ToggleRow("Sincronización con DashIntelligence", "Envía cada decisión, ganancia y millas a DashIntelligence", t.dashIntelligenceSyncEnabled) { DashPilotStateHolder.updateToggles(t.copy(dashIntelligenceSyncEnabled = it)) } }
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
private fun PortonesTab(colors: ResolvedThemeColors, onCopyCode: (String) -> Unit) {
    val uiState by DashPilotStateHolder.state.collectAsState()
    var addressInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var notesInput by remember { mutableStateOf("") }
    var latInput by remember { mutableStateOf("") }
    var lngInput by remember { mutableStateOf("") }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Guardar Código de Portón, GPS (150m) y Lista Negra",
                        color = colors.primaryText,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = addressInput,
                        onValueChange = { addressInput = it },
                        label = { Text("Dirección o complejo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it },
                        label = { Text("Código (#1234, *4589, 4+ dígitos)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = latInput,
                            onValueChange = { latInput = it },
                            label = { Text("Latitud (opcional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = lngInput,
                            onValueChange = { lngInput = it },
                            label = { Text("Longitud (opcional)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Nota de entrega") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            DashPilotStateHolder.addManualGateRecord(
                                address = addressInput,
                                code = codeInput,
                                notes = notesInput,
                                lat = latInput.toDoubleOrNull(),
                                lng = lngInput.toDoubleOrNull()
                            )
                            addressInput = ""
                            codeInput = ""
                            notesInput = ""
                            latInput = ""
                            lngInput = ""
                        },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Guardar Portón", color = Color.White)
                    }
                }
            }
        }

        itemsIndexed(uiState.gateRecords, key = { _, item -> item.id }) { _, record ->
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(record.address, color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            text = "Código: ${record.gateCode}" + if (record.isBlacklisted) " • LISTA NEGRA" else "",
                            color = if (record.isBlacklisted) Color(0xFFDC2626) else colors.accent,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                        if (record.latitude != null && record.longitude != null) {
                            Text(
                                text = "GPS: ${"%.4f".format(record.latitude)}, ${"%.4f".format(record.longitude)}",
                                color = colors.secondaryText,
                                fontSize = 11.sp
                            )
                        }
                        if (record.notes.isNotBlank()) {
                            Text(record.notes, color = colors.secondaryText, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = { DashPilotStateHolder.toggleGateBlacklist(record.id) },
                        shape = RoundedCornerShape(colors.buttonCorner)
                    ) {
                        Text(if (record.isBlacklisted) "Quitar" else "Bloquear", color = colors.primaryText, fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = { onCopyCode(record.gateCode) },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        enabled = uiState.toggles.oneTapGateCopyEnabled
                    ) {
                        Text("Copiar", color = Color.White, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorialTab(colors: ResolvedThemeColors) {
    val context = LocalContext.current
    val uiState by DashPilotStateHolder.state.collectAsState()
    var filterMode by remember { mutableStateOf("TODAS") }

    val filteredEntries = remember(uiState.decisionHistory, filterMode) {
        when (filterMode) {
            "ACEPTADA" -> uiState.decisionHistory.filter { it.actionLabel == "ACEPTADA" }
            "RECHAZADA" -> uiState.decisionHistory.filter { it.actionLabel == "RECHAZADA" }
            else -> uiState.decisionHistory
        }
    }

    val acceptedEntries = uiState.decisionHistory.filter { it.actionLabel == "ACEPTADA" }
    val acceptedTotalPay = acceptedEntries.sumOf { it.payout ?: 0.0 }
    val acceptedTotalMins = acceptedEntries.sumOf { it.minutes ?: 0 }
    val avgHourly = if (acceptedTotalMins > 0) (acceptedTotalPay / acceptedTotalMins) * 60.0 else 0.0
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Control Diario Auto-Aceptar y Rechazar", color = colors.primaryText, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = { DashPilotStateHolder.resetDailyCounters() },
                                shape = RoundedCornerShape(colors.buttonCorner)
                            ) {
                                Text("Reset Día", color = colors.primaryText, fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = { DashPilotStateHolder.clearHistory() },
                                shape = RoundedCornerShape(colors.buttonCorner)
                            ) {
                                Text("Limpiar", color = colors.primaryText, fontSize = 11.sp)
                            }
                        }
                    }

                    Text(
                        text = "Auto-Aceptadas hoy: ${uiState.dailyAutoAcceptedCount} • Ganancia hoy: $${"%.2f".format(uiState.dailyAutoAcceptedEarnings)}",
                        color = Color(0xFF16A34A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Rechazadas hoy: ${uiState.dailyDeclinedCount} • Suma descartada hoy: $${"%.2f".format(uiState.dailyDeclinedMissedPayout)}",
                        color = Color(0xFFDC2626),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Histórico: ${uiState.decisionHistory.size} órdenes • Ritmo aceptadas: $${"%.1f".format(avgHourly)}/h • AR100: ${uiState.rolling100ArPercent}%",
                        color = colors.secondaryText,
                        fontSize = 12.sp
                    )

                    Button(
                        onClick = {
                            DashPilotStateHolder.generateCsvReport()
                            if (uiState.exportedCsvReport.isNotBlank()) {
                                DashPilotStateHolder.copyTextToClipboard(context, "DashPilotCSV", uiState.exportedCsvReport)
                            }
                        },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Generar y Copiar Reporte CSV", color = Color.White, fontSize = 12.sp)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TODAS" to "Todas", "ACEPTADA" to "Aceptadas", "RECHAZADA" to "Rechazadas").forEach { (mode, label) ->
                            Button(
                                onClick = { filterMode = mode },
                                shape = RoundedCornerShape(colors.buttonCorner),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (filterMode == mode) colors.accent else colors.secondaryCardBackground
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = label,
                                    color = if (filterMode == mode) Color.White else colors.primaryText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        itemsIndexed(filteredEntries, key = { _, item -> item.id }) { idx, entry ->
            val orderNumber = filteredEntries.size - idx
            val ratioText = if (entry.payout != null && entry.miles != null && entry.miles > 0.0) {
                "$${"%.2f".format(entry.payout / entry.miles)}/mi"
            } else {
                "--"
            }
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "#$orderNumber • ${entry.merchantName}",
                            color = colors.primaryText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = entry.actionLabel,
                            color = when (entry.actionLabel) {
                                "ACEPTADA", "CHAT ENVIADO", "EN CAMINO" -> Color(0xFF16A34A)
                                "PROTEGIDA AR" -> Color(0xFFD97706)
                                else -> Color(0xFFDC2626)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        text = "Hora: ${timeFormatter.format(Date(entry.timestampMillis))} • Pago: ${entry.payout?.let { "$${"%.2f".format(it)}" } ?: "--"} • ${entry.miles?.let { "${"%.1f".format(it)} mi" } ?: "--"} • ${entry.minutes ?: 0} min ($ratioText)",
                        color = colors.primaryText,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Motivo / Detalle: ${entry.reason}",
                        color = colors.secondaryText,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
