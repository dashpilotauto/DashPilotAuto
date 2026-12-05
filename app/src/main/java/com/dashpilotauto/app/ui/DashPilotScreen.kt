package com.dashpilotauto.app.ui
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ListAlt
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.util.ApkReleaseInfo
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.data.OrderHistoryRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AppMenuTab(
    val title: String,
    val shortLabel: String,
    val icon: ImageVector
) {
    INICIO("Inicio", "Inicio", Icons.Rounded.Home),
    FILTROS_AR("Filtros y AR", "Filtros", Icons.Rounded.Tune),
    MENSAJES("Mensajes", "Mensajes", Icons.Rounded.ChatBubble),
    HISTORIAL("Historial", "Historial", Icons.Rounded.History),
    USUARIOS("Usuarios", "Usuarios", Icons.Rounded.People),
    BURBUJA("Burbuja", "Burbuja", Icons.Rounded.BubbleChart),
    PAQUETES("Paquetes", "Paquetes", Icons.Rounded.Apps),
    TEMAS("Temas", "Temas", Icons.Rounded.Palette),
    SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed)
}

private enum class HistoryFilterMode(val label: String) {
    TODAS("Todas"),
    ACEPTADAS("Aceptadas"),
    RECHAZADAS("Rechazadas")
}

@Composable
private fun Editable3x3MenuGrid(
    theme: AppThemeStyle,
    selectedTab: AppMenuTab,
    onSelectTab: (AppMenuTab) -> Unit
) {
    val context = LocalContext.current
    var tiles by remember { mutableStateOf(DashPilotAdvancedStore.getCustomGridTiles(context)) }
    var editingGrid by remember { mutableStateOf(false) }
    var newTileName by remember { mutableStateOf("") }
    var newTileTab by remember { mutableStateOf("UPDATES") }
    var newTileIcon by remember { mutableStateOf("update") }

    fun resolveTab(key: String): AppMenuTab {
        val all = enumValues<AppMenuTab>()
        val k = key.trim().uppercase()
        all.firstOrNull { it.name.equals(k, ignoreCase = true) }?.let { return it }
        val aliases = when (k) {
            "UPDATES" -> listOf("UPDATES", "UPDATE", "AJUSTES", "SETTINGS")
            "BURBUJA" -> listOf("BURBUJA", "BUBBLE", "FILTROS", "FILTERS")
            "FILTROS" -> listOf("FILTROS", "FILTERS", "INICIO", "HOME")
            "MENSAJES" -> listOf("MENSAJES", "MESSAGES", "CHAT")
            "HISTORIAL" -> listOf("HISTORIAL", "HISTORY", "CAJA")
            "AJUSTES" -> listOf("AJUSTES", "SETTINGS", "UPDATES")
            else -> listOf(k)
        }
        for (alias in aliases) {
            val hit = all.firstOrNull { it.name.equals(alias, ignoreCase = true) }
            if (hit != null) return hit
        }
        return all.first()
    }

    fun resolveIcon(key: String) = when (key.lowercase()) {
        "update" -> Icons.Rounded.SystemUpdate
        "bubble" -> Icons.Rounded.BubbleChart
        "msg" -> Icons.Rounded.Chat
        "history" -> Icons.Rounded.History
        "settings" -> Icons.Rounded.Settings
        "speed" -> Icons.Rounded.Bolt
        "pin" -> Icons.Rounded.Key
        else -> Icons.Rounded.Tune
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Menú 3x3 (Incluye Updates)", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
            TextButton(
                onClick = { editingGrid = !editingGrid },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp), tint = theme.primaryAccent)
                Spacer(Modifier.width(4.dp))
                Text(if (editingGrid) "Listo" else "Ajustar / Agregar cuadro", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        tiles.chunked(3).forEach { rowTiles ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (col in 0 until 3) {
                    val tile = rowTiles.getOrNull(col)
                    if (tile != null) {
                        val target = resolveTab(tile.tabKey)
                        val active = selectedTab == target
                        Surface(
                            color = if (active) theme.primaryAccent else theme.cardSurface,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, if (active) theme.secondaryAccent else theme.borderColor, RoundedCornerShape(14.dp))
                                .clickable { onSelectTab(target) }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(resolveIcon(tile.iconKey), contentDescription = tile.label, tint = Color.White, modifier = Modifier.size(20.dp))
                                Text(tile.label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (editingGrid) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Agregar o ajustar cuadro en 3x3", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = newTileName,
                        onValueChange = { newTileName = it },
                        label = { Text("Nombre del cuadro (ej. Updates)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("UPDATES" to "Updates", "BURBUJA" to "Burbuja", "FILTROS" to "Filtros", "HISTORIAL" to "Caja").forEach { (k, lbl) ->
                            Button(
                                onClick = { newTileTab = k },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (newTileTab == k) theme.primaryAccent else theme.elevatedSurface)
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("update" to "Ícono Update", "bubble" to "Ícono Burbuja", "speed" to "Ícono Sniper", "pin" to "Ícono PIN").forEach { (ic, lbl) ->
                            Button(
                                onClick = { newTileIcon = ic },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (newTileIcon == ic) Color(0xFF16A34A) else theme.elevatedSurface)
                            ) { Text(lbl, fontSize = 9.sp, color = Color.White) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val title = newTileName.trim().ifBlank { "Updates" }
                                val added = DashPilotAdvancedStore.CustomGridTile(
                                    id = "tile_${System.currentTimeMillis()}",
                                    label = title,
                                    tabKey = newTileTab,
                                    iconKey = newTileIcon
                                )
                                val updated = tiles + added
                                tiles = updated
                                DashPilotAdvancedStore.saveCustomGridTiles(context, updated)
                                newTileName = ""
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                        ) { Text("Agregar / Reemplazar", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }

                        OutlinedButton(
                            onClick = {
                                DashPilotAdvancedStore.saveCustomGridTiles(context, emptyList())
                                tiles = DashPilotAdvancedStore.getCustomGridTiles(context)
                            }
                        ) { Text("Restaurar 3x3", fontSize = 11.sp, color = theme.textSecondary) }
                    }
                }
            }
        }
    }
}

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onToggleBubbleService: (Boolean) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppPrefs.init(context)
    }

    // null = menú principal en cuadrícula 3x3; no null = vista completa de la pestaña elegida
    var activeTab by remember { mutableStateOf<AppMenuTab?>(null) }
    var historyMode by remember { mutableStateOf(HistoryFilterMode.TODAS) }

    val bubbleEnabled by AppPrefs.bubbleEnabledFlow.collectAsState()
    val botPaused by AppPrefs.botPausedFlow.collectAsState()
    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val savedSnapshots by AppPrefs.savedBubbleSnapshots.collectAsState()
    val historyList by AppPrefs.historyRecords.collectAsState()
    val theme by AppPrefs.themeStyleFlow.collectAsState()
    val masterActive by AppPrefs.masterAppActiveFlow.collectAsState()

    val filteredHistory = remember(historyList, historyMode) {
        when (historyMode) {
            HistoryFilterMode.TODAS -> historyList
            HistoryFilterMode.ACEPTADAS -> historyList.filter { it.accepted }
            HistoryFilterMode.RECHAZADAS -> historyList.filter { !it.accepted }
        }
    }

    val acceptedSum = remember(historyList) { historyList.filter { it.accepted }.sumOf { it.payout } }
    val rejectedSum = remember(historyList) { historyList.filter { !it.accepted }.sumOf { it.payout } }
    val acceptedCount = remember(historyList) { historyList.count { it.accepted } }
    val rejectedCount = remember(historyList) { historyList.count { !it.accepted } }
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    val currentSelection = activeTab
    if (currentSelection == null) {
        ThreeByThreeLauncherGrid(
            theme = theme,
            tabs = AppMenuTab.entries,
            onSelectTab = { chosen -> activeTab = chosen }
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
                .verticalScroll(rememberScrollState())
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = currentSelection.icon,
                            contentDescription = currentSelection.title,
                            tint = theme.primaryAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = currentSelection.title,
                                color = theme.textPrimary,
                                fontWeight = FontWeight.Black,
                                fontSize = 17.sp
                            )
                            Text(
                                text = "DashPilotAuto • v3.22.2",
                                color = theme.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Button(
                        onClick = { activeTab = null },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = theme.primaryAccent,
                            contentColor = theme.textPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = "Volver al menú",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Casa", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        when (currentSelection) {
            AppMenuTab.INICIO -> {
                item {
                    CenteredMasterCircleSwitch(
                        theme = theme,
                        isActive = masterActive,
                        onToggleMaster = { nextActive ->
                            AppPrefs.setMasterAppActive(context, nextActive)
                            if (!nextActive) {
                                onToggleBubbleService(false)
                            } else if (bubbleEnabled) {
                                onToggleBubbleService(true)
                            }
                        }
                    )
                }
                item { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Control Principal", color = theme.primaryAccent, fontWeight = FontWeight.Black, fontSize = 15.sp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Burbuja flotante movible (banner lateral)", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (bubbleEnabled) "Activa • Orden y Mensajes rápidos sin bloquear toques" else "Desactivada",
                                        color = if (bubbleEnabled) Color(0xFF4ADE80) else theme.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = bubbleEnabled,
                                    onCheckedChange = { enabled -> onToggleBubbleService(enabled) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Pausar autoclick (modo manual / Finalizar Dash)", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (botPaused) "Pausado • Toques libres" else "Motor activo según filtros",
                                        color = if (botPaused) Color(0xFFFBBF24) else theme.secondaryAccent,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = botPaused,
                                    onCheckedChange = { paused -> AppPrefs.setBotPaused(context, paused) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFD97706))
                                )
                            }

                            Button(
                                onClick = onOpenAccessibilitySettings,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = theme.elevatedSurface)
                            ) {
                                Text("Abrir Ajustes de Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                            }
                        }
                    }
                }

                item {
                    SavedBubbleReadsCard(
                        theme = theme,
                        currentState = bubbleState,
                        snapshots = savedSnapshots,
                        onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(context) },
                        onClearSnapshots = { AppPrefs.clearSavedBubbleSnapshots(context) }
                    )
                }
            }

            AppMenuTab.FILTROS_AR -> {
                item { FiltersAndArTypedSection(theme) }
            }

            AppMenuTab.MENSAJES -> {
                item { MessagesTabSection(theme) }
            }

            AppMenuTab.USUARIOS -> {
                item { CustomersTabSection() }
            }

            AppMenuTab.BURBUJA -> {
                item { BubbleTabSection(theme) }
            }
            AppMenuTab.PAQUETES -> {
                item { PackagesTabSection(theme, onOpenAccessibilitySettings) }
            }
            AppMenuTab.TEMAS -> {
                item { ThemesTabSection(theme) }
            }

            AppMenuTab.SIMULADOR -> {
                item { NativeDasherSimulatorTab() }
            }

            AppMenuTab.HISTORIAL -> {
                item { HistoryTabSection(theme) }
            }
        }
    }
}

