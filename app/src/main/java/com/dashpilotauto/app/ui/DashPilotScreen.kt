package com.dashpilotauto.app.ui
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.AcUnit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.dashpilotauto.app.BuildConfig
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

private fun applyAppAndBubbleTheme(context: android.content.Context, style: AppThemeStyle) {
    AppPrefs.setThemeStyle(context, style)
    val bubbleCount = 6
    AppPrefs.bubbleThemeIndex = style.ordinal.mod(bubbleCount)
    AppPrefs.notifyBubbleConfigChanged()
}

private fun themeButtonShape(theme: AppThemeStyle): androidx.compose.foundation.shape.CornerBasedShape {
    return when (theme) {
        AppThemeStyle.OBSIDIAN_TELEMETRY -> RoundedCornerShape(14.dp)
        AppThemeStyle.COBALT_GLASS_HUD -> RoundedCornerShape(18.dp)
        AppThemeStyle.CARBON_AMBER_PRO -> androidx.compose.foundation.shape.CutCornerShape(10.dp)
        AppThemeStyle.NEON_CYBER_TACTICAL -> androidx.compose.foundation.shape.CutCornerShape(6.dp)
        AppThemeStyle.IOS_PLATINUM_LIGHT -> androidx.compose.foundation.shape.CircleShape
    }
}

