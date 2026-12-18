package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.util.ApkReleaseInfo
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import java.util.Locale

private enum class AppMenuTab(
    val title: String,
    val shortLabel: String,
    val icon: ImageVector
) {
    INICIO("Inicio", "Inicio", Icons.Rounded.Home),
    FILTROS_AR("Filtros y AR", "Filtros", Icons.Rounded.Tune),
    TIENDA("Tienda", "Tienda", Icons.Rounded.Storefront),
    MENSAJES("Mensajes", "Mensajes", Icons.Rounded.ChatBubble),
    HISTORIAL("Historial", "Historial", Icons.Rounded.History),
    USUARIOS("Usuarios", "Usuarios", Icons.Rounded.People),
    BURBUJA("Burbuja", "Burbuja", Icons.Rounded.BubbleChart),
    PAQUETES("Paquetes", "Paquetes", Icons.Rounded.Apps),
    TEMAS("Temas", "Temas", Icons.Rounded.Palette),
    UPDATES("Updates", "Updates", Icons.Rounded.SystemUpdate),
    PORTONES("Portones", "Portones", Icons.Rounded.Key),
    VOZ("Voz", "Voz", Icons.Rounded.Mic)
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
    var newTileTab by remember { mutableStateOf("TIENDA") }
    var newTileIcon by remember { mutableStateOf("store") }

    fun resolveTab(key: String): AppMenuTab {
        val all = enumValues<AppMenuTab>()
        val k = key.trim().uppercase()
        all.firstOrNull { it.name.equals(k, ignoreCase = true) }?.let { return it }
        val aliases = when (k) {
            "TIENDA", "STORE", "BLACKLIST", "LISTA_NEGRA" -> listOf("TIENDA", "FILTROS_AR")
            "UPDATES" -> listOf("UPDATES", "UPDATE", "AJUSTES", "SETTINGS")
            "BURBUJA" -> listOf("BURBUJA", "BUBBLE", "FILTROS_AR")
            "FILTROS" -> listOf("FILTROS_AR", "INICIO")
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
        "store" -> Icons.Rounded.Storefront
        "update" -> Icons.Rounded.SystemUpdate
        "bubble" -> Icons.Rounded.BubbleChart
        "msg" -> Icons.Rounded.Chat
        "history" -> Icons.Rounded.History
        "users" -> Icons.Rounded.People
        "packages" -> Icons.Rounded.Apps
        "themes" -> Icons.Rounded.Palette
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
            Text("Menú 3x3 (Incluye Tienda y Updates)", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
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
                        label = { Text("Nombre del cuadro (ej. Tienda)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("TIENDA" to "Tienda", "UPDATES" to "Updates", "BURBUJA" to "Burbuja", "HISTORIAL" to "Caja").forEach { (k, lbl) ->
                            Button(
                                onClick = { newTileTab = k },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (newTileTab == k) theme.primaryAccent else theme.elevatedSurface)
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("store" to "Ícono Tienda", "update" to "Ícono Update", "bubble" to "Ícono Burbuja", "pin" to "Ícono PIN").forEach { (ic, lbl) ->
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
                                val title = newTileName.trim().ifBlank { "Tienda" }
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
private fun NetTelemetryBridgeCard(
    theme: AppThemeStyle,
    acceptedSum: Double,
    expensesSum: Double,
    totalMiles: Double,
    onOpenPortones: () -> Unit
) {
    val context = LocalContext.current
    val trueNet = (acceptedSum - expensesSum).coerceAtLeast(0.0)
    val irsEst = totalMiles * 0.70
    val latestPin = remember(context) {
        DashPilotAdvancedStore.getAllSavedGatePins(context).firstOrNull()
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Telemetría Neta Estimada",
                    color = Color(0xFF38BDF8),
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
                Text(
                    text = "$${String.format(Locale.US, "%.2f", trueNet)}",
                    color = Color(0xFF4ADE80),
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp
                )
            }
            Text(
                text = "Gastos/Gas: -$${String.format(Locale.US, "%.2f", expensesSum)} • Millas: ${String.format(Locale.US, "%.1f", totalMiles)} mi • IRS est.: $${String.format(Locale.US, "%.2f", irsEst)}",
                color = theme.textSecondary,
                fontSize = 11.sp
            )
            if (latestPin != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(theme.elevatedSurface)
                        .clickable {
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("PIN", latestPin.pinCode))
                            }
                            Toast.makeText(context, "PIN ${latestPin.pinCode} copiado", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Último portón: ${latestPin.displayAddress} (${latestPin.pinCode})",
                        color = theme.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Bóveda →",
                        color = theme.secondaryAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onOpenPortones() }
                    )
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

    var activeTab by remember { mutableStateOf<AppMenuTab?>(null) }
    BackHandler(enabled = activeTab != null) { activeTab = null }

    val bubbleEnabled by AppPrefs.bubbleEnabledFlow.collectAsState()
    val botPaused by AppPrefs.botPausedFlow.collectAsState()
    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val savedSnapshots by AppPrefs.savedBubbleSnapshots.collectAsState()
    val historyList by AppPrefs.historyRecords.collectAsState()
    val manualExpenses by AppPrefs.manualExpensesAndWearFlow.collectAsState()
    val theme by AppPrefs.themeStyleFlow.collectAsState()
    val masterActive by AppPrefs.masterAppActiveFlow.collectAsState()

    val acceptedRecords = remember(historyList) { historyList.filter { it.accepted } }
    val acceptedSum = remember(acceptedRecords) { acceptedRecords.sumOf { it.payout } }
    val rejectedSum = remember(historyList) { historyList.filter { !it.accepted }.sumOf { it.payout } }
    val acceptedCount = acceptedRecords.size
    val rejectedCount = remember(historyList) { historyList.count { !it.accepted } }
    val totalMiles = remember(acceptedRecords) { acceptedRecords.sumOf { it.miles } }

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
                Surface(
                    onClick = { activeTab = null },
                    shape = RoundedCornerShape(12.dp),
                    color = theme.elevatedSurface,
                    border = BorderStroke(1.dp, theme.borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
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
                                text = "DashPilotAuto • v3.24.5 (${BuildConfig.VERSION_NAME})",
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

                item {
                    SummaryTotalsBanner(
                        theme = theme,
                        acceptedSum = acceptedSum,
                        rejectedSum = rejectedSum,
                        acceptedCount = acceptedCount,
                        rejectedCount = rejectedCount
                    )
                }

                item {
                    NetTelemetryBridgeCard(
                        theme = theme,
                        acceptedSum = acceptedSum,
                        expensesSum = manualExpenses,
                        totalMiles = totalMiles,
                        onOpenPortones = { activeTab = AppMenuTab.PORTONES }
                    )
                }

                item { RequiredPermissionsSetupCard(theme) }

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
                                    Text("Burbuja flotante movible", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (bubbleEnabled) "Activa • Orden y Mensajes rápidos" else "Desactivada",
                                        color = if (bubbleEnabled) Color(0xFF4ADE80) else Color(0xFFF87171),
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
                                    Text("Pausar autoclick", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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

            AppMenuTab.TIENDA -> {
                item { StoreBlacklistTabScreen(theme) }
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

            AppMenuTab.HISTORIAL -> {
                item { HistoryTabSection(theme) }
            }

            AppMenuTab.UPDATES -> {
                item { UpdatesTabSection(theme) }
            }

            AppMenuTab.PORTONES -> {
                item { PortonesTabSection(theme) }
            }

            AppMenuTab.VOZ -> {
                item { VozTabSection(theme) }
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
            Text("Control Voz vs. Autoclick Automático", color = theme.primaryAccent, fontWeight = FontWeight.Black, fontSize = 13.sp)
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
                Text("Vibración al ejecutar comando de voz", color = theme.textPrimary, fontSize = 12.sp)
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
    val totalProcessed = acceptedSum + rejectedSum
    val acceptanceRatePct = if (totalProcessed > 0.0) ((acceptedSum / totalProcessed) * 100.0).toInt().coerceIn(0, 100) else 0

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF052E16)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .border(1.5.dp, Color(0xFF22C55E), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "ACUMULADO ($acceptedCount)",
                        color = Color(0xFF4ADE80),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "$${"%.2f".format(acceptedSum)}",
                        color = Color(0xFF22C55E),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Órdenes aceptadas",
                        color = Color(0xFF86EFAC),
                        fontSize = 10.sp
                    )
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF450A0A)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .border(1.5.dp, Color(0xFFEF4444), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "RECHAZADAS ($rejectedCount)",
                        color = Color(0xFFF87171),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "$${"%.2f".format(rejectedSum)}",
                        color = Color(0xFFEF4444),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "Órdenes rechazadas",
                        color = Color(0xFFFCA5A5),
                        fontSize = 10.sp
                    )
                }
            }
        }

        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, theme.borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Balance total evaluado: $${"%.2f".format(totalProcessed)}",
                    color = theme.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Efectividad: $acceptanceRatePct%",
                    color = theme.secondaryAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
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
                .size(104.dp)
                .border(4.dp, circleBorder, CircleShape)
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
                    modifier = Modifier.size(32.dp)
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
    var manifestUrl by remember { mutableStateOf(DashPilotAdvancedStore.getSavedUpdateManifestUrl(context)) }
    var checking by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Versión instalada: v3.24.5 (${BuildConfig.VERSION_NAME})") }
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
                                    "Instalada: v3.24.5 (${BuildConfig.VERSION_NAME}) → Nueva: v${info.latestVersionName} (${info.latestVersionCode})"
                                } else {
                                    "Actualizada en v3.24.5 (${BuildConfig.VERSION_NAME}) • Remoto: v${info.latestVersionName} (${info.latestVersionCode})"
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
                                        statusText = "Descargando v${rel.latestVersionName} y lanzando instalador..."
                                        com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(
                                            context = context,
                                            apkUrl = rel.apkUrl,
                                            versionName = rel.latestVersionName,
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
            Text("Bóveda de Portones / PIN y Tiendas", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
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
                        if (editingKey != null) "Actualizar Código" else "Guardar PIN / Código",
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
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("PIN", item.pinCode))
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
                                    Text("Editar", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                                    Text("Eliminar", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
private fun VozTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    val enabled = AppPrefs.voiceCommandsEnabled
    val localeTag = AppPrefs.voiceLocaleTag
    val lastText = com.dashpilotauto.app.service.VoiceCommandController.lastRecognizedText
    val lastCmd = com.dashpilotauto.app.service.VoiceCommandController.lastTriggeredCommand

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
        shape = RoundedCornerShape(16.dp)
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
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        AppPrefs.voiceCommandsEnabled = it
                        if (!it) com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Activar / desactivar comandos individuales", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            listOf(
                Triple("Voz: Aceptar oferta", AppPrefs.voiceCmdAcceptEnabled) { v: Boolean -> AppPrefs.voiceCmdAcceptEnabled = v },
                Triple("Voz: Rechazar oferta", AppPrefs.voiceCmdRejectEnabled) { v: Boolean -> AppPrefs.voiceCmdRejectEnabled = v },
                Triple("Voz: Enviar llegada", AppPrefs.voiceCmdArrivalEnabled) { v: Boolean -> AppPrefs.voiceCmdArrivalEnabled = v },
                Triple("Voz: Pausar autoclick", AppPrefs.voiceCmdPauseEnabled) { v: Boolean -> AppPrefs.voiceCmdPauseEnabled = v },
                Triple("Voz: Escanear pantalla", AppPrefs.voiceCmdScanEnabled) { v: Boolean -> AppPrefs.voiceCmdScanEnabled = v },
                Triple("Confirmación auditiva (TTS)", AppPrefs.voiceTtsConfirmationEnabled) { v: Boolean -> AppPrefs.voiceTtsConfirmationEnabled = v },
                Triple("Voz: Leer oferta (TTS)", AppPrefs.voiceCmdReadOfferEnabled) { v: Boolean -> AppPrefs.voiceCmdReadOfferEnabled = v },
                Triple("Voz: Reanudar autoclick", AppPrefs.voiceCmdResumeEnabled) { v: Boolean -> AppPrefs.voiceCmdResumeEnabled = v }
            ).forEach { (label, stateVal, onChange) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(label, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    ThemedSwitch(checked = stateVal, onCheckedChange = onChange, theme = theme)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    val prevTts = AppPrefs.voiceTtsConfirmationEnabled
                    AppPrefs.voiceTtsConfirmationEnabled = true
                    com.dashpilotauto.app.voice.VoiceCommandEngine.speakConfirmation(
                        context = context,
                        messageEs = "Prueba de voz activa en DashPilotAuto",
                        messageEn = "Voice confirmation test active in DashPilotAuto"
                    )
                    if (!prevTts) {
                        AppPrefs.voiceTtsConfirmationEnabled = false
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = theme.primaryAccent,
                    contentColor = Color.White
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Probar audio TTS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text("Idioma de reconocimiento", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("es-US" to "Español", "en-US" to "English").forEach { (tag: String, label: String) ->
                    val selected = localeTag == tag
                    Button(
                        onClick = { AppPrefs.voiceLocaleTag = tag },
                        colors = ButtonDefaults.buttonColors(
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
                Button(
                    onClick = {
                        if (AppPrefs.voiceCommandsEnabled) {
                            com.dashpilotauto.app.service.VoiceCommandController.startListening(context, localeTag)
                            Toast.makeText(context, "Escuchando comando de voz...", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Activa primero los comandos de voz", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escuchar voz", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                        Toast.makeText(context, "Micrófono detenido", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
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
private fun RequiredPermissionsSetupCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val runtimePermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val accessibilityOk = remember(refreshTick) {
        val enabled = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        enabled.contains(context.packageName, ignoreCase = true)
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
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val camOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(refreshTick) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
    }

    val statusItems = listOf(
        "Accesibilidad" to accessibilityOk,
        "Burbuja" to overlayOk,
        "Micrófono" to micOk,
        "GPS" to locOk,
        "Cámara" to camOk,
        "Notificaciones" to notifOk
    )
    val totalGranted = statusItems.count { it.second }
    val allReady = totalGranted == statusItems.size

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (allReady) Color(0xFF052E16) else Color(0xFF2A090D)
        ),
        border = BorderStroke(
            1.6.dp,
            if (allReady) Color(0xFF22C55E) else Color(0xFFEF4444)
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (allReady) "Servicios y Permisos: Verificados" else "Verificación Pendiente (Inactivos en Rojo)",
                        color = if (allReady) Color(0xFF4ADE80) else Color(0xFFF87171),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "$totalGranted / ${statusItems.size} activos • Se marcan en rojo hasta activarse",
                        color = if (allReady) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
                        fontSize = 11.sp
                    )
                }
                TextButton(onClick = { refreshTick++ }) {
                    Text("Verificar", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            statusItems.chunked(3).forEach { rowItems ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    rowItems.forEach { (label, active) ->
                        val chipBg = if (active) Color(0xFF14532D) else Color(0xFF7F1D1D)
                        val chipBorder = if (active) Color(0xFF22C55E) else Color(0xFFEF4444)
                        val chipText = if (active) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                        Surface(
                            color = chipBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, chipBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            val statusMark = if (active) "✓" else "✕"
                            Text(
                                text = "$statusMark $label",
                                color = chipText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (!allReady) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!accessibilityOk) {
                        Button(
                            onClick = {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFDC2626),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Activar Accesibilidad", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                    if (!overlayOk) {
                        Button(
                            onClick = {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:${context.packageName}")
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFDC2626),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Activar Burbuja", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }

                if (!micOk || !locOk || !camOk || !notifOk) {
                    Button(
                        onClick = {
                            val req = buildList {
                                if (!micOk) add(android.Manifest.permission.RECORD_AUDIO)
                                if (!locOk) add(android.Manifest.permission.ACCESS_FINE_LOCATION)
                                if (!camOk) add(android.Manifest.permission.CAMERA)
                                if (!notifOk && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    add(android.Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            if (req.isNotEmpty()) runtimePermLauncher.launch(req)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Activar Permisos Pendientes (Micrófono, GPS, Cámara, Notif.)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text(
                text = "DashPilotAuto • Menú v3.24.5",
                color = theme.textPrimary,
                fontWeight = FontWeight.Black,
                fontSize = 20.sp
            )
        }
        items(tabs.chunked(2)) { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { tab ->
                    Card(
                        onClick = { onSelectTab(tab) },
                        shape = RoundedCornerShape(theme.cardCornerDp.dp),
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        border = BorderStroke(theme.borderWidthDp.dp, theme.borderColor),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(tab.icon, contentDescription = tab.title, tint = theme.primaryAccent, modifier = Modifier.size(22.dp))
                            Text(tab.title, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}