@Composable
private fun ThreeByThreeLauncherGrid(
    theme: AppThemeStyle,
    tabs: List<AppMenuTab>,
    onSelectTab: (AppMenuTab) -> Unit
) {
    val rows = remember(tabs) { tabs.chunked(3) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DashPilotAuto • v3.22.2",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp
                    )
                    Text(
                        text = "Toca una pestaña para abrir su panel",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = null,
                    tint = theme.primaryAccent
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowItems.forEach { tab ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
                                .clickable { onSelectTab(tab) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.size(46.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = tab.title,
                                            tint = theme.primaryAccent,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = tab.shortLabel,
                                    color = theme.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Mantiene el ancho uniforme de 3 columnas si una fila tiene menos de 3 elementos
                    val missingSlots = 3 - rowItems.size
                    repeat(missingSlots) {
                        Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedBubbleReadsCard(
    theme: AppThemeStyle,
    currentState: BubbleLiveOfferState,
    snapshots: List<BubbleLiveOfferState>,
    onSaveSnapshot: () -> Unit,
    onClearSnapshots: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lecturas Guardadas en App (${snapshots.size})", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onSaveSnapshot) {
                        Text("Guardar lectura", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (snapshots.isNotEmpty()) {
                        TextButton(onClick = onClearSnapshots) {
                            Text("Limpiar", color = Color(0xFFF87171), fontSize = 12.sp)
                        }
                    }
                }
            }

            if (currentState.hasOffer && currentState.payout > 0.0) {
                Text(
                    text = "Última: ${currentState.merchant} • $${"%.2f".format(currentState.payout)} • ${"%.1f".format(currentState.miles)} mi • ${currentState.minutes} min (${currentState.verdict})",
                    color = theme.textSecondary,
                    fontSize = 12.sp
                )
            } else {
                Text("Sin oferta activa en lectura.", color = theme.textSecondary, fontSize = 12.sp)
            }

            snapshots.take(4).forEach { snap ->
                Text(
                    text = "• ${snap.merchant} | $${"%.2f".format(snap.payout)} | ${"%.1f".format(snap.miles)} mi | ${snap.minutes}m [${snap.verdict}]",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun FiltersAndArTypedSection(theme: AppThemeStyle) {
    val context = LocalContext.current

    var autoAccept by remember { mutableStateOf(AppPrefs.isAutoAcceptEnabled(context)) }
    var autoReject1 by remember { mutableStateOf(AppPrefs.isAutoRejectStep1Enabled(context)) }
    var autoReject2 by remember { mutableStateOf(AppPrefs.isAutoRejectStep2Enabled(context)) }
    var storeIndicationsOn by remember { mutableStateOf(AppPrefs.isStoreDirectionsAutoEnabled(context)) }
    var pickupIndicationsOn by remember { mutableStateOf(AppPrefs.isPickupRouteAutoEnabled(context)) }
    var routeDelayOn by remember { mutableStateOf(AppPrefs.isRouteDelayEnabled(context)) }
    var routeDelayText by remember { mutableStateOf(AppPrefs.getRouteDelaySeconds(context).toString()) }
    var aptFlagOn by remember { mutableStateOf(AppPrefs.isAptFlagEnabled(context)) }
    var pauseWhenSearchingOn by remember { mutableStateOf(AppPrefs.isPauseWhenSearchingEnabled(context)) }
    var stackSmartOn by remember { mutableStateOf(AppPrefs.isStackSmartFilterEnabled(context)) }
    var stackMinPerStopText by remember { mutableStateOf("%.2f".format(AppPrefs.getStackMinPerStop(context))) }
    var stackMinStopsText by remember { mutableStateOf(AppPrefs.getStackMinStopsTrigger(context).toString()) }
    var stackMaxMpmText by remember { mutableStateOf("%.1f".format(AppPrefs.getStackMaxMpm(context))) }
    var dismissPopups by remember { mutableStateOf(AppPrefs.isDismissPopupsEnabled(context)) }

    var minPayoutOn by remember { mutableStateOf(AppPrefs.isMinPayoutFilterEnabled(context)) }
    var minPayoutText by remember { mutableStateOf("%.2f".format(AppPrefs.getMinPayout(context))) }

    var minDpmOn by remember { mutableStateOf(AppPrefs.isMinDpmFilterEnabled(context)) }
    var minDpmText by remember { mutableStateOf("%.2f".format(AppPrefs.getMinDpm(context))) }

    var maxMilesOn by remember { mutableStateOf(AppPrefs.isMaxMilesFilterEnabled(context)) }
    var maxMilesText by remember { mutableStateOf("%.1f".format(AppPrefs.getMaxMiles(context))) }

    var maxTimeOn by remember { mutableStateOf(AppPrefs.isMaxTimeFilterEnabled(context)) }
    var maxTimeText by remember { mutableStateOf(AppPrefs.getMaxTime(context).toString()) }

    var maxMpmOn by remember { mutableStateOf(AppPrefs.isMaxMinPerMileEnabled(context)) }
    var maxMpmText by remember { mutableStateOf("%.1f".format(AppPrefs.getMaxMinPerMile(context))) }

    var minPerStopOn by remember { mutableStateOf(AppPrefs.isMinPerStopFilterEnabled(context)) }
    var minPerStopText by remember { mutableStateOf("%.2f".format(AppPrefs.getMinPerStop(context))) }

    var highRateOverrideOn by remember { mutableStateOf(AppPrefs.isHighRateOverrideEnabled(context)) }
    var highRateOverrideText by remember { mutableStateOf("%.2f".format(AppPrefs.getHighRateOverrideDpm(context))) }

    var minArOn by remember { mutableStateOf(AppPrefs.isMinArFilterEnabled(context)) }
    var minArText by remember { mutableStateOf(AppPrefs.getMinAr(context).toString()) }

    var step1DelayOn by remember { mutableStateOf(AppPrefs.isStep1DelayEnabled(context)) }
    var step1DelayText by remember { mutableStateOf(AppPrefs.getActionDelay(context).toString()) }

    var step2DelayOn by remember { mutableStateOf(AppPrefs.isStep2DelayEnabled(context)) }
    var step2DelayText by remember { mutableStateOf(AppPrefs.getStep2Delay(context).toString()) }

    fun applyTypedConfig() {
        AppPrefs.setAutoAcceptEnabled(context, autoAccept)
        AppPrefs.setAutoRejectStep1Enabled(context, autoReject1)
        AppPrefs.setAutoRejectStep2Enabled(context, autoReject2)
        AppPrefs.setStoreDirectionsAutoEnabled(context, storeIndicationsOn)
        AppPrefs.setPickupRouteAutoEnabled(context, pickupIndicationsOn)
        AppPrefs.setRouteDelayEnabled(context, routeDelayOn)
        routeDelayText.trim().toIntOrNull()?.let { AppPrefs.setRouteDelaySeconds(context, it) }
        AppPrefs.setAptFlagEnabled(context, aptFlagOn)
        AppPrefs.setPauseWhenSearchingEnabled(context, pauseWhenSearchingOn)
        AppPrefs.setStackSmartFilterEnabled(context, stackSmartOn)
        stackMinPerStopText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setStackMinPerStop(context, it) }
        stackMinStopsText.trim().toIntOrNull()?.let { AppPrefs.setStackMinStopsTrigger(context, it) }
        stackMaxMpmText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setStackMaxMpm(context, it) }
        AppPrefs.setDismissPopupsEnabled(context, dismissPopups)

        AppPrefs.setMinPayoutFilterEnabled(context, minPayoutOn)
        minPayoutText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMinPayout(context, it) }

        AppPrefs.setMinDpmFilterEnabled(context, minDpmOn)
        minDpmText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMinDpm(context, it) }

        AppPrefs.setMaxMilesFilterEnabled(context, maxMilesOn)
        maxMilesText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMaxMiles(context, it) }

        AppPrefs.setMaxTimeFilterEnabled(context, maxTimeOn)
        maxTimeText.trim().toIntOrNull()?.let { AppPrefs.setMaxTime(context, it) }

        AppPrefs.setMaxMinPerMileEnabled(context, maxMpmOn)
        maxMpmText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMaxMinPerMile(context, it) }

        AppPrefs.setMinPerStopFilterEnabled(context, minPerStopOn)
        minPerStopText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setMinPerStop(context, it) }

        AppPrefs.setHighRateOverrideEnabled(context, highRateOverrideOn)
        highRateOverrideText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setHighRateOverrideDpm(context, it) }

        AppPrefs.setMinArFilterEnabled(context, minArOn)
        minArText.trim().toIntOrNull()?.let { AppPrefs.setMinAr(context, it) }

        AppPrefs.setStep1DelayEnabled(context, step1DelayOn)
        step1DelayText.trim().toIntOrNull()?.let { AppPrefs.setActionDelay(context, it) }

        AppPrefs.setStep2DelayEnabled(context, step2DelayOn)
        step2DelayText.trim().toIntOrNull()?.let { AppPrefs.setStep2Delay(context, it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("1. Acciones y Tiempos de Ejecución", color = theme.primaryAccent, fontWeight = FontWeight.Black, fontSize = 15.sp)

                ToggleOnlyRow(theme, "Auto-Aceptar orden", autoAccept, Color(0xFF16A34A)) {
                    autoAccept = it; applyTypedConfig()
                }
                ToggleOnlyRow(theme, "Auto-Rechazar (Capa 1)", autoReject1, Color(0xFFDC2626)) {
                    autoReject1 = it; applyTypedConfig()
                }
                ToggleOnlyRow(theme, "Confirmar rechazo (Capa 2)", autoReject2, Color(0xFFDC2626)) {
                    autoReject2 = it; applyTypedConfig()
                }
                ToggleOnlyRow(theme, "Liberar toques en 'Buscando ofertas.'", pauseWhenSearchingOn, Color(0xFF16A34A)) {
                    pauseWhenSearchingOn = it; applyTypedConfig()
                }
                ToggleOnlyRow(theme, "Cerrar pop-ups molestos", dismissPopups, theme.primaryAccent) {
                    dismissPopups = it; applyTypedConfig()
                }

                TypedFilterRow(theme, "Espera Capa 1 (seg)", step1DelayText, step1DelayOn, KeyboardType.Number,
                    onValueChange = { step1DelayText = it },
                    onToggle = { step1DelayOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Espera Capa 2 (seg)", step2DelayText, step2DelayOn, KeyboardType.Number,
                    onValueChange = { step2DelayText = it },
                    onToggle = { step2DelayOn = it; applyTypedConfig() }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2. Ruta Interna en DoorDash ('Indicaciones')", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)

                ToggleOnlyRow(theme, "Pulsar 'Indicaciones' hacia la tienda", storeIndicationsOn, theme.primaryAccent) {
                    storeIndicationsOn = it; applyTypedConfig()
                }
                ToggleOnlyRow(theme, "Pulsar 'Indicaciones' al recoger orden", pickupIndicationsOn, theme.primaryAccent) {
                    pickupIndicationsOn = it; applyTypedConfig()
                }
                ToggleOnlyRow(theme, "Marcar entrega en Apto / Edificio", aptFlagOn, Color(0xFFFBBF24)) {
                    aptFlagOn = it; applyTypedConfig()
                }
                TypedFilterRow(theme, "Espera antes de 'Indicaciones' (seg)", routeDelayText, routeDelayOn, KeyboardType.Number,
                    onValueChange = { routeDelayText = it },
                    onToggle = { routeDelayOn = it; applyTypedConfig() }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2B. Stacks (+, 2 o 3 Paradas) y Ritmo", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                ToggleOnlyRow(theme, "Filtro inteligente de Stacks (+ / múltiples paradas)", stackSmartOn, Color(0xFF0284C7)) {
                    stackSmartOn = it; applyTypedConfig()
                }
                TypedFilterRow(theme, "Mínimo por parada en stack ($)", stackMinPerStopText, stackSmartOn, KeyboardType.Decimal,
                    onValueChange = { stackMinPerStopText = it },
                    onToggle = { stackSmartOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "A partir de cuántas paradas (ej. 2 o 3)", stackMinStopsText, stackSmartOn, KeyboardType.Number,
                    onValueChange = { stackMinStopsText = it },
                    onToggle = { stackSmartOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Ritmo máx. stack (min/mi)", stackMaxMpmText, stackSmartOn, KeyboardType.Decimal,
                    onValueChange = { stackMaxMpmText = it },
                    onToggle = { stackSmartOn = it; applyTypedConfig() }
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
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

            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2C. Autoclick Pro (Sniper, Semi-Auto y Escudos)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
                ToggleOnlyRow(theme, "Protección anti-toques en falso y espera de carga", antiFalse, Color(0xFF16A34A)) {
                    antiFalse = it; DashPilotAdvancedStore.setAntiFalseTouchEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Modo Solo Auto-Rechazo (Semi-Automático)", onlyRejectMode, Color(0xFFF59E0B)) {
                    onlyRejectMode = it; DashPilotAdvancedStore.setOnlyAutoRejectMode(context, it)
                }
                TypedFilterRow(theme, "Acelerador Sniper (pago instantáneo $)", sniperPay, sniperOn, KeyboardType.Decimal,
                    onValueChange = {
                        sniperPay = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setFastSniperMinPayout(context, v) }
                    },
                    onToggle = { sniperOn = it; DashPilotAdvancedStore.setFastSniperEnabled(context, it) }
                )
                TypedFilterRow(theme, "Segundo vistazo antes de rechazar (seg)", doubleCheckSec, doubleCheckOn, KeyboardType.Decimal,
                    onValueChange = {
                        doubleCheckSec = it
                        it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setDoubleCheckDelaySec(context, v) }
                    },
                    onToggle = { doubleCheckOn = it; DashPilotAdvancedStore.setDoubleCheckDelayEnabled(context, it) }
                )
                ToggleOnlyRow(theme, "Confirmación automática de motivo de rechazo", autoDeclineReason, Color(0xFF0284C7)) {
                    autoDeclineReason = it; DashPilotAdvancedStore.setAutoDeclineReasonEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Escudo dinámico de Tasa de Aceptación (AR)", dynamicArOn, Color(0xFF7C3AED)) {
                    dynamicArOn = it; DashPilotAdvancedStore.setDynamicArFloorEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Evaluador inteligente de Add-On en ruta", addOnOn, Color(0xFF0284C7)) {
                    addOnOn = it; DashPilotAdvancedStore.setMidRouteAddOnEnabled(context, it)
                }
                ToggleOnlyRow(theme, "Retardo humanizado + anti-bucle de 8s", humanJitter, Color(0xFF16A34A)) {
                    humanJitter = it; DashPilotAdvancedStore.setHumanJitterEnabled(context, it)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("3. Filtros y AR (Valores Escritos)", color = Color(0xFFFBBF24), fontWeight = FontWeight.Black, fontSize = 15.sp)

                TypedFilterRow(theme, "Pago mínimo ($)", minPayoutText, minPayoutOn, KeyboardType.Decimal,
                    onValueChange = { minPayoutText = it },
                    onToggle = { minPayoutOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Mínimo $/milla", minDpmText, minDpmOn, KeyboardType.Decimal,
                    onValueChange = { minDpmText = it },
                    onToggle = { minDpmOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Millas máximas (mi)", maxMilesText, maxMilesOn, KeyboardType.Decimal,
                    onValueChange = { maxMilesText = it },
                    onToggle = { maxMilesOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Tiempo máximo (min)", maxTimeText, maxTimeOn, KeyboardType.Number,
                    onValueChange = { maxTimeText = it },
                    onToggle = { maxTimeOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Cuello botella (min/mi max)", maxMpmText, maxMpmOn, KeyboardType.Decimal,
                    onValueChange = { maxMpmText = it },
                    onToggle = { maxMpmOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Mínimo por parada ($)", minPerStopText, minPerStopOn, KeyboardType.Decimal,
                    onValueChange = { minPerStopText = it },
                    onToggle = { minPerStopOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Compensar si $/mi >= ", highRateOverrideText, highRateOverrideOn, KeyboardType.Decimal,
                    onValueChange = { highRateOverrideText = it },
                    onToggle = { highRateOverrideOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "AR mínimo (%)", minArText, minArOn, KeyboardType.Number,
                    onValueChange = { minArText = it },
                    onToggle = { minArOn = it; applyTypedConfig() }
                )

                Button(
                    onClick = { applyTypedConfig() },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                ) {
                    Text("Guardar y aplicar configuración", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = theme.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun ToggleOnlyRow(
    theme: AppThemeStyle,
    label: String,
    checked: Boolean,
    activeColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = activeColor)
        )
    }
}

@Composable
private fun TypedFilterRow(
    theme: AppThemeStyle,
    label: String,
    value: String,
    enabled: Boolean,
    keyboardType: KeyboardType,
    onValueChange: (String) -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label, fontSize = 11.sp) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = theme.textPrimary,
                unfocusedTextColor = theme.textPrimary,
                disabledTextColor = Color(0xFF6B7280),
                focusedBorderColor = theme.primaryAccent,
                unfocusedBorderColor = theme.borderColor,
                focusedLabelColor = theme.secondaryAccent,
                unfocusedLabelColor = theme.textSecondary
            ),
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
        )
    }
}

@Composable
private fun SummaryTotalsBanner(
    theme: AppThemeStyle,
    acceptedSum: Double,
    rejectedSum: Double,
    acceptedCount: Int,
    rejectedCount: Int
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF052E16)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f).border(1.dp, Color(0xFF16A34A), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("ACEPTADAS ($acceptedCount)", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(acceptedSum)}", color = Color(0xFF22C55E), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF450A0A)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f).border(1.dp, Color(0xFFDC2626), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("RECHAZADAS ($rejectedCount)", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Black)
                Text("$${"%.2f".format(rejectedSum)}", color = Color(0xFFEF4444), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}


@Composable
private fun CenteredMasterCircleSwitch(
    theme: AppThemeStyle,
    isActive: Boolean,
    onToggleMaster: (Boolean) -> Unit
) {
    val circleBg = if (isActive) Color(0xFF052E16) else Color(0xFF450A0A)
    val circleBorder = if (isActive) Color(0xFF22C55E) else Color(0xFFEF4444)
    val badgeBg = if (isActive) Color(0xFF14532D) else Color(0xFF7F1D1D)
    val stateWord = if (isActive) "ACTIVO" else "APAGADO"
    val labelColor = if (isActive) Color(0xFF4ADE80) else Color(0xFFF87171)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            color = circleBg,
            shape = CircleShape,
            modifier = Modifier
                .size(98.dp)
                .border(3.5.dp, circleBorder, CircleShape)
                .clickable { onToggleMaster(!isActive) }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PowerOff,
                    contentDescription = stateWord,
                    tint = labelColor,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = stateWord,
                    color = labelColor,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp
                )
            }
        }

        Surface(
            color = badgeBg,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.border(1.5.dp, circleBorder, RoundedCornerShape(20.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(labelColor)
                )
                Text(
                    text = if (isActive) "SISTEMA ACTIVO" else "SISTEMA APAGADO",
                    color = labelColor,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                )
            }
        }
    }
}


@Composable
private fun UpdatesTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var manifestUrl by remember { mutableStateOf(DashPilotAdvancedStore.getSavedUpdateManifestUrl(context)) }
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Versión instalada: v3.22.2 (32202)") }
    var releaseInfo by remember { mutableStateOf<ApkReleaseInfo?>(null) }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Actualizador APK en la App", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 16.sp)
            Text(statusText, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)

            OutlinedTextField(
                value = manifestUrl,
                onValueChange = {
                    manifestUrl = it
                    DashPilotAdvancedStore.setSavedUpdateManifestUrl(context, it)
                },
                label = { Text("URL de manifiesto version.json", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    checking = true
                    statusText = "Buscando nueva release..."
                    Thread {
                        val res = DashPilotAdvancedStore.fetchLatestReleaseSync(manifestUrl)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            checking = false
                            res.onSuccess { info ->
                                releaseInfo = info
                                statusText = if (info.latestVersionCode > 32202) {
                                    "Nueva versión disponible: v${info.latestVersionName}"
                                } else {
                                    "Tienes la versión más reciente (v${info.latestVersionName})"
                                }
                            }.onFailure { err ->
                                statusText = "No se pudo consultar: ${err.message ?: "Verifica conexión"}"
                            }
                        }
                    }.start()
                },
                enabled = !checking,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
            ) {
                Text(if (checking) "Comprobando..." else "Buscar Actualización", color = Color.White, fontWeight = FontWeight.Bold)
            }

            val rel = releaseInfo
            if (rel != null) {
                Surface(
                    color = theme.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Release v${rel.latestVersionName}", color = theme.secondaryAccent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        Text(rel.changelog, color = theme.textSecondary, fontSize = 12.sp)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (rel.apkUrl.isNotBlank()) {
                                        DashPilotAdvancedStore.enqueueApkDownload(context, rel.apkUrl, rel.latestVersionName)
                                        statusText = "Descarga iniciada en notificaciones. Pulsa el archivo al terminar para instalar."
                                    } else {
                                        statusText = "El manifiesto no contiene apkUrl válida."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) {
                                Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { releaseInfo = null },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Omitir", color = theme.textSecondary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtraScrollableFunctionTiles(
    theme: AppThemeStyle,
    onOpenUpdatesSection: () -> Unit,
    onOpenBubbleSection: () -> Unit,
    onOpenFiltersSection: () -> Unit,
    onOpenHistorySection: () -> Unit
) {
    val context = LocalContext.current
    var extraTiles by remember {
        mutableStateOf(
            listOf(
                Triple("Updates", "update", "OPEN_UPDATES"),
                Triple("Sniper Auto", "speed", "TOGGLE_SNIPER"),
                Triple("Voz TTS", "msg", "TOGGLE_TTS"),
                Triple("PIN Portón", "pin", "COPY_LAST_PIN"),
                Triple("+$15 Gas", "history", "ADD_GAS_15"),
                Triple("Solo Rechazo", "filter", "TOGGLE_ONLY_REJECT")
            )
        )
    }
    var statusBanner by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var customTitle by remember { mutableStateOf("") }
    var customAction by remember { mutableStateOf("OPEN_UPDATES") }

    fun triggerTile(actionKey: String, title: String) {
        when (actionKey) {
            "OPEN_UPDATES" -> {
                onOpenUpdatesSection()
                statusBanner = "Abriendo sección Updates"
            }
            "TOGGLE_SNIPER" -> {
                val next = !DashPilotAdvancedStore.isFastSniperEnabled(context)
                DashPilotAdvancedStore.setFastSniperEnabled(context, next)
                statusBanner = "$title: ${if (next) "ACTIVADO" else "APAGADO"}"
            }
            "TOGGLE_TTS" -> {
                val next = !DashPilotAdvancedStore.isVoiceTtsEnabled(context)
                DashPilotAdvancedStore.setVoiceTtsEnabled(context, next)
                if (next) DashPilotVoiceCopilot.speak(context, "Voz activa", force = true)
                statusBanner = "$title: ${if (next) "ACTIVADO" else "APAGADO"}"
            }
            "COPY_LAST_PIN" -> {
                val pin = DashPilotAdvancedStore.getLastDetectedPin(context)
                if (pin.isNotBlank()) {
                    try {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", pin))
                    } catch (_: Exception) {}
                    statusBanner = "PIN copiado: $pin"
                } else {
                    onOpenBubbleSection()
                    statusBanner = "Sin PIN aún; abriendo Burbuja"
                }
            }
            "ADD_GAS_15" -> {
                DashPilotAdvancedStore.addRouteExpense(context, "Gasolina", 15.0, "Cuadro rápido")
                onOpenHistorySection()
                statusBanner = "Registrado +$15 Gasolina"
            }
            "TOGGLE_ONLY_REJECT" -> {
                val next = !DashPilotAdvancedStore.isOnlyAutoRejectMode(context)
                DashPilotAdvancedStore.setOnlyAutoRejectMode(context, next)
                onOpenFiltersSection()
                statusBanner = "Solo Auto-Rechazo: ${if (next) "ON" else "OFF"}"
            }
            else -> {
                onOpenUpdatesSection()
                statusBanner = "Ejecutado: $title"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Cuadros Dinámicos y Nuevas Pestañas (Desliza ↓)",
                color = theme.secondaryAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black
            )
            TextButton(
                onClick = { showAddDialog = !showAddDialog },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFF4ADE80))
                Spacer(Modifier.width(4.dp))
                Text(if (showAddDialog) "Cerrar" else "Agregar cuadro", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (statusBanner.isNotBlank()) {
            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusBanner,
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (showAddDialog) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        label = { Text("Nombre del nuevo cuadro", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("OPEN_UPDATES" to "Updates", "TOGGLE_SNIPER" to "Sniper", "TOGGLE_TTS" to "Voz TTS").forEach { (act, lbl) ->
                            Button(
                                onClick = { customAction = act },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (customAction == act) theme.primaryAccent else theme.elevatedSurface
                                )
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Button(
                        onClick = {
                            val name = customTitle.trim().ifBlank { "Updates APK" }
                            val ic = if (customAction == "OPEN_UPDATES") "update" else if (customAction == "TOGGLE_SNIPER") "speed" else "msg"
                            extraTiles = extraTiles + Triple(name, ic, customAction)
                            customTitle = ""
                            showAddDialog = false
                            statusBanner = "Cuadro '$name' agregado"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Guardar Nuevo Cuadro", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        extraTiles.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (i in 0 until 3) {
                    val item = row.getOrNull(i)
                    if (item != null) {
                        val (title, iconKey, actionKey) = item
                        val iconVector = when (iconKey) {
                            "update" -> Icons.Rounded.SystemUpdate
                            "speed" -> Icons.Rounded.Bolt
                            "msg" -> Icons.Rounded.RecordVoiceOver
                            "pin" -> Icons.Rounded.Key
                            "history" -> Icons.Rounded.LocalGasStation
                            else -> Icons.Rounded.Block
                        }
                        Surface(
                            color = theme.cardSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(104.dp)
                                .border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
                                .clickable { triggerTile(actionKey, title) }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = title,
                                        tint = theme.secondaryAccent,
                                        modifier = Modifier.padding(8.dp).size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = title,
                                    color = theme.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}


@Composable
fun OpenScrollable3ColLauncherGrid(
    theme: AppThemeStyle,
    onSelectOriginalTabIndex: (Int) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showUpdatesModal by remember { mutableStateOf(false) }
    var showAddTileDialog by remember { mutableStateOf(false) }
    var newTileTitle by remember { mutableStateOf("") }
    var newTileTarget by remember { mutableStateOf("UPDATES") }
    var feedbackBanner by remember { mutableStateOf("") }

    var customExtraList by remember {
        mutableStateOf(
            DashPilotAdvancedStore.getCustomGridTiles(context)
                .filter { it.id.startsWith("user_") }
                .map { Triple(it.label, it.iconKey, it.tabKey) }
        )
    }

    data class LauncherBox(
        val title: String,
        val icon: androidx.compose.ui.graphics.vector.ImageVector,
        val action: () -> Unit
    )

    val baseBoxes = listOf(
        LauncherBox("Inicio", Icons.Rounded.Home) { onSelectOriginalTabIndex(0) },
        LauncherBox("Filtros", Icons.Rounded.Tune) { onSelectOriginalTabIndex(1) },
        LauncherBox("Mensajes", Icons.Rounded.Chat) { onSelectOriginalTabIndex(2) },
        LauncherBox("Historial", Icons.Rounded.History) { onSelectOriginalTabIndex(3) },
        LauncherBox("Usuarios", Icons.Rounded.Group) { onSelectOriginalTabIndex(4) },
        LauncherBox("Burbuja", Icons.Rounded.BubbleChart) { onSelectOriginalTabIndex(5) },
        LauncherBox("Paquetes", Icons.Rounded.Apps) { onSelectOriginalTabIndex(6) },
        LauncherBox("Temas", Icons.Rounded.Palette) { onSelectOriginalTabIndex(7) },
        LauncherBox("Simulador", Icons.Rounded.Speed) { onSelectOriginalTabIndex(8) },
        LauncherBox("Updates", Icons.Rounded.SystemUpdate) { showUpdatesModal = true },
        LauncherBox("Sniper", Icons.Rounded.Bolt) {
            val next = !DashPilotAdvancedStore.isFastSniperEnabled(context)
            DashPilotAdvancedStore.setFastSniperEnabled(context, next)
            feedbackBanner = "Acelerador Sniper: ${if (next) "ACTIVADO" else "APAGADO"}"
        },
        LauncherBox("Voz TTS", Icons.Rounded.RecordVoiceOver) {
            val next = !DashPilotAdvancedStore.isVoiceTtsEnabled(context)
            DashPilotAdvancedStore.setVoiceTtsEnabled(context, next)
            if (next) DashPilotVoiceCopilot.speak(context, "Copiloto por voz activado", force = true)
            feedbackBanner = "Copiloto Voz TTS: ${if (next) "ACTIVADO" else "APAGADO"}"
        },
        LauncherBox("PIN Portón", Icons.Rounded.Key) {
            val pin = DashPilotAdvancedStore.getLastDetectedPin(context)
            if (pin.isNotBlank()) {
                try {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", pin))
                } catch (_: Exception) {}
                feedbackBanner = "PIN copiado: $pin"
            } else {
                feedbackBanner = "Sin PIN detectado aún"
            }
        },
        LauncherBox("+$15 Gas", Icons.Rounded.LocalGasStation) {
            DashPilotAdvancedStore.addRouteExpense(context, "Gasolina", 15.0, "Acceso rápido")
            feedbackBanner = "Gasto +$15 Gasolina registrado"
        }
    )

    val userBoxes = customExtraList.map { (title, _, targetKey) ->
        val ic = when (targetKey) {
            "UPDATES" -> Icons.Rounded.SystemUpdate
            "BURBUJA" -> Icons.Rounded.BubbleChart
            "FILTROS" -> Icons.Rounded.Tune
            "MENSAJES" -> Icons.Rounded.Chat
            "HISTORIAL" -> Icons.Rounded.History
            else -> Icons.Rounded.Bolt
        }
        LauncherBox(title, ic) {
            when (targetKey) {
                "UPDATES" -> showUpdatesModal = true
                "FILTROS" -> onSelectOriginalTabIndex(1)
                "MENSAJES" -> onSelectOriginalTabIndex(2)
                "HISTORIAL" -> onSelectOriginalTabIndex(3)
                "BURBUJA" -> onSelectOriginalTabIndex(5)
                else -> showUpdatesModal = true
            }
        }
    }

    val allBoxes = baseBoxes + userBoxes + LauncherBox("+ Agregar", Icons.Rounded.Add) {
        showAddTileDialog = !showAddTileDialog
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (feedbackBanner.isNotBlank()) {
            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                Text(
                    text = feedbackBanner,
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (showAddTileDialog) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Agregar Nuevo Cuadro al Menú", color = theme.secondaryAccent, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    OutlinedTextField(
                        value = newTileTitle,
                        onValueChange = { newTileTitle = it },
                        label = { Text("Nombre del cuadro", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("UPDATES" to "Updates", "BURBUJA" to "Burbuja", "FILTROS" to "Filtros", "HISTORIAL" to "Caja").forEach { (k, lbl) ->
                            Button(
                                onClick = { newTileTarget = k },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (newTileTarget == k) theme.primaryAccent else theme.elevatedSurface)
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Button(
                        onClick = {
                            val clean = newTileTitle.trim().ifBlank { "Updates" }
                            val updated = customExtraList + Triple(clean, "update", newTileTarget)
                            customExtraList = updated
                            DashPilotAdvancedStore.saveCustomGridTiles(
                                context,
                                updated.mapIndexed { idx, t -> DashPilotAdvancedStore.CustomGridTile("user_$idx", t.first, t.third, t.second) }
                            )
                            newTileTitle = ""
                            showAddTileDialog = false
                            feedbackBanner = "Cuadro '$clean' agregado (desliza abajo)"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) { Text("Crear Cuadro", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }

        if (showUpdatesModal) {
            var manifestUrl by remember { mutableStateOf(DashPilotAdvancedStore.getSavedUpdateManifestUrl(context)) }
            var updStatus by remember { mutableStateOf("Versión actual: v3.22.2 (32202)") }
            var checking by remember { mutableStateOf(false) }
            var relInfo by remember { mutableStateOf<ApkReleaseInfo?>(null) }

            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).border(1.dp, Color(0xFF4ADE80), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Updates APK (Actualizar / Omitir)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 14.sp)
                        TextButton(onClick = { showUpdatesModal = false }) { Text("Cerrar", color = theme.textSecondary, fontSize = 11.sp) }
                    }
                    Text(updStatus, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = manifestUrl,
                        onValueChange = { manifestUrl = it; DashPilotAdvancedStore.setSavedUpdateManifestUrl(context, it) },
                        label = { Text("URL version.json", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            checking = true
                            updStatus = "Buscando nueva versión..."
                            Thread {
                                val res = DashPilotAdvancedStore.fetchLatestReleaseSync(manifestUrl)
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    checking = false
                                    res.onSuccess { info ->
                                        relInfo = info
                                        updStatus = if (info.latestVersionCode > 32202) "Disponible: v${info.latestVersionName}" else "Estás al día (v${info.latestVersionName})"
                                    }.onFailure { e ->
                                        updStatus = "Error: ${e.message ?: "Sin red"}"
                                    }
                                }
                            }.start()
                        },
                        enabled = !checking,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                    ) { Text(if (checking) "Comprobando..." else "Comprobar Actualización", color = Color.White, fontWeight = FontWeight.Bold) }

                    val r = relInfo
                    if (r != null) {
                        Text(r.changelog, color = theme.textSecondary, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (r.apkUrl.isNotBlank()) {
                                        DashPilotAdvancedStore.enqueueApkDownload(context, r.apkUrl, r.latestVersionName)
                                        updStatus = "Descargando APK en notificaciones..."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) { Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold) }
                            OutlinedButton(onClick = { relInfo = null }, modifier = Modifier.weight(1f)) {
                                Text("Omitir", color = theme.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(allBoxes) { box ->
                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
                        .clickable { box.action() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(color = theme.elevatedSurface, shape = RoundedCornerShape(12.dp)) {
                            Icon(
                                imageVector = box.icon,
                                contentDescription = box.title,
                                tint = theme.secondaryAccent,
                                modifier = Modifier.padding(10.dp).size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = box.title,
                            color = theme.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
