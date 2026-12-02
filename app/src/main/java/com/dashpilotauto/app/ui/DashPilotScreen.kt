package com.dashpilotauto.app.ui

import com.dashpilotauto.app.theme.DesignSystemThemeEngine

import com.dashpilotauto.app.voice.VoiceCommandEngine

import com.dashpilotauto.app.voice.AutomationDecisionMode

import com.dashpilotauto.app.update.UpdateAvailablePopupDialog

import com.dashpilotauto.app.BuildConfig
import androidx.compose.foundation.layout.navigationBarsPadding
import com.dashpilotauto.app.update.UpdateTabScreen
import com.dashpilotauto.app.update.NewUpdateAlertTag
import com.dashpilotauto.app.update.AppUpdateManager
import androidx.compose.runtime.LaunchedEffect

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
import androidx.compose.material.icons.filled.HelpOutline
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Surface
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
private fun ParameterHelpRow(
    formalName: String,
    helpText: String,
    colors: ResolvedThemeColors
) {
    var expandedHelp by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formalName,
                color = colors.primaryText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { expandedHelp = !expandedHelp },
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.HelpOutline,
                    contentDescription = "Explicación de $formalName",
                    tint = colors.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        if (expandedHelp) {
            Text(
                text = helpText,
                color = colors.secondaryText,
                fontSize = 11.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.secondaryCardBackground)
                    .padding(8.dp)
            )
        }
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
    var autoOpenedForUpdate by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(uiState.openChangelogOnLaunch) {
        if (uiState.openChangelogOnLaunch && !autoOpenedForUpdate) {
            selectedTab = 8
            autoOpenedForUpdate = true
        }
    }
    val availableUpdate by AppUpdateManager.availableUpdate.collectAsState()
    val pendingUpdateTab by AppUpdateManager.pendingOpenUpdateTab.collectAsState()
    var activeHelpTopic by remember { mutableStateOf<String?>(null) }
    var leftSidebarOpen by remember { mutableStateOf(false) }
    var bubbleToggledVisible by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { TabVisibilityManager.init(context) }
    val hiddenTabsSet by TabVisibilityManager.hiddenTabs.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) { DesignSystemThemeEngine.init(context); VoiceCommandEngine.init(context) }
    val designTokens = DesignSystemThemeEngine.rememberTokens()
    val tabs = listOf(
        "Inicio",
        "Simulador DD",
        "Filtros y AR",
        "Textos Rápidos",
        "Acciones y Toggles",
        "Temas y Colores",
        "Portones",
        "Historial",
        
        "Diario",
        "Notificación en Vivo",
        "Actualización",
        "Permisos",
        "Comando de Voz",
        "Contacto"
    )

    androidx.compose.runtime.LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("dashpilot_changelog_prefs", android.content.Context.MODE_PRIVATE)
        val lastSeenBuild = prefs.getInt("last_seen_build", -1)
        if (lastSeenBuild != BuildConfig.VERSION_CODE) {
            prefs.edit().putInt("last_seen_build", BuildConfig.VERSION_CODE).apply()
            val clIdx = tabs.indexOfFirst { it.equals("", ignoreCase = true) }
            if (clIdx >= 0) selectedTab = clIdx
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        DashPilotBrandHeader(
            versionLabel = "v${BuildConfig.VERSION_NAME.removePrefix("v")} (Build ${BuildConfig.VERSION_CODE})",
            colors = colors,
            styleLabel = uiState.theme.designStyle.label
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF1C1C1E),
                modifier = Modifier.clickable { leftSidebarOpen = true }
            ) {
                Text(
                    text = "☰ Menú",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp)
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                Ios27DropdownTabSelector(
                tabs = tabs,
                selectedIndex = selectedTab,
                onSelectTab = { selectedTab = it },
                hasUpdateBadge = availableUpdate != null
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
            8 -> DriverJournalTabScreen()
            9 -> LiveNotificationTabScreen()
            10 -> UpdateTabScreen()
            11 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })
            12 -> {
                val (voicePaused, setVoicePaused) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                VoiceCommandTabScreen(isPaused = voicePaused, onTogglePause = { setVoicePaused(!voicePaused) })
            }
            13 -> ContactTabScreen()
        }
    }

    HelpExampleDialog(title = activeHelpTopic, onDismiss = { activeHelpTopic = null })

    UpdateAvailablePopupDialog()

    Ios27LeftSidebarDrawer(
        visible = leftSidebarOpen,
        tabs = tabs,
        selectedIndex = selectedTab,
        onSelectTab = { selectedTab = it },
        onDismiss = { leftSidebarOpen = false },
        hasUpdateBadge = availableUpdate != null
    )
}
}