enum class AppMenuTab(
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
    SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed),
    UPDATES("Updates", "Updates", Icons.Rounded.SystemUpdate),
    PORTONES("Portones", "Portones", Icons.Rounded.Key),
    DIAGNOSTICO("Diagnóstico", "Diagnóstico", Icons.Rounded.MonitorHeart),
    ZONA_FRIA("Zona Fría", "Zona Fría", Icons.Rounded.AcUnit),
    VOZ("Voz", "Voz", Icons.Rounded.Mic),
    EVIDENCIA("Evidencia", "Evidencia", Icons.Rounded.PhotoCamera)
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
    var editingGrid by remember { mutableStateOf(true) }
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
        "home" -> Icons.Rounded.Home
        "update" -> Icons.Rounded.SystemUpdate
        "bubble" -> Icons.Rounded.BubbleChart
        "msg" -> Icons.Rounded.Chat
        "history" -> Icons.Rounded.History
        "users" -> Icons.Rounded.People
        "packages" -> Icons.Rounded.Apps
        "themes" -> Icons.Rounded.Palette
        "sim" -> Icons.Rounded.Speed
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
                                val updated = if (tiles.size >= 12) tiles.dropLast(1) + added else tiles + added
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
    BackHandler(enabled = activeTab != null) { activeTab = null }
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
        ScrollableOrganizedMenu(
            theme = theme,
            tabs = AppMenuTab.entries,
            onSelectTab = { chosen -> activeTab = chosen }
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Surface(
                    onClick = { activeTab = null },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    color = theme.elevatedSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = "Volver al Menú",
                            tint = theme.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Menú",
                            color = theme.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    text = currentSelection.title,
                    color = theme.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }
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
                                text = "DashPilotAuto • v3.23.37",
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
                val btnShape = themeButtonShape(theme)
                val controlCardItem: @Composable () -> Unit = {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(theme.cardCornerDp.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(theme.borderWidthDp.dp, theme.borderColor, RoundedCornerShape(theme.cardCornerDp.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Control Principal • ${theme.title}",
                                    color = theme.primaryAccent,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Burbuja flotante movible", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (bubbleEnabled) "Activa • Sincronizada con ${theme.title}" else "Desactivada",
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
                                shape = btnShape,
                                colors = ButtonDefaults.buttonColors(containerColor = theme.elevatedSurface)
                            ) {
                                Text("Abrir Ajustes de Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                            }
                        }
                    }
                }

                val powerItem: @Composable () -> Unit = {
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
                val permsItem: @Composable () -> Unit = { RequiredPermissionsSetupCard(theme) }
                val totalsItem: @Composable () -> Unit = { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }
                val snapshotsItem: @Composable () -> Unit = {
                    SavedBubbleReadsCard(
                        theme = theme,
                        currentState = bubbleState,
                        snapshots = savedSnapshots,
                        onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(context) },
                        onClearSnapshots = { AppPrefs.clearSavedBubbleSnapshots(context) }
                    )
                }

                when (theme) {
                    AppThemeStyle.OBSIDIAN_TELEMETRY -> {
                        item { powerItem() }
                        item { permsItem() }
                        item { totalsItem() }
                        item { controlCardItem() }
                        item { snapshotsItem() }
                    }
                    AppThemeStyle.COBALT_GLASS_HUD -> {
                        item { totalsItem() }
                        item { powerItem() }
                        item { controlCardItem() }
                        item { permsItem() }
                        item { snapshotsItem() }
                    }
                    AppThemeStyle.CARBON_AMBER_PRO -> {
                        item { powerItem() }
                        item { controlCardItem() }
                        item { totalsItem() }
                        item { snapshotsItem() }
                        item { permsItem() }
                    }
                    AppThemeStyle.NEON_CYBER_TACTICAL -> {
                        item { totalsItem() }
                        item { snapshotsItem() }
                        item { powerItem() }
                        item { controlCardItem() }
                        item { permsItem() }
                    }
                    AppThemeStyle.IOS_PLATINUM_LIGHT -> {
                        item { powerItem() }
                        item { controlCardItem() }
                        item { permsItem() }
                        item { totalsItem() }
                        item { snapshotsItem() }
                    }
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
                item {
                    val btnShape = themeButtonShape(theme)
                    var pillStyleIdx by remember { mutableIntStateOf(0) }
                    var panelStructIdx by remember { mutableIntStateOf(0) }
                    var sizePresetIdx by remember { mutableIntStateOf(1) }
                    val pillNames = listOf(
                        "0. Círculo $/mi/min",
                        "1. Cápsula AUTO+Copiar",
                        "2. Doble Chip $/mi+Scan",
                        "3. Orbe Precio"
                    )
                    val sizeNames = listOf("Pequeño (58dp)", "Medio (66dp)", "Grande (76dp)")

                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(theme.cardCornerDp.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(theme.borderWidthDp.dp, theme.borderColor, RoundedCornerShape(theme.cardCornerDp.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Centro de Control de la Burbuja",
                                    color = theme.primaryAccent,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Activar Burbuja Flotante", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Tema actual: ${theme.title} • Estilo #${AppPrefs.bubbleThemeIndex + 1}",
                                        color = theme.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = bubbleEnabled,
                                    onCheckedChange = { onToggleBubbleService(it) }
                                )
                            }

                            Text("Estilo de Píldora *", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            pillNames.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { label ->
                                        val idx = pillNames.indexOf(label)
                                        val selected = pillStyleIdx == idx
                                        Button(
                                            onClick = {
                                                pillStyleIdx = idx
                                                AppPrefs.setBubbleMiniBarEnabled(context, idx != 3)
                                                AppPrefs.setBubbleCmdCopyAllEnabled(context, idx == 1)
                                                AppPrefs.setBubbleCmdScanNowEnabled(context, idx == 2)
                                                AppPrefs.bubbleThemeIndex = idx.mod(6)
                                                AppPrefs.notifyBubbleConfigChanged()
                                            },
                                            shape = btnShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (selected) theme.primaryAccent else theme.elevatedSurface,
                                                contentColor = theme.textPrimary
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                        }
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        sizePresetIdx = (sizePresetIdx + 1).mod(sizeNames.size)
                                        AppPrefs.notifyBubbleConfigChanged()
                                    },
                                    shape = btnShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(sizeNames[sizePresetIdx], fontSize = 10.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                OutlinedButton(
                                    onClick = {
                                        panelStructIdx = (panelStructIdx + 1).mod(2)
                                        AppPrefs.notifyBubbleConfigChanged()
                                    },
                                    shape = btnShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (panelStructIdx == 0) "Panel: Grupos" else "Panel: Compacto",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = theme.textPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
                item { BubbleTabSection(theme) }
            }
            AppMenuTab.PAQUETES -> {
                item { PackagesTabSection(theme, onOpenAccessibilitySettings) }
            }
            AppMenuTab.TEMAS -> {
                item {
                    val btnShape = themeButtonShape(theme)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(theme.cardCornerDp.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(theme.borderWidthDp.dp, theme.borderColor, RoundedCornerShape(theme.cardCornerDp.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "5 Temas con Estructura y Burbuja Vinculada",
                                    color = theme.primaryAccent,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                            }
                            AppThemeStyle.entries.forEach { style ->
                                val isCurrent = style == theme
                                val layoutDesc = when (style) {
                                    AppThemeStyle.OBSIDIAN_TELEMETRY -> "Orden Clásico • Botones 14dp"
                                    AppThemeStyle.COBALT_GLASS_HUD -> "Totales Arriba • Botones 18dp"
                                    AppThemeStyle.CARBON_AMBER_PRO -> "Control Arriba • Corte Ámbar"
                                    AppThemeStyle.NEON_CYBER_TACTICAL -> "Lecturas Arriba • Esquinas Tácticas"
                                    AppThemeStyle.IOS_PLATINUM_LIGHT -> "Modo Claro • Botones Cápsula"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(theme.elevatedSurface, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(style.title, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(layoutDesc, color = theme.textSecondary, fontSize = 10.sp)
                                    }
                                    Button(
                                        onClick = { applyAppAndBubbleTheme(context, style) },
                                        shape = btnShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isCurrent) Color(0xFF16A34A) else theme.primaryAccent,
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text(if (isCurrent) "Activo" else "Aplicar", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }
                item { ThemesTabSection(theme) }
            }

            AppMenuTab.SIMULADOR -> {
                item { NativeDasherSimulatorTab() }
            }

            AppMenuTab.HISTORIAL -> {
                item { HistoryTabSection(theme) }
            }

            AppMenuTab.UPDATES -> {
                item { UpdatesTabSection(theme) }
            }

            AppMenuTab.PORTONES -> {
                item { PortonesTabSection(theme) }
            }

            AppMenuTab.DIAGNOSTICO -> {
                item { DiagnosticoTabSection(theme) }
            }
            AppMenuTab.ZONA_FRIA -> {
                item { ZonaFriaTabSection(theme) }
            }
            AppMenuTab.VOZ -> {
                item { VozTabSection(theme) }
            }
            AppMenuTab.EVIDENCIA -> {
                item { EvidenciaTabSection(theme) }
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
                        text = "DashPilotAuto • v3.23.37",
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

        // InertPlusOnlyCard: Cuadro con solo el ícono '+' sin ninguna acción ni comando
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

            rows.forEachIndexed { rowIdx, rowItems ->
                val isLastRow = rowIdx == rows.lastIndex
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
                                            tint = if (tab == AppMenuTab.UPDATES) Color(0xFF4ADE80) else theme.primaryAccent,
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

                    // En la última fila, coloca un cuadro solo con el ícono '+' sin acción ni comando
                    if (isLastRow && rowItems.size < 3) {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = theme.textSecondary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        repeat(2 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
                    } else {
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                        }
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
    val ctxFilters = LocalContext.current
    val modeFilters = com.dashpilotauto.app.voice.VoiceCommandEngine.decisionMode.collectAsState().value
    val hapticOn = com.dashpilotauto.app.voice.VoiceCommandEngine.hapticFeedbackEnabled.collectAsState().value

    val context = LocalContext.current

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Control Voz vs. Autoclick Automático", color = theme.primaryAccent, fontWeight = FontWeight.Black, fontSize = 13.sp)
                Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Solo comandos de voz (sin clic automático)", color = theme.textPrimary, fontSize = 12.sp)
                ThemedSwitch(
                    checked = modeFilters == com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS,
                    onCheckedChange = { onlyVoice ->
                        com.dashpilotauto.app.voice.VoiceCommandEngine.setDecisionMode(
                            ctxFilters,
                            if (onlyVoice) com.dashpilotauto.app.voice.AutomationDecisionMode.VOICE_COMMANDS
                            else com.dashpilotauto.app.voice.AutomationDecisionMode.FILTERS
                        )
                    },
                    theme = theme
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Vibración al ejecutar comando de voz *", color = theme.textPrimary, fontSize = 12.sp)
                ThemedSwitch(
                    checked = hapticOn,
                    onCheckedChange = { v -> com.dashpilotauto.app.voice.VoiceCommandEngine.setHapticFeedbackEnabled(ctxFilters, v) },
                    theme = theme
                )
            }
        }
    }
    Spacer(modifier = Modifier.height(8.dp))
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
    var statusText by remember { mutableStateOf("Versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})") }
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
                label = { Text("URL de manifiesto version.json", fontSize = 11.sp, color = theme.secondaryAccent) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.primaryAccent,
                    unfocusedBorderColor = theme.borderColor
                ),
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
                                statusText = if (info.latestVersionCode > BuildConfig.VERSION_CODE) {
                                    "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) → Nueva: v${info.latestVersionName} (${info.latestVersionCode})"
                                } else {
                                    "Actualizada en v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Remoto: v${info.latestVersionName} (${info.latestVersionCode})"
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
                                        statusText = "Descargando v${(releaseInfo ?: com.dashpilotauto.app.util.ApkReleaseInfo(latestVersionName = "3.22.28", latestVersionCode = 32228, apkUrl = "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.28.apk", changelog = "Actualización DashPilotAuto")).latestVersionName} y lanzando instalador automáticamente..."
                                com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(
                                    context = context,
                                    apkUrl = (releaseInfo ?: com.dashpilotauto.app.util.ApkReleaseInfo(latestVersionName = "3.22.28", latestVersionCode = 32228, apkUrl = "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.28.apk", changelog = "Actualización DashPilotAuto")).apkUrl,
                                    versionName = (releaseInfo ?: com.dashpilotauto.app.util.ApkReleaseInfo(latestVersionName = "3.22.28", latestVersionCode = 32228, apkUrl = "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.28.apk", changelog = "Actualización DashPilotAuto")).latestVersionName,
                                    onStatus = { msg -> statusText = msg }
                                )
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
private fun PortonesTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var addrInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var editingKey by remember { mutableStateOf<String?>(null) }
    val savedPins = remember(refreshTick) { DashPilotAdvancedStore.getAllSavedGatePins(context) }
    val blockedStores = remember(refreshTick) { DashPilotAdvancedStore.getBlockedMerchants(context).toList().sorted() }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Bóveda de Portones / PIN y Tiendas", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 16.sp)
            }
            OutlinedTextField(
                value = addrInput,
                onValueChange = { addrInput = it },
                label = { Text("Dirección o complejo (ej. 5811 Orchid Ln)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it },
                label = { Text("Código / PIN (#1144 o 4589)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (addrInput.isNotBlank() && pinInput.isNotBlank()) {
                            val currentEdit = editingKey
                            if (currentEdit != null) {
                                DashPilotAdvancedStore.updateGatePin(context, currentEdit, addrInput, pinInput)
                                editingKey = null
                            } else {
                                DashPilotAdvancedStore.saveGatePinForAddress(context, addrInput, pinInput)
                            }
                            addrInput = ""
                            pinInput = ""
                            refreshTick++
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text(
                        if (editingKey != null) "Actualizar Código *" else "Guardar PIN / Código",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                if (editingKey != null) {
                    TextButton(onClick = {
                        editingKey = null
                        addrInput = ""
                        pinInput = ""
                    }) {
                        Text("Cancelar", color = Color(0xFFF87171), fontSize = 11.sp)
                    }
                }
            }

            if (savedPins.isEmpty()) {
                Text("Aún no hay códigos guardados.", color = theme.textSecondary, fontSize = 12.sp)
            } else {
                savedPins.forEach { item ->
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            try {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", item.pinCode))
                            } catch (_: Exception) {}
                            DashPilotVoiceCopilot.speak(context, "Código ${item.pinCode} copiado")
                        }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayAddress, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("Toca tarjeta para copiar PIN", color = theme.textSecondary, fontSize = 10.sp)
                                }
                                Text(item.pinCode, color = Color(0xFF4ADE80), fontSize = 14.sp, fontWeight = FontWeight.Black)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = {
                                    editingKey = item.addressKey
                                    addrInput = item.displayAddress
                                    pinInput = item.pinCode
                                }) {
                                    Text("Editar *", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = {
                                    if (editingKey == item.addressKey) {
                                        editingKey = null
                                        addrInput = ""
                                        pinInput = ""
                                    }
                                    DashPilotAdvancedStore.deleteGatePinByKey(context, item.addressKey)
                                    refreshTick++
                                }) {
                                    Text("Eliminar *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (blockedStores.isNotEmpty()) {
                Text("Tiendas bloqueadas (${blockedStores.size}):", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                blockedStores.forEach { st ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(st, color = theme.textPrimary, fontSize = 12.sp)
                        TextButton(onClick = {
                            DashPilotAdvancedStore.toggleBlockedMerchant(context, st)
                            refreshTick++
                        }) {
                            Text("Desbloquear", color = theme.secondaryAccent, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticoTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    val bubble by AppPrefs.bubbleState.collectAsState()
    val isNight = remember { DashPilotAdvancedStore.isNightHoursNow() }
    var diagMsg by remember { mutableStateOf("Listo para probar voz TTS y estado del sistema.") }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Diagnóstico en Vivo y Pruebas", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)

            OutlinedButton(
                onClick = {
                    com.dashpilotauto.app.widget.DashPilotTelemetryWidgetProvider.triggerGlobalUpdate(context)
                    android.widget.Toast.makeText(context, "Widgets de jornada sincronizados", android.widget.Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Sincronizar Widgets de Pantalla", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                }
            }

            var dailyGoal by remember { mutableStateOf(160.0) }
            var targetMinAr by remember { mutableStateOf(70) }
            var selectedShift by remember { mutableStateOf(com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.NORMAL) }
            val historyList: List<OrderHistoryRecord> = AppPrefs.historyRecords.collectAsState().value
            val earnedToday: Double = remember(historyList, selectedShift) {
                val baseSum: Double = historyList.filter { rec -> rec.accepted }.sumOf { rec -> rec.payout }
                val mult: Double = when (selectedShift) {
                    com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.NORMAL -> 1.0
                    com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.RAIN -> 1.15
                    com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.RUSH -> 1.10
                }
                baseSum * mult
            }
            val totalOps: Int = historyList.size.coerceAtLeast(1)
            val acceptedOps: Int = historyList.count { rec -> rec.accepted }
            val currentArPct: Int = ((acceptedOps * 100) / totalOps).coerceIn(0, 100)
            val metrics = remember(earnedToday, dailyGoal, selectedShift) {
                com.dashpilotauto.app.widget.WidgetEnhancementManager.computeDailyMetrics(
                    earned = earnedToday,
                    goal = dailyGoal,
                    activeMinutes = 120,
                    totalMiles = (earnedToday / 1.8).coerceAtLeast(1.0)
                )
            }
            val arAlertText = remember(currentArPct, targetMinAr) {
                com.dashpilotauto.app.widget.WidgetEnhancementManager.acceptanceRateAlertText(currentArPct, targetMinAr)
            }

            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Meta Diaria y Perfil de Turno", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 13.sp)
                        Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                    }
                    Text(
                        "Ganancia estimada: $${"%.2f".format(metrics.earned)} / $${"%.0f".format(metrics.goal)} (${metrics.progressPercent}%)",
                        color = theme.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Ritmo: $${"%.2f".format(metrics.dollarsPerHour)}/h • $${"%.2f".format(metrics.dollarsPerMile)}/mi",
                        color = Color(0xFF4ADE80),
                        fontSize = 11.sp
                    )
                    Text(arAlertText, color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.entries.forEach { prof ->
                            val activeProf = selectedShift == prof
                            Button(
                                onClick = { selectedShift = prof },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (activeProf) theme.primaryAccent else theme.cardSurface,
                                    contentColor = Color.White
                                )
                            ) {
                                Text("${prof.label} *", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(120.0, 160.0, 220.0).forEach { gVal ->
                            val selGoal = dailyGoal == gVal
                            OutlinedButton(
                                onClick = { dailyGoal = gVal },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Meta $${gVal.toInt()} *", fontSize = 10.sp, color = if (selGoal) Color(0xFF4ADE80) else theme.textPrimary)
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(60, 70, 80).forEach { arVal ->
                            val selAr = targetMinAr == arVal
                            OutlinedButton(
                                onClick = { targetMinAr = arVal },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("AR $arVal% *", fontSize = 10.sp, color = if (selAr) Color(0xFF38BDF8) else theme.textPrimary)
                            }
                        }
                    }
                }
            }
            Text("Horario nocturno (8 PM - 6 AM): ${if (isNight) "Sí" else "No"}", color = theme.textSecondary, fontSize = 12.sp)
            Text("Última lectura: ${bubble.merchant.ifBlank { "Ninguna" }} • $${"%.2f".format(bubble.payout)} • ${"%.1f".format(bubble.miles)} mi", color = theme.textPrimary, fontSize = 12.sp)
            Text("Estado en burbuja: ${bubble.verdict.ifBlank { "En espera" }}", color = theme.secondaryAccent, fontSize = 12.sp)
            Text(diagMsg, color = Color(0xFFFBBF24), fontSize = 11.sp)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        DashPilotVoiceCopilot.speak(context, "Copiloto DashPilot listo. 14 dólares con 50 centavos, 3.2 millas, aceptada.", force = true)
                        diagMsg = "Prueba de voz TTS enviada en español."
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                ) {
                    Text("Probar Voz TTS", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        DashPilotAdvancedStore.setBubbleSnoozeUntilMs(context, 0L)
                        diagMsg = "Pausa temporal de burbuja limpiada."
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Quitar Pausa 5m", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DeadTimeColdZoneCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled
    val threshold = com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes
    val elapsed = com.dashpilotauto.app.service.DeadTimeMonitor.elapsedMinutes()
    val options = listOf(5, 10, 15, 20)

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Monitor de Tiempo Muerto",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Sin ofertas: $elapsed min • Límite: $threshold min",
                        color = if (elapsed >= threshold) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled = it
                        if (it) com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { mins ->
                    val selected = threshold == mins
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes = mins },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF334155),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            androidx.compose.material3.Button(
                onClick = {
                    com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0F172A),
                    contentColor = Color(0xFF38BDF8)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador de espera", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VoiceCommandsCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled
    val lastText = com.dashpilotauto.app.service.VoiceCommandController.lastRecognizedText
    val lastCmd = com.dashpilotauto.app.service.VoiceCommandController.lastTriggeredCommand

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Comandos de Voz Manos Libres",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Di: Aceptar • Rechazar • Llegada • Pausar",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled = it
                        if (!it) com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Último audio: ${lastText.ifBlank { "Ninguno" }} • Acción: ${lastCmd?.name ?: "—"}",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = {
                        if (com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
                            com.dashpilotauto.app.service.VoiceCommandController.startListening(context)
                            android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "Activa primero los comandos de voz", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escuchar voz", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                androidx.compose.material3.Button(
                    onClick = {
                        com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                        android.widget.Toast.makeText(context, "Micrófono detenido", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF334155),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Detener", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DeliveryEvidenceCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp
    val lastEv = com.dashpilotauto.app.service.DeliveryEvidenceManager.lastEvidence
    val count = com.dashpilotauto.app.service.DeliveryEvidenceManager.capturedCount

    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(
                context = context,
                sourceBitmap = bitmap
            )
            if (saved != null) {
                android.widget.Toast.makeText(
                    context,
                    "Evidencia guardada (${saved.timestampText})",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } else {
                android.widget.Toast.makeText(
                    context,
                    "No se pudo guardar la foto de evidencia",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Evidencia de Entrega (Foto + GPS)",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Álbum: Pictures/DashPilotEvidence • Capturas: $count",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp = it
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (lastEv != null) {
                    "Última: ${lastEv.timestampText} • ${lastEv.gpsText}"
                } else {
                    "Sin evidencias capturadas en esta sesión"
                },
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            androidx.compose.material3.Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Activa primero el grabador de evidencia",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF38BDF8),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tomar Foto de Evidencia con Hora y GPS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ZonaFriaTabSection(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled
    val threshold = com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes
    val elapsed = com.dashpilotauto.app.service.DeadTimeMonitor.elapsedMinutes()
    val options = listOf(5, 10, 15, 20)

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f)),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Monitor de Tiempo Muerto • Zona Fría",
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Sin ofertas: $elapsed min • Alerta al llegar a $threshold min",
                        color = if (elapsed >= threshold) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled = it
                        if (it) com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Umbral de espera antes de alertar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { mins ->
                    val selected = threshold == mins
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes = mins },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF1E293B),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            androidx.compose.material3.Button(
                onClick = {
                    com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFF38BDF8)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador de espera", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VozTabSection(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled
    val localeTag = com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
    val lastText = com.dashpilotauto.app.service.VoiceCommandController.lastRecognizedText
    val lastCmd = com.dashpilotauto.app.service.VoiceCommandController.lastTriggeredCommand

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Comandos de Voz Manos Libres",
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Aceptar • Rechazar • Llegada • Pausar",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled = it
                        if (!it) com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Activar / desactivar comandos individuales", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            listOf(
                Triple("Voz: Aceptar oferta", com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdAcceptEnabled = v },
                Triple("Voz: Rechazar oferta", com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdRejectEnabled = v },
                Triple("Voz: Enviar llegada", com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdArrivalEnabled = v },
                Triple("Voz: Pausar autoclick", com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdPauseEnabled = v },
                Triple("Voz: Escanear pantalla", com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdScanEnabled = v },
                Triple("Confirmación auditiva (TTS)", com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled = v },
                Triple("Voz: Leer oferta (TTS)", com.dashpilotauto.app.data.AppPrefs.voiceCmdReadOfferEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdReadOfferEnabled = v },
                Triple("Voz: Reanudar autoclick", com.dashpilotauto.app.data.AppPrefs.voiceCmdResumeEnabled) { v: Boolean -> com.dashpilotauto.app.data.AppPrefs.voiceCmdResumeEnabled = v }
            ).forEach { (label, stateVal, onChange) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                        if (label.contains("TTS") || label.contains("Reanudar")) {
                            Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                        }
                    }
                    ThemedSwitch(checked = stateVal, onCheckedChange = onChange, theme = theme)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            androidx.compose.material3.Button(
                onClick = {
                    val prevTts = com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled
                    com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled = true
                    com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(
                        context = context,
                        messageEs = "Prueba de voz activa en DashPilotAuto",
                        messageEn = "Voice confirmation test active in DashPilotAuto"
                    )
                    if (!prevTts) {
                        com.dashpilotauto.app.data.AppPrefs.voiceTtsConfirmationEnabled = false
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = theme.primaryAccent,
                    contentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Probar audio TTS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("Idioma de reconocimiento", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("es-US" to "Español", "en-US" to "English").forEach { (tag, label) ->
                    val selected = localeTag == tag
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag = tag },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF10B981) else Color(0xFF1E293B),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Último audio: ${lastText.ifBlank { "Ninguno" }} • Acción: ${lastCmd?.name ?: "—"}",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = {
                        if (com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
                            com.dashpilotauto.app.service.VoiceCommandController.startListening(context, localeTag)
                            android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "Activa primero los comandos de voz", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escuchar voz", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                androidx.compose.material3.Button(
                    onClick = {
                        com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                        android.widget.Toast.makeText(context, "Micrófono detenido", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF334155),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Detener", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EvidenciaTabSection(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp
    val lastEv = com.dashpilotauto.app.service.DeliveryEvidenceManager.lastEvidence
    val count = com.dashpilotauto.app.service.DeliveryEvidenceManager.capturedCount
    val tagOptions = listOf("En puerta", "Con código", "Recepción")
    var selectedTag by remember { mutableStateOf("En puerta") }

    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(context, bitmap)
            if (saved != null) {
                android.widget.Toast.makeText(context, "Evidencia [$selectedTag] guardada (${saved.timestampText})", android.widget.Toast.LENGTH_LONG).show()
            } else {
                android.widget.Toast.makeText(context, "No se pudo guardar la evidencia", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.4f)),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Evidencia de Entrega • Foto + Hora + GPS",
                        color = Color(0xFFFBBF24),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Álbum: Pictures/DashPilotEvidence • Capturas: $count",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = { com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp = it }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (lastEv != null) {
                    "Última: ${lastEv.timestampText} • ${lastEv.gpsText}"
                } else {
                    "Sin evidencias capturadas en esta sesión"
                },
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                tagOptions.forEach { tagLabel ->
                    val activeTag = selectedTag == tagLabel
                    OutlinedButton(
                        onClick = { selectedTag = tagLabel },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            "$tagLabel *",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (activeTag) Color(0xFFFBBF24) else Color.White,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            androidx.compose.material3.Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(context, "Activa primero la evidencia de entrega", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFBBF24),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Capturar Foto de Evidencia ($selectedTag • Hora + GPS)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RequiredPermissionsSetupCard(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val accessibilityOk = remember(refreshTick) {
        val enabledSecure = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val secureMatch = enabledSecure.split(':').any {
            it.contains(context.packageName, ignoreCase = true)
        }
        val am = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager
        val managerMatch = am?.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            ?.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName } == true
        secureMatch || managerMatch
    }
    val overlayOk = remember(refreshTick) { android.provider.Settings.canDrawOverlays(context) }
    val micOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val locOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val camOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(refreshTick) {
        val runtimeGranted = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
        runtimeGranted && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val permStatusList = remember(accessibilityOk, overlayOk, micOk, locOk, camOk, notifOk) {
        listOf(
            "1. Accesibilidad (Auto-lectura y clics)" to accessibilityOk,
            "2. Superposición (Burbuja flotante)" to overlayOk,
            "3. Micrófono (Comandos de voz)" to micOk,
            "4. Ubicación GPS (Zonas y millas)" to locOk,
            "5. Cámara (Fotos de evidencia)" to camOk,
            "6. Notificaciones (Alertas en vivo)" to notifOk
        )
    }

    val totalGranted = permStatusList.count { it.second }
    val allReady = totalGranted == permStatusList.size

    fun openAppDetailsSettings() {
        try {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        border = androidx.compose.foundation.BorderStroke(
            1.4.dp,
            if (allReady) Color(0xFF22C55E) else Color(0xFFF59E0B)
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (allReady) "Permisos del Sistema: Completos" else "Permisos Obligatorios",
                            color = if (allReady) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = " *",
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "$totalGranted / ${permStatusList.size} activos • Desliza hacia abajo para revisar",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
                androidx.compose.material3.TextButton(onClick = { refreshTick++ }) {
                    Text("Verificar", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                permStatusList.forEach { (label, granted) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF111C2E), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            softWrap = false
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (granted) "ACTIVO" else "FALTA",
                                color = if (granted) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (!granted) {
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            if (!allReady) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!accessibilityOk) {
                        androidx.compose.material3.Button(
                            onClick = {
                                try {
                                    context.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                    openAppDetailsSettings()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2563EB),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Activar Accesibilidad *", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                    if (!overlayOk) {
                        androidx.compose.material3.Button(
                            onClick = {
                                try {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:${context.packageName}")
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                    openAppDetailsSettings()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0EA5E9),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Activar Burbuja *", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                }

                if (!micOk || !locOk || !camOk || !notifOk) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.Button(
                            onClick = {
                                val req = buildList {
                                    if (!micOk) add(android.Manifest.permission.RECORD_AUDIO)
                                    if (!locOk) {
                                        add(android.Manifest.permission.ACCESS_FINE_LOCATION)
                                        add(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                    if (!camOk) add(android.Manifest.permission.CAMERA)
                                    if (!notifOk && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                        add(android.Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }.toTypedArray()
                                if (req.isNotEmpty()) {
                                    runtimePermLauncher.launch(req)
                                } else {
                                    openAppDetailsSettings()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = Color(0xFF0F172A)
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Text("Conceder Permisos *", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = { openAppDetailsSettings() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ajustes App *", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScrollableOrganizedMenu(
    theme: AppThemeStyle,
    tabs: List<AppMenuTab>,
    onSelectTab: (AppMenuTab) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredTabs = remember(tabs, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) tabs
        else tabs.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.shortLabel.contains(q, ignoreCase = true)
        }
    }

    val controlNames = setOf("INICIO", "FILTROS_AR", "FILTROS", "VOZ", "ZONA_FRIA", "DIAGNOSTICO")
    val bubbleNames = setOf("BURBUJA", "MENSAJES", "TEMAS", "EVIDENCIA")

    val controlTabs = remember(filteredTabs) { filteredTabs.filter { it.name in controlNames } }
    val bubbleTabs = remember(filteredTabs) { filteredTabs.filter { it.name in bubbleNames } }
    val assignedNames = remember(controlTabs, bubbleTabs) {
        (controlTabs + bubbleTabs).map { it.name }.toSet()
    }
    val otherTabs = remember(filteredTabs, assignedNames) { filteredTabs.filter { it.name !in assignedNames } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DashPilotAuto • Menú",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "${filteredTabs.size} de ${tabs.size} módulos disponibles",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = theme.elevatedSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.borderColor)
                ) {
                    Text(
                        text = theme.title,
                        color = theme.primaryAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Buscar módulo (ej. Burbuja, Voz, Filtros, Temas...)",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                },
                leadingIcon = {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Buscar",
                        tint = theme.primaryAccent
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        androidx.compose.material3.IconButton(onClick = { searchQuery = "" }) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Limpiar búsqueda",
                                tint = theme.textSecondary
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedContainerColor = theme.cardSurface,
                    unfocusedContainerColor = theme.cardSurface,
                    focusedBorderColor = theme.primaryAccent,
                    unfocusedBorderColor = theme.borderColor
                ),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filteredTabs.isEmpty()) {
            item {
                Text(
                    text = "No se encontraron módulos para \"$searchQuery\".",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }

        if (controlTabs.isNotEmpty()) {
            item {
                MenuSectionHeader("Operación, Filtros y Automatización", theme)
            }
            items(controlTabs.chunked(2)) { pair ->
                MenuPairRow(pair = pair, theme = theme, onSelectTab = onSelectTab)
            }
        }

        if (bubbleTabs.isNotEmpty()) {
            item {
                MenuSectionHeader("Burbuja, Mensajes, Temas y Evidencia", theme)
            }
            items(bubbleTabs.chunked(2)) { pair ->
                MenuPairRow(pair = pair, theme = theme, onSelectTab = onSelectTab)
            }
        }

        if (otherTabs.isNotEmpty()) {
            item {
                MenuSectionHeader("Historial, Portones y Sistema", theme)
            }
            items(otherTabs.chunked(2)) { pair ->
                MenuPairRow(pair = pair, theme = theme, onSelectTab = onSelectTab)
            }
        }
    }
}

@Composable
private fun MenuSectionHeader(title: String, theme: AppThemeStyle) {
    Text(
        text = title,
        color = theme.secondaryAccent,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun MenuPairRow(
    pair: List<AppMenuTab>,
    theme: AppThemeStyle,
    onSelectTab: (AppMenuTab) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        pair.forEach { tab ->
            val hasNewBadge = com.dashpilotauto.app.data.AppPrefs.hasNewFeaturesForTab(tab.name)
            androidx.compose.material3.Card(
                onClick = {
                    com.dashpilotauto.app.data.AppPrefs.markTabNewFeaturesSeen(tab.name)
                    onSelectTab(tab)
                },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(theme.cardCornerDp.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = theme.cardSurface),
                border = androidx.compose.foundation.BorderStroke(
                    if (hasNewBadge) 1.5.dp else theme.borderWidthDp.dp,
                    if (hasNewBadge) Color(0xFFEF4444) else theme.borderColor
                ),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.title,
                            tint = theme.primaryAccent,
                            modifier = Modifier.size(24.dp)
                        )
                        if (hasNewBadge) {
                            Text(
                                text = "*",
                                color = Color(0xFFEF4444),
                                fontWeight = FontWeight.Black,
                                fontSize = 20.sp
                            )
                        }
                    }
                    Text(
                        text = tab.title,
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                }
            }
        }
        if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