@Composable
private fun FiltrosYArTab(colors: ResolvedThemeColors) {
    SeparateMilesTimeFilterTogglesCard()



    val uiState by DashPilotStateHolder.state.collectAsState()
    val profile = uiState.activeProfile

    var minPayEnabled by remember(profile) { mutableStateOf(profile.minPayoutEnabled) }
    var minPayText by remember(profile) { mutableStateOf(profile.minPayoutDollars.toString()) }
    var stackPayEnabled by remember(profile) { mutableStateOf(profile.stackMinPayoutEnabled) }
    var stackPayText by remember(profile) { mutableStateOf(profile.minDollarsForStackedOrders.toString()) }
    var minRatioEnabled by remember(profile) { mutableStateOf(profile.minDollarsPerMileEnabled) }
    var minRatioText by remember(profile) { mutableStateOf(profile.minDollarsPerMile.toString()) }
    var minHourlyEnabled by remember(profile) { mutableStateOf(profile.minDollarsPerHourEnabled) }
    var minHourlyText by remember(profile) { mutableStateOf(profile.minDollarsPerHour.toString()) }
    var milesRangeEnabled by remember(profile) { mutableStateOf(profile.milesRangeEnabled) }
    var minMilesText by remember(profile) { mutableStateOf(profile.minMiles.toString()) }
    var maxMilesText by remember(profile) { mutableStateOf(profile.maxMiles.toString()) }
    var minsRangeEnabled by remember(profile) { mutableStateOf(profile.minutesRangeEnabled) }
    var minMinsText by remember(profile) { mutableStateOf(profile.minMinutes.toString()) }
    var maxMinsText by remember(profile) { mutableStateOf(profile.maxMinutes.toString()) }
    var maxStopsEnabled by remember(profile) { mutableStateOf(profile.maxStopsEnabled) }
    var maxStopsText by remember(profile) { mutableStateOf(profile.maxStops.toString()) }
    var maxMinPerMileText by remember(profile) { mutableStateOf(profile.maxMinutesPerMile.toString()) }
    var rescuePayText by remember(profile) { mutableStateOf(profile.highValueRescueMinPayout.toString()) }
    var rescueRatioText by remember(profile) { mutableStateOf(profile.highValueRescueMinDollarsPerMile.toString()) }
    var rescueHourlyText by remember(profile) { mutableStateOf(profile.highValueRescueMinDollarsPerHour.toString()) }
    var minTipText by remember(profile) { mutableStateOf(profile.minEstimatedTipDollars.toString()) }
    var maxShopItemsText by remember(profile) { mutableStateOf(profile.maxShopItems.toString()) }
    var unicornPayText by remember(profile) { mutableStateOf(profile.unicornMinPayout.toString()) }
    var unicornRatioText by remember(profile) { mutableStateOf(profile.unicornMinDollarsPerMile.toString()) }
    var arFloorText by remember(profile) { mutableStateOf(profile.arFloorPercent.toString()) }
    var arTargetText by remember(profile) { mutableStateOf(profile.arTargetLevelPercent.toString()) }
    var arTriggerText by remember(profile) { mutableStateOf(profile.arFarmingTriggerBelowPercent.toString()) }
    var arStopText by remember(profile) { mutableStateOf(profile.arFarmingStopAtPercent.toString()) }
    var consecDeclinesText by remember(profile) { mutableStateOf(profile.consecutiveDeclinesToPauseStore.toString()) }
    var gateRadiusText by remember(profile) { mutableStateOf(profile.gateRadiusMeters.toString()) }
    var routesApiKeyText by remember(profile) { mutableStateOf(profile.googleRoutesApiKey) }
    var safeZoneText by remember(profile) { mutableStateOf(profile.safeHomeZoneKeyword) }
    var homeRatioText by remember(profile) { mutableStateOf(profile.homeReturnMinDollarsPerMile.toString()) }
    var blockedZonesText by remember(profile) { mutableStateOf(profile.blockedMerchantsOrZones) }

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
            Button(
                onClick = { DashPilotStateHolder.autocorrectActiveProfile() },
                shape = RoundedCornerShape(colors.buttonCorner),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Autocorrector / Autoconfigurar Parámetros Sugeridos",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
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
                        text = "Parámetros de Rentabilidad y Índice de Aceptación (AR)",
                        color = colors.primaryText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )

                    ParameterHelpRow(
                        formalName = "Compensación Mínima por Oferta (USD)",
                        helpText = "Función: Establece el pago bruto mínimo requerido para aceptar una oferta. Finalidad: Evitar órdenes de bajo valor que no compensan el tiempo de recogida y entrega.",
                        colors = colors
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

                    ParameterHelpRow(
                        formalName = "Compensación Mínima en Órdenes Múltiples / Stacks",
                        helpText = "Función: Exige un pago mínimo mayor cuando la oferta incluye dos o más entregas agrupadas. Finalidad: Evitar stacks donde un pedido rentable arrastra uno de baja paga.",
                        colors = colors
                    )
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

                    ParameterHelpRow(
                        formalName = "Rendimiento Mínimo por Milla y por Hora",
                        helpText = "Función: Evalúa la relación entre pago, distancia en millas y tiempo estimado por hora. Finalidad: Asegurar que cada oferta aporte margen real a tu jornada.",
                        colors = colors
                    )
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

                    ParameterHelpRow(
                        formalName = "Límites Operativos de Distancia (Millas)",
                        helpText = "Función: Define el rango mínimo y máximo de millas aceptables por oferta. Finalidad: Evitar trayectos excesivamente largos fuera de tu zona o demasiado cortos sin margen.",
                        colors = colors
                    )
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

                    ParameterHelpRow(
                        formalName = "Límites Operativos de Tiempo (Minutos)",
                        helpText = "Función: Filtra ofertas según la duración estimada mínima y máxima. Finalidad: Proteger tu ritmo de entregas en horas pico y evitar esperas prolongadas.",
                        colors = colors
                    )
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

                    ParameterHelpRow(
                        formalName = "Máximo de Paradas",
                        helpText = "Función: Limita la cantidad máxima de entregas en una misma oferta. Finalidad: Evitar rutas con demasiadas paradas.",
                        colors = colors
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(checked = maxStopsEnabled, onCheckedChange = { maxStopsEnabled = it })
                        OutlinedTextField(
                            value = maxStopsText,
                            onValueChange = { maxStopsText = it },
                            label = { Text("Paradas máx") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    ParameterHelpRow(
                        formalName = "Regla Cuello de Botella (Máx min/mi)",
                        helpText = "Función: Activa o desactiva el rechazo por minutos altos por milla. Finalidad: Si lo desactivas, no rechazará órdenes rentables como $18.47 por 5.0 mi en 34 min (6.8 min/mi).",
                        colors = colors
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Switch(
                            checked = uiState.toggles.bottleneckMaxMinPerMileEnabled,
                            onCheckedChange = {
                                DashPilotStateHolder.updateToggles(
                                    uiState.toggles.copy(bottleneckMaxMinPerMileEnabled = it)
                                )
                            }
                        )
                        OutlinedTextField(
                            value = maxMinPerMileText,
                            onValueChange = { maxMinPerMileText = it },
                            label = { Text("Máx min/mi") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    ParameterHelpRow(
                        formalName = "Rescate de Órdenes Rentables (Pago, $/mi y $/h)",
                        helpText = "Función: Acepta automáticamente ofertas que superan el pago, $/milla y $/hora configurados aunque tarden varios minutos. Finalidad: No perder órdenes muy buenas por ritmo lento.",
                        colors = colors
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = rescuePayText,
                            onValueChange = { rescuePayText = it },
                            label = { Text("Pago ($)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rescueRatioText,
                            onValueChange = { rescueRatioText = it },
                            label = { Text("Mín $/mi", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rescueHourlyText,
                            onValueChange = { rescueHourlyText = it },
                            label = { Text("Mín $/h", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ParameterHelpRow(
                        formalName = "Protección y Recuperación de Índice de Aceptación (AR)",
                        helpText = "Función: Define el piso y meta de AR, más los umbrales para activar o detener el modo de recuperación de AR. Finalidad: Evitar caer por debajo de tu nivel deseado al rechazar.",
                        colors = colors
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = arFloorText,
                            onValueChange = { arFloorText = it },
                            label = { Text("Piso AR (%)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = arTargetText,
                            onValueChange = { arTargetText = it },
                            label = { Text("Meta AR (%)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = arTriggerText,
                            onValueChange = { arTriggerText = it },
                            label = { Text("Activar AR < %") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = arStopText,
                            onValueChange = { arStopText = it },
                            label = { Text("Detener AR >= %") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ParameterHelpRow(
                        formalName = "Rechazos Consecutivos por Comercio y Radio GPS de Portón",
                        helpText = "Función: Configura tras cuántos rechazos seguidos se marca pausa en la tienda y el radio en metros para alertar códigos de portón. Finalidad: Agilizar decisiones y accesos en complejos.",
                        colors = colors
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = consecDeclinesText,
                            onValueChange = { consecDeclinesText = it },
                            label = { Text("Rechazos pausa") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = gateRadiusText,
                            onValueChange = { gateRadiusText = it },
                            label = { Text("Radio portón (m)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ParameterHelpRow(
                        formalName = "Propina Mínima Estimada y Máximo de Artículos en Compras",
                        helpText = "Función: Filtra órdenes con propina estimada baja o compras de supermercado/conveniencia con demasiados artículos. Finalidad: Evitar desgaste en pedidos de bajo retorno.",
                        colors = colors
                    )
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

                    ParameterHelpRow(
                        formalName = "Umbral de Ofertas Élite / Alta Rentabilidad",
                        helpText = "Función: Define el pago y rendimiento por milla para priorizar ofertas sobresalientes. Finalidad: Capturar con rapidez órdenes muy rentables sin perderlas por demora.",
                        colors = colors
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = unicornPayText,
                            onValueChange = { unicornPayText = it },
                            label = { Text("Pago Élite ($)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unicornRatioText,
                            onValueChange = { unicornRatioText = it },
                            label = { Text("Ratio Élite $/mi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = routesApiKeyText,
                        onValueChange = { routesApiKeyText = it },
                        label = { Text("Clave Google Routes API (Tráfico en vivo)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = safeZoneText,
                            onValueChange = { safeZoneText = it },
                            label = { Text("Zona Base / Segura") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = homeRatioText,
                            onValueChange = { homeRatioText = it },
                            label = { Text("Retorno $/mi") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = blockedZonesText,
                        onValueChange = { blockedZonesText = it },
                        label = { Text("Comercios o zonas restringidas (separados por coma)") },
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
                                    arFloorPercent = (arFloorText.toIntOrNull() ?: profile.arFloorPercent).coerceIn(0, 100),
                                    arTargetLevelPercent = (arTargetText.toIntOrNull() ?: profile.arTargetLevelPercent).coerceIn(0, 100),
                                    arFarmingTriggerBelowPercent = (arTriggerText.toIntOrNull() ?: profile.arFarmingTriggerBelowPercent).coerceIn(0, 100),
                                    arFarmingStopAtPercent = (arStopText.toIntOrNull() ?: profile.arFarmingStopAtPercent).coerceIn(0, 100),
                                    consecutiveDeclinesToPauseStore = (consecDeclinesText.toIntOrNull() ?: profile.consecutiveDeclinesToPauseStore).coerceAtLeast(1),
                                    gateRadiusMeters = (gateRadiusText.toDoubleOrNull() ?: profile.gateRadiusMeters).coerceAtLeast(15.0),
                                    googleRoutesApiKey = routesApiKeyText.trim(),
                                    maxMinutesPerMile = maxMinPerMileText.toDoubleOrNull() ?: profile.maxMinutesPerMile,
                                    highValueRescueMinPayout = rescuePayText.toDoubleOrNull() ?: profile.highValueRescueMinPayout,
                                    highValueRescueMinDollarsPerMile = rescueRatioText.toDoubleOrNull() ?: profile.highValueRescueMinDollarsPerMile,
                                    highValueRescueMinDollarsPerHour = rescueHourlyText.toDoubleOrNull() ?: profile.highValueRescueMinDollarsPerHour,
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
                        Text("Guardar Configuración de Filtros y AR", color = Color.White)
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
    fun FormalToggleCard(
        formalTitle: String,
        helpExplanation: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ) {
        var showHelp by remember { mutableStateOf(false) }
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
                    Text(
                        text = formalTitle,
                        color = colors.primaryText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { showHelp = !showHelp },
                        modifier = Modifier.size(30.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HelpOutline,
                            contentDescription = "Explicación de $formalTitle",
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    androidx.compose.material3.Switch(
                        checked = checked,
                        onCheckedChange = onToggle,
                        colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = colors.accent,
                            uncheckedThumbColor = colors.secondaryText,
                            uncheckedTrackColor = colors.secondaryCardBackground
                        )
                    )
                }
                if (showHelp) {
                    Text(
                        text = helpExplanation,
                        color = colors.secondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.secondaryCardBackground)
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            FormalToggleCard(
                formalTitle = "Ejecución Automática de Aceptación",
                helpExplanation = "Función: Pulsa automáticamente el botón de aceptar cuando la oferta supera los filtros activos. Finalidad: Asegurar ofertas rentables con respuesta inmediata.",
                checked = t.autoAcceptEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(autoAcceptEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Rechazo Automatizado en Dos Etapas",
                helpExplanation = "Función: Ejecuta el rechazo inicial y confirma la acción respetando la proyección del índice de aceptación. Finalidad: Descartar ofertas no rentables sin intervención manual.",
                checked = t.autoDeclineEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(autoDeclineEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Bloqueo de Doble Lectura para Estabilidad",
                helpExplanation = "Función: Verifica que los datos de la oferta permanezcan consistentes antes de tocar. Finalidad: Evitar lecturas incompletas o toques durante animaciones de pantalla.",
                checked = t.doubleReadLockEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(doubleReadLockEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Guardia de Prevención de Pulsaciones Erróneas",
                helpExplanation = "Función: Valida dimensiones, estado habilitado y márgenes de seguridad de pantalla antes de disparar un gesto. Finalidad: Impedir toques accidentales fuera de objetivo.",
                checked = t.antiMisTapGuardEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(antiMisTapGuardEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Márgenes Seguros Superior e Inferior",
                helpExplanation = "Función: Impide gestos automáticos en las franjas superior e inferior configuradas de la pantalla. Finalidad: Evitar interferir con la barra de estado o controles del sistema.",
                checked = t.safeTapBoundsEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(safeTapBoundsEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Despacho Acelerado por Proximidad de Vencimiento",
                helpExplanation = "Función: Acelera la evaluación cuando quedan pocos segundos en el temporizador de la oferta. Finalidad: No perder una oferta válida por esperar el retardo estándar.",
                checked = t.urgencyFastTrackEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(urgencyFastTrackEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Pausa por Llamada Telefónica, Escritura o Pantalla Dividida",
                helpExplanation = "Función: Suspende los gestos automáticos si hay llamada activa, foco de escritura manual o multi-ventana. Finalidad: Priorizar tu control directo en momentos sensibles.",
                checked = t.smartCallKeyboardPauseEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(smartCallKeyboardPauseEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Cálculo de Millas Muertas de Retorno",
                helpExplanation = "Función: Suma distancia de regreso estimada al calcular el rendimiento neto por milla. Finalidad: Evitar ofertas que obligan a recorrer millas sin paga de vuelta.",
                checked = t.deadheadReturnEngineEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(deadheadReturnEngineEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Ajuste por Tiempo de Espera en Comercios Lentos",
                helpExplanation = "Función: Añade minutos extra estimados al analizar comercios configurados como lentos. Finalidad: Reflejar un cálculo más realista de dólares por hora.",
                checked = t.merchantWaitPenaltyEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(merchantWaitPenaltyEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Auditoría de Rentabilidad por Parada en Stacks",
                helpExplanation = "Función: Exige un incremento de pago proporcional a la cantidad de paradas en órdenes múltiples. Finalidad: Evitar stacks de baja remuneración por entrega.",
                checked = t.perStopAuditorEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(perStopAuditorEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Estimación de Ganancia Neta con Costo por Milla",
                helpExplanation = "Función: Descuenta el costo operativo configurado por milla recorrida sobre las aceptaciones. Finalidad: Mostrar una referencia más fiel de ganancia neta.",
                checked = t.vehicleCostDeductionEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(vehicleCostDeductionEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Captura y Copia Automática de Códigos de Acceso",
                helpExplanation = "Función: Detecta, guarda y copia códigos de portón, edificios o apartamentos encontrados en pantalla. Finalidad: Facilitar el ingreso en complejos sin digitar manualmente.",
                checked = t.autoGateCaptureEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(autoGateCaptureEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Alerta de Proximidad GPS a Complejos y Portones",
                helpExplanation = "Función: Avisa por voz y copia el código al entrar dentro del radio GPS configurado. Finalidad: Tener el código listo al llegar al portón.",
                checked = t.gpsGateRadiusAlertEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(gpsGateRadiusAlertEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Mensaje Automático al Llegar a la Tienda",
                helpExplanation = "Función: Detecta la pantalla de recogida y prepara/envía el mensaje de llegada con saludo de bendiciones y solicitud de calificación. Finalidad: Mantener informados a los clientes de forma cordial.",
                checked = t.autoStoreArrivalMessageEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(autoStoreArrivalMessageEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Segundo Mensaje Automático al Iniciar el Camino",
                helpExplanation = "Función: Envía un aviso corto al pasar de la recogida en tienda hacia la ruta de entrega. Finalidad: Comunicar el avance del pedido sin escribir manualmente.",
                checked = t.autoOnTheWayMessageEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(autoOnTheWayMessageEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Recordatorio Vocal de Bebidas y Artículos Faltantes",
                helpExplanation = "Función: Alerta en la pantalla de recogida cuando hay bebidas o avisos de artículos faltantes. Finalidad: Reducir olvidos antes de iniciar el retiro.",
                checked = t.pickupDrinkReminderEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(pickupDrinkReminderEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Apertura Automática al Recibir Notificación de Entrega",
                helpExplanation = "Función: Trae la aplicación de reparto al frente al detectar notificación de nueva entrega. Finalidad: Reaccionar a tiempo incluso estando en otra pantalla o en silencio.",
                checked = t.autoOpenDoorDashOnNotificationEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(autoOpenDoorDashOnNotificationEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Escudo de Propina Mínima Estimada",
                helpExplanation = "Función: Rechaza ofertas cuya propina estimada queda por debajo del umbral configurado. Finalidad: Evitar entregas sin propina o con margen insuficiente.",
                checked = t.noTipShieldEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(noTipShieldEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Priorización Inmediata de Ofertas Élite",
                helpExplanation = "Función: Acepta de inmediato ofertas que superan el pago y ratio élite configurados. Finalidad: Asegurar pedidos destacados antes de que venzan.",
                checked = t.instantUnicornEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(instantUnicornEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Detector de Propina Oculta Probable",
                helpExplanation = "Función: Identifica ofertas cortas en comercios con historial o perfil de propina superior. Finalidad: No descartar órdenes que suelen mejorar al completar.",
                checked = t.hiddenTipDetectorEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(hiddenTipDetectorEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Escudo Protector de Racha de Aceptación (AR)",
                helpExplanation = "Función: Frena el auto-rechazo cuando proyecta que el AR caería debajo de tu meta o piso. Finalidad: Cuidar tu nivel y beneficios asociados al índice de aceptación.",
                checked = t.arStreakShieldEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(arStreakShieldEnabled = it)) }
            )
        }
        item {
            FormalToggleCard(
                formalTitle = "Sincronización con DashIntelligence",
                helpExplanation = "Función: Transmite decisiones y métricas hacia la aplicación compañera DashIntelligence. Finalidad: Centralizar el análisis histórico y reportes de rendimiento.",
                checked = t.dashIntelligenceSyncEnabled,
                onToggle = { DashPilotStateHolder.updateToggles(t.copy(dashIntelligenceSyncEnabled = it)) }
            )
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
    val (bhRunning, setBhRunning) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    BatchHunterHomeStructureSection(
        isRunning = bhRunning,
        onToggleRunning = { setBhRunning(!bhRunning) },
        onOpenPermissionsTab = {}
    )

    var bubbleToggledVisible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val context = LocalContext.current
    val uiState by DashPilotStateHolder.state.collectAsState()
    val isActiveNow = !DashPilotStateHolder.isGestureSafetyPaused()

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        LiveRouteStatusHeroCard(
            accessibilityEnabled = true,
            bubbleActive = true,
            lastVerdictSummary = com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.offerSummary + " — " + com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.decisionReason
        )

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
                        text = "Hoy Auto-Aceptadas: ${uiState.dailyAutoAcceptedCount} ($${"%.2f".format(uiState.dailyAutoAcceptedEarnings)}) • Neto est.: $${"%.2f".format(uiState.estimatedDailyNetProfit)} • Rechazadas: ${uiState.dailyDeclinedCount}",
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
            if (false) { Card(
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
            } }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (false) { Button(
                    /* visible solo si falta permiso */ onClick = onOpenAccessibilitySettings,
                    shape = RoundedCornerShape(colors.buttonCorner),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Accesibilidad", color = Color.White, fontSize = 11.sp)
                } }
                if (false) { Button(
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
                } }
                Button(
                    onClick = {
                            if (!bubbleToggledVisible) {
                                bubbleToggledVisible = true
                                onRequestOverlayAndStartBubble()
                            } else {
                                bubbleToggledVisible = false
                                try {
                                    val hideIntent = android.content.Intent("com.dashpilotauto.app.ACTION_TOGGLE_BUBBLE").apply {
                                        setPackage(context.packageName)
                                        putExtra("visible", false)
                                    }
                                    context.sendBroadcast(hideIntent)
                                } catch (_: Exception) {}
                            }
                        },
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
    val (simOrderActive, setSimOrderActive) = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    ConnectedSimulatorVoiceAndTimerCard(
        hasSimulatedOrder = simOrderActive,
        onAcceptSimulatedOrder = { setSimOrderActive(false) },
        onRejectSimulatedOrder = { setSimOrderActive(false) }
    )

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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Automatización en Simulación",
                                color = colors.primaryText,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                            Switch(
                                checked = uiState.simulationAutomationEnabled,
                                onCheckedChange = { DashPilotStateHolder.setSimulationAutomationEnabled(it) }
                            )
                        }
                        Text("Escenario y Parámetros Avanzados de Simulación", color = colors.secondaryText, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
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

                        DoorDashRealisticMapCanvas(
                            zoneTitle = offer?.mapZoneTitle ?: "Plano / Richardson / Lakewood",
                            surgeLabel = offer?.mapSurgeLabel ?: "Esperando orden en mapa",
                            isDeclineModal = false,
                            onDeclineClick = { DashPilotStateHolder.triggerNextSimulatedOffer() }
                        )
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
    DesignSystemSelectorCard()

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
                modifier = Modifier.border(1.dp, colors.accent.copy(alpha = 0.45f), RoundedCornerShape(colors.cardCorner))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Widgets de Pantalla (Total y Listado de Aceptadas)",
                        color = colors.primaryText,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Elige tema tipo iPhone o Samsung One UI 9 para el widget de escritorio con monto total y órdenes aceptadas.",
                        color = colors.secondaryText,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UiDesignStyle.entries.forEach { wStyle ->
                            val activeW = theme.widgetDesignStyle == wStyle
                            Button(
                                onClick = {
                                    DashPilotStateHolder.updateTheme(theme.copy(widgetDesignStyle = wStyle))
                                    DashPilotStateHolder.refreshWidgetsNow()
                                },
                                shape = RoundedCornerShape(colors.buttonCorner),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (activeW) colors.accent else colors.secondaryCardBackground
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = "Widget ${wStyle.label}",
                                    color = if (activeW) Color.White else colors.primaryText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Mostrar listado de órdenes aceptadas", color = colors.primaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = theme.widgetShowList,
                            onCheckedChange = {
                                DashPilotStateHolder.updateTheme(theme.copy(widgetShowList = it))
                                DashPilotStateHolder.refreshWidgetsNow()
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Modo compacto (3 vs 5 órdenes en widget)", color = colors.primaryText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = theme.widgetCompactMode,
                            onCheckedChange = {
                                DashPilotStateHolder.updateTheme(theme.copy(widgetCompactMode = it))
                                DashPilotStateHolder.refreshWidgetsNow()
                            }
                        )
                    }
                    Button(
                        onClick = { DashPilotStateHolder.refreshWidgetsNow() },
                        shape = RoundedCornerShape(colors.buttonCorner),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Sincronizar / Actualizar Widget Ahora", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    Spacer(modifier = Modifier.height(6.dp))
                    GateEditDeleteActionsRow(
                        selected = false,
                        onToggleSelect = {},
                        onEditClick = { ctx ->
                            GateCrudManager.editGate(ctx, 0, "", "", "", "", "")
                        },
                        onDeleteClick = { ctx ->
                            GateCrudManager.deleteGate(ctx, 0)
                        }
                    )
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
                        text = "Auto-Aceptadas hoy: ${uiState.dailyAutoAcceptedCount} • Bruto hoy: $${"%.2f".format(uiState.dailyAutoAcceptedEarnings)} • Neto est.: $${"%.2f".format(uiState.estimatedDailyNetProfit)}",
                        color = Color(0xFF16A34A),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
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

@Composable
private fun ChangeLogTab(
    colors: ResolvedThemeColors,
    onGoToInicio: () -> Unit
) {
    val uiState by DashPilotStateHolder.state.collectAsState()
    val entries = uiState.changelogEntries
    val latest = entries.firstOrNull()
    val previous = entries.drop(1)

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (latest != null) {
            item {
                Card(
                    shape = RoundedCornerShape(colors.cardCorner),
                    colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                    modifier = Modifier.border(1.25.dp, colors.accent, RoundedCornerShape(colors.cardCorner))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "",
//                                 text = "NUEVA ACTUALIZACIÓN • ${latest.versionName}",
                                color = colors.accent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Build ${latest.versionCode}",
                                color = colors.secondaryText,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = latest.title,
                            color = colors.primaryText,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        latest.highlights.forEach { point ->
                            Text(
                                text = "• $point",
                                color = colors.primaryText,
                                fontSize = 12.sp
                            )
                        }
                        Button(
                            onClick = onGoToInicio,
                            shape = RoundedCornerShape(colors.buttonCorner),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Entendido • Ir a Inicio",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "",
//                 text = "Historial de Actualizaciones Anteriores",
                color = colors.primaryText,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        itemsIndexed(previous, key = { _, item -> "${item.versionName}_${item.versionCode}" }) { _, ver ->
            Card(
                shape = RoundedCornerShape(colors.cardCorner),
                colors = CardDefaults.cardColors(containerColor = colors.cardBackground),
                modifier = Modifier.border(0.75.dp, colors.borderColor, RoundedCornerShape(colors.cardCorner))
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${ver.versionName} (Build ${ver.versionCode})",
                            color = colors.accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    Text(
                        text = ver.title,
                        color = colors.primaryText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    ver.highlights.forEach { h ->
                        Text(
                            text = "• $h",
                            color = colors.secondaryText,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}
