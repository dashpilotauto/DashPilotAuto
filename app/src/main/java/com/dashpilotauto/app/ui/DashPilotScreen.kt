package com.dashpilotauto.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.foundation.layout.height
import androidx.compose.animation.core.animateFloat
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleLiveOfferState
import com.dashpilotauto.app.service.VoiceCommandController
import com.dashpilotauto.app.util.ApkReleaseInfo
import com.dashpilotauto.app.util.DashPilotAdvancedStore
import com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.VoiceCommandEngine
import java.util.Locale

private enum class AppMenuTab(
    val title: String,
    val shortLabel: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
) {
    INICIO("Inicio", "Inicio", "Estado maestro, burbuja y permisos", Icons.Rounded.Home, Color(0xFF22C55E)),
    FILTROS_AR("Filtros y AR", "Filtros", "$/mi, $/h, stacks, capas y delays", Icons.Rounded.Tune, Color(0xFF38BDF8)),
    TIENDA("Tienda", "Tienda", "Lista negra y bloqueo automático", Icons.Rounded.Storefront, Color(0xFFEF4444)),
    MENSAJES("Mensajes", "Mensajes", "Etapas automáticas y textos rápidos", Icons.Rounded.ChatBubble, Color(0xFF60A5FA)),
    HISTORIAL("Historial", "Historial", "Ganancias, metas, gastos y analítica", Icons.Rounded.History, Color(0xFF4ADE80)),
    USUARIOS("Usuarios", "Usuarios", "Clientes, viviendas y códigos", Icons.Rounded.People, Color(0xFF818CF8)),
    BURBUJA("Burbuja", "Burbuja", "HUD, escalas, tonos y 10 min", Icons.Rounded.BubbleChart, Color(0xFF00E5FF)),
    PAGOS("Pagos PRO", "PRO", "Licencia, planes y 3 días gratis", Icons.Rounded.Star, Color(0xFF22C55E)),
    PAQUETES("Paquetes", "Paquetes", "DoorDash, simuladores y extras", Icons.Rounded.Apps, Color(0xFFF59E0B)),
    TEMAS("Temas", "Temas", "Paletas y despliegue de burbuja", Icons.Rounded.Palette, Color(0xFFC084FC)),
    UPDATES("Updates", "Updates", "Descarga e instalación APK", Icons.Rounded.SystemUpdate, Color(0xFF34D399)),
    PORTONES("Portones", "Portones", "Bóveda de PINs y tiendas", Icons.Rounded.Key, Color(0xFFFACC15)),
    VOZ("Voz", "Voz", "Comandos manos libres y TTS", Icons.Rounded.Mic, Color(0xFF10B981))
}

private enum class MenuLayoutMode { NOKIA_GRID_3X3, NOKIA_LIST_CLASSIC }

@Composable
private fun NokiaSignalBars(active: Boolean, barColor: Color) {
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(14.dp)
    ) {
        listOf(5.dp, 8.dp, 11.dp, 14.dp).forEachIndexed { idx, h ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h)
                    .background(
                        color = if (active || idx < 2) barColor else barColor.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(1.dp)
                    )
            )
        }
    }
}

@Composable
private fun NokiaSoftkeysBar(
    leftLabel: String,
    centerLabel: String,
    rightLabel: String,
    accent: Color,
    bgColor: Color,
    textColor: Color,
    onLeft: () -> Unit,
    onCenter: () -> Unit,
    onRight: () -> Unit
) {
    Surface(
        color = bgColor,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = leftLabel,
                color = textColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onLeft() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
            Surface(
                color = accent.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, accent),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.clickable { onCenter() }
            ) {
                Text(
                    text = centerLabel,
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
            Text(
                text = rightLabel,
                color = textColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { onRight() }
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
    }
}

@Composable
private fun SectionBlockCard(
    theme: AppThemeStyle,
    title: String,
    accent: Color = theme.primaryAccent,
    icon: ImageVector? = null,
    badgeText: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(theme.cardCornerDp.dp),
        border = BorderStroke(theme.borderWidthDp.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (icon != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = title,
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!badgeText.isNullOrBlank()) {
                    Surface(
                        color = accent.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = badgeText,
                            color = accent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = theme.borderColor.copy(alpha = 0.45f))
            content()
        }
    }
}

@Composable
private fun Editable3x3MenuGrid(
    theme: AppThemeStyle,
    selectedTab: AppMenuTab,
    onSelectTab: (AppMenuTab) -> Unit
) {
    val context = LocalContext.current

    val otaState by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkForUpdatesOnLaunch(context)
    }
    val pendingOta = otaState.updateAvailable
    if (pendingOta != null && otaState.showModal) {
        AlertDialog(
            onDismissRequest = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.dismissModal() },
            containerColor = Color(0xFF0F172A),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E8F0),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("🚀 Nueva actualización disponible", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color(0xFF38BDF8))
                    Text(
                        "v${otaState.installedVersionName}  →  v${pendingOta.versionName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF4ADE80)
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pendingOta.changelog.take(5).forEach { line ->
                        Text("• $line", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    }
                    if (otaState.isDownloading) {
                        LinearProgressIndicator(
                            progress = { otaState.progress },
                            color = Color(0xFF38BDF8),
                            trackColor = Color(0xFF1E293B),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (otaState.statusMessage.isNotBlank()) {
                        Text(otaState.statusMessage, fontSize = 11.5.sp, color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold)
                    }
                    if (otaState.errorMessage.isNotBlank()) {
                        Text(otaState.errorMessage, fontSize = 11.5.sp, color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                if (otaState.downloadCompleted) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.installDownloadedApk(context) }
                    ) {
                        Text("📲 Instalar actualización", color = Color.White, fontWeight = FontWeight.Black)
                    }
                } else {
                    Button(
                        enabled = !otaState.isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.downloadUpdate(context) }
                    ) {
                        Text(if (otaState.isDownloading) "Descargando ${(otaState.progress * 100).toInt()}%" else "⬇️ Actualizar ahora", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (!pendingOta.forceUpdate && !otaState.isDownloading) {
                    TextButton(onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.dismissModal() }) {
                        Text("Más tarde", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }
    var tiles by remember { mutableStateOf(DashPilotAdvancedStore.getCustomGridTiles(context)) }
    var editingGrid by remember { mutableStateOf(false) }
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

    SectionBlockCard(
        theme = theme,
        title = "Accesos Rápidos 3×3",
        accent = theme.secondaryAccent,
        icon = Icons.Rounded.GridView,
        badgeText = "${tiles.size} tiles"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Personaliza atajos sin perder ninguna pestaña",
                color = theme.textSecondary,
                fontSize = 11.sp,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = { editingGrid = !editingGrid },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp), tint = theme.primaryAccent)
                Spacer(Modifier.width(4.dp))
                Text(if (editingGrid) "Listo" else "Editar 3×3", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                            color = if (active) target.accent.copy(alpha = 0.25f) else theme.elevatedSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(
                                if (active) 1.6.dp else 1.dp,
                                if (active) target.accent else theme.borderColor
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSelectTab(target) }
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(resolveIcon(tile.iconKey), contentDescription = tile.label, tint = if (active) target.accent else theme.textPrimary, modifier = Modifier.size(20.dp))
                                Text(tile.label, color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (editingGrid) {
            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, theme.borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Agregar o ajustar cuadro en 3×3", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                colors = ButtonDefaults.buttonColors(containerColor = if (newTileTab == k) theme.primaryAccent else theme.cardSurface)
                            ) { Text(lbl, fontSize = 10.sp, color = theme.textPrimary) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("store" to "Ícono Tienda", "update" to "Ícono Update", "bubble" to "Ícono Burbuja", "pin" to "Ícono PIN").forEach { (ic, lbl) ->
                            Button(
                                onClick = { newTileIcon = ic },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (newTileIcon == ic) Color(0xFF16A34A) else theme.cardSurface)
                            ) { Text(lbl, fontSize = 9.sp, color = theme.textPrimary) }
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
                        ) { Text("Restaurar", fontSize = 11.sp, color = theme.textSecondary) }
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

    SectionBlockCard(
        theme = theme,
        title = "Telemetría Neta Estimada",
        accent = Color(0xFF38BDF8),
        icon = Icons.Rounded.Insights,
        badgeText = "$${String.format(Locale.US, "%.2f", trueNet)}"
    ) {
        Text(
            text = "Gastos/Gas: -$${String.format(Locale.US, "%.2f", expensesSum)} • Millas: ${String.format(Locale.US, "%.1f", totalMiles)} mi • IRS est.: $${String.format(Locale.US, "%.2f", irsEst)}",
            color = theme.textSecondary,
            fontSize = 11.sp
        )
        if (latestPin != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(theme.elevatedSurface)
                    .clickable {
                        runCatching {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("PIN", latestPin.pinCode))
                        }
                        Toast.makeText(context, "PIN ${latestPin.pinCode} copiado", Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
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

// FASE_13_UNIFIED_MENU: one navigation shell, no classic-menu detour.
private enum class ProArea(val label: String, val icon: ImageVector) {
    HOME("Inicio", Icons.Rounded.Home),
    OFFERS("Ofertas", Icons.Rounded.Bolt),
    DELIVERY("Entregas", Icons.Rounded.Navigation),
    ACTIVITY("Actividad", Icons.Rounded.History),
    SETTINGS("Ajustes", Icons.Rounded.Tune)
}

private enum class ProPage(
    val area: ProArea, val title: String, val detail: String, val icon: ImageVector
) {
    FILTERS(ProArea.OFFERS, "Filtros y AR", "Rentabilidad, aceptación y reglas inteligentes", Icons.Rounded.Tune),
    PAGOS(ProArea.SETTINGS, "Pagos PRO", "Licencia, planes Stripe y 3 días gratis", Icons.Rounded.Star),
    WALLET(ProArea.SETTINGS, "Wallet & Tienda", "Saldo USD, DP Tokens, pases, regalos y P2P", Icons.Rounded.AccountBalanceWallet),
    CUENTA(ProArea.SETTINGS, "Mi Cuenta", "Registro, inicio de sesión y respaldo", Icons.Rounded.Person),
    RANKED(ProArea.ACTIVITY, "Ranked Global", "Top drivers, insignias y jerarquías", Icons.Rounded.EmojiEvents),
    STORES(ProArea.OFFERS, "Restaurantes", "Lista negra y preferencias", Icons.Rounded.Storefront),
    ORDER_ASSIST(ProArea.OFFERS, "Asistente de Órdenes", "Velocidad de tiendas, horarios rentables y vuelta a casa", Icons.Rounded.DirectionsCar),
    PROMOS(ProArea.OFFERS, "Promociones y Peak Pay", "Seguimiento diario y recordatorios previos", Icons.Rounded.LocalOffer),
    OFFER_LAB(ProArea.OFFERS, "Laboratorio de ofertas", "Prueba de lectura y filtros", Icons.Rounded.Science),
    ROUTES(ProArea.DELIVERY, "Route Intelligence PRO", "Indicaciones, retrasos y ruta actual", Icons.Rounded.Navigation),
    MESSAGES(ProArea.DELIVERY, "Mensajes y plantillas", "Siete etapas, textos rápidos y configuración", Icons.Rounded.ChatBubble),
    STAGES(ProArea.DELIVERY, "Delivery Intelligence", "Detección de etapas y diagnóstico del chat", Icons.Rounded.Layers),
    CLIENTS(ProArea.DELIVERY, "Clientes", "Perfiles y direcciones", Icons.Rounded.People),
    GATES(ProArea.DELIVERY, "Códigos de acceso", "Portones y bóveda de PINs", Icons.Rounded.Key),
    SUMMARY(ProArea.ACTIVITY, "Resumen y ganancias", "Metas diarias, métricas y finanzas", Icons.Rounded.Bolt),
    GAMIFICATION(ProArea.ACTIVITY, "Niveles y Diamantes", "Puntos XP, misiones diarias y rangos", Icons.Rounded.EmojiEvents),
    MOTIVATION(ProArea.ACTIVITY, "Motivación y Retos", "Ruleta, cofres, retos relámpago y planificador", Icons.Rounded.AutoAwesome),
    PROTECTION(ProArea.ACTIVITY, "Protección y Multi-App", "Evidencia GPS, mantenimiento del auto y resumen multi-app", Icons.Rounded.Shield),
    HISTORY(ProArea.ACTIVITY, "Historial", "Pedidos y gastos registrados", Icons.Rounded.History),
    AUTOMATION_PRO(ProArea.ACTIVITY, "Automatización PRO", "Pausa toque humano, pulso visual y rutas", Icons.Rounded.Bolt),
    TAP_EFFECTS(ProArea.ACTIVITY, "Efectos de Pulsación", "Estilos, colores y sonidos del autoclick", Icons.Rounded.AutoAwesome),
    READINGS(ProArea.ACTIVITY, "Lecturas guardadas", "Capturas de datos de la burbuja", Icons.Rounded.Bookmarks),
    BUBBLE(ProArea.SETTINGS, "Burbuja flotante", "Tamaño, diseño y auto-ocultar", Icons.Rounded.BubbleChart),
    VOICE(ProArea.SETTINGS, "Voice Studio PRO", "Narración, comandos y audio", Icons.Rounded.Mic),
    THEMES(ProArea.SETTINGS, "Apariencia", "Temas y paletas", Icons.Rounded.Palette),
    PACKAGES(ProArea.SETTINGS, "Aplicaciones compatibles", "Paquetes permitidos y simulador", Icons.Rounded.Apps),
    PERMISSIONS(ProArea.SETTINGS, "Permisos", "Accesibilidad y permisos del dispositivo", Icons.Rounded.VerifiedUser),
    DIAGNOSTICS(ProArea.SETTINGS, "Diagnóstico PRO", "Servicios, estabilidad y memoria", Icons.Rounded.CheckCircle),
    UPDATES(ProArea.SETTINGS, "Actualizaciones", "Instalación y gestión de versiones", Icons.Rounded.SystemUpdate)
}

@Composable
fun DashPilotScreen(
    onOpenAccessibilitySettings: () -> Unit,
    onToggleBubbleService: (Boolean) -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(context) { AppPrefs.init(context) }
    val authUi by com.dashpilotauto.app.billing.AuthManager.state.collectAsState()
    val licenseUi by com.dashpilotauto.app.billing.LicenseManager.state.collectAsState()
    val accountRemoteFeatures by com.dashpilotauto.app.billing.RemoteFeatureManager.features.collectAsState()
    // NAVIGATION_STATE_FIX: conservar la pantalla mientras se verifica la cuenta.
    var area by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(ProArea.HOME) }
    var page by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<ProPage?>(null) }
    var search by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.billing.AuthManager.init(context)
        com.dashpilotauto.app.billing.LicenseManager.initAndSync(context)
        var tickCount = 0
        while (true) {
            kotlinx.coroutines.delay(5000L)
            com.dashpilotauto.app.billing.LicenseManager.checkExpirationTick()
            tickCount++
            if (tickCount % 3 == 0) {
                com.dashpilotauto.app.billing.RemoteFeatureManager.loadCached(context)
                com.dashpilotauto.app.billing.AuthManager.syncProfileInBackground(context)
                com.dashpilotauto.app.billing.LicenseManager.refreshFromServer(context)
                com.dashpilotauto.app.billing.AuthManager.fetchAppConfig(context)
            }
        }
    }
    com.dashpilotauto.app.billing.GlobalAnnouncementDialog()
    var navigationWasLoggedIn by remember { mutableStateOf(authUi.isLoggedIn) }
    LaunchedEffect(authUi.isLoggedIn) {
        if (!authUi.isLoggedIn && navigationWasLoggedIn) {
            area = ProArea.HOME
            page = null
            search = ""
        }
        navigationWasLoggedIn = authUi.isLoggedIn
        if (authUi.isLoggedIn) {
            com.dashpilotauto.app.billing.AntiCheatGuard.runCheck(context)
        }
    }
    val isTempBlockedNow = authUi.tempBlockedUntilMs > System.currentTimeMillis()
    LaunchedEffect(authUi.isPermanentlyBlocked, isTempBlockedNow) {
        if (authUi.isPermanentlyBlocked || isTempBlockedNow) {
            com.dashpilotauto.app.data.DashPilotStateHolder.setAutoPilotEnabled(false)
            try {
                context.stopService(android.content.Intent(context, com.dashpilotauto.app.service.FloatingOfferBubbleService::class.java))
            } catch (_: Exception) {}
        }
    }
    if (authUi.isPermanentlyBlocked || isTempBlockedNow) {
        com.dashpilotauto.app.billing.AccountBlockedScreen(
            isPermanent = authUi.isPermanentlyBlocked,
            blockedUntilMs = authUi.tempBlockedUntilMs,
            reason = authUi.banReason.ifBlank { authUi.error ?: "" },
            onRetrySync = { com.dashpilotauto.app.billing.AuthManager.syncProfileInBackground(context) },
            onLogout = { com.dashpilotauto.app.billing.AuthManager.logout(context) }
        )
        return
    }
    if (!authUi.isLoggedIn) {
        com.dashpilotauto.app.billing.AuthScreen(scrollable = true)
        return
    }
    val hasAccountAccess = authUi.isMainAdmin || (licenseUi.activeTier != com.dashpilotauto.app.billing.LicenseTier.NONE && licenseUi.expiresAtMs > System.currentTimeMillis())
    val sessionGraceOk = authUi.isLoggedIn || authUi.username.isNotBlank() || authUi.email.isNotBlank()
    if (!hasAccountAccess) {
        com.dashpilotauto.app.billing.StripePaywallScreen(scrollable = true)
        return
    }
    // Saved separately from operational preferences.
    val menuPrefs = remember(context) { context.getSharedPreferences("dashpilot_pro_menu_v14", Context.MODE_PRIVATE) }
    val defaults = remember { setOf("FILTERS", "ORDER_ASSIST", "GAMIFICATION", "MOTIVATION", "PROTECTION", "PROMOS", "MESSAGES", "ROUTES", "BUBBLE", "PERMISSIONS") }
    var favorites by remember { mutableStateOf(menuPrefs.getStringSet("favorites", defaults)?.toSet() ?: defaults) }
    val searchResults = remember(search) {
        val query = search.trim()
        if (query.isBlank()) emptyList() else ProPage.entries.filter {
            normalizeProSearch(it.title + " " + it.detail + " " + it.area.label).contains(normalizeProSearch(query))
        }
    }
    val theme = rememberActiveTheme()
    val bubbleEnabled by AppPrefs.bubbleEnabledFlow.collectAsState()
    val botPaused by AppPrefs.botPausedFlow.collectAsState()
    val masterActive by AppPrefs.masterAppActiveFlow.collectAsState()
    val history by AppPrefs.historyRecords.collectAsState()
    val bubbleState by AppPrefs.bubbleState.collectAsState()
    val snapshots by AppPrefs.savedBubbleSnapshots.collectAsState()
    val expenses by AppPrefs.manualExpensesAndWearFlow.collectAsState()
    val realConfig by com.dashpilotauto.app.data.RealOperationSettings.state.collectAsState()
    LaunchedEffect(context) { com.dashpilotauto.app.data.RealOperationSettings.init(context) }
    val accepted = remember(history) { history.filter { it.accepted } }
    val acceptedSum = remember(accepted) { accepted.sumOf { it.payout } }
    val totalMiles = remember(accepted) { accepted.sumOf { it.miles } }

    fun open(target: ProPage) { search = ""; area = target.area; page = target }
    val blitzStartupCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.billing.RankedManager.fetchClansAndBlitz(blitzStartupCtx)
    }
    val notificationRoute by com.dashpilotauto.app.billing.CoreNotificationRouter.route.collectAsState()
    LaunchedEffect(notificationRoute) {
        when (notificationRoute) {
            "clans" -> {
                com.dashpilotauto.app.billing.RankedManager.requestOpenClansTab()
                open(ProPage.RANKED)
                com.dashpilotauto.app.billing.CoreNotificationRouter.handled("clans")
            }
            "membership" -> {
                open(ProPage.PAGOS)
                com.dashpilotauto.app.billing.CoreNotificationRouter.handled("membership")
            }
        }
    }
    RenewalWarningDialog(onOpenPayments = { open(ProPage.PAGOS) })
    LaunchedEffect(context) {
        VisualDesignPrefs222.init(context)
        OnboardingUxManager222.init(context)
    }
    val designPrefs222 by VisualDesignPrefs222.state.collectAsState()
    val walletUi222 by com.dashpilotauto.app.billing.WalletManager220.state.collectAsState()
    val uxCfg222 by OnboardingUxManager222.config.collectAsState()
    val uxCompletedVer222 by OnboardingUxManager222.completedVersion.collectAsState()
    val uxManualSig222 by OnboardingUxManager222.manualOpenSignal.collectAsState()
    var showOnboarding222 by remember { mutableStateOf(false) }
    val permSnap222 = remember(page, area, showOnboarding222) { OnboardingUxManager222.checkPermissions(context) }
    val palette222 = VisualDesignPrefs222.resolvePalette(theme, theme.vipStoreKey)
    val effectiveReduceMotion222 = designPrefs222.reduceMotion || VisualDesignPrefs222.isBatterySaverActive(context)
    LaunchedEffect(authUi.isLoggedIn, uxCfg222.tourVersion, uxCfg222.enabled, uxCompletedVer222) {
        if (authUi.isLoggedIn && OnboardingUxManager222.shouldAutoShow(uxCompletedVer222, uxCfg222)) {
            showOnboarding222 = true
        }
    }
    LaunchedEffect(uxManualSig222) {
        if (uxManualSig222 > 0) showOnboarding222 = true
    }
    if (showOnboarding222) {
        OnboardingTourDialog222(
            palette = palette222,
            onDismiss = { showOnboarding222 = false },
            onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            onNavigateWallet = { open(ProPage.WALLET) },
            onNavigateFilters = { open(ProPage.FILTERS) }
        )
    }
    fun back() {
        if (search.isNotEmpty()) search = ""
        else if (page != null) page = null
        else area = ProArea.HOME
    }
    BackHandler(enabled = page != null || area != ProArea.HOME || search.isNotEmpty()) { back() }

    val light = palette222.isLight
    val colors = if (light) lightColorScheme(
        primary = palette222.primaryAccent, secondary = palette222.secondaryAccent,
        background = palette222.background, surface = palette222.cardSurface,
        surfaceVariant = palette222.elevatedSurface, onSurface = palette222.textPrimary,
        onBackground = palette222.textPrimary, onSurfaceVariant = palette222.textSecondary
    ) else darkColorScheme(
        primary = palette222.secondaryAccent, secondary = palette222.primaryAccent,
        background = palette222.background, surface = palette222.cardSurface,
        surfaceVariant = palette222.elevatedSurface, onSurface = palette222.textPrimary,
        onBackground = palette222.textPrimary, onSurfaceVariant = palette222.textSecondary
    )
    val shell = shellId(theme,palette222)
    val navAtTop = shell in listOf(1,3,5,9)
    val nav: @Composable () -> Unit = {
        ShellNav(shell,palette222,area,!permSnap222.allOk,effectiveReduceMotion222) { target ->
            search = ""
            area = target
            page = null
        }
    }
    MaterialTheme(colorScheme = colors) {
        // Sin esto, el texto sin color explícito hereda negro sobre los fondos oscuros.
        CompositionLocalProvider(LocalContentColor provides palette222.textPrimary) {
        Column(Modifier.fillMaxSize().background(palette222.background).statusBarsPadding().imePadding().then(if(navAtTop) Modifier.navigationBarsPadding() else Modifier)) {
            com.dashpilotauto.app.billing.MembershipCountdownHeader(auth = authUi, license = licenseUi)
            Surface(
                color = palette222.cardSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, palette222.borderColor.copy(alpha = 0.45f)),
                shape = shellShape(shell),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (page != null) IconButton(onClick = { back() }) {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = "Volver", tint = palette222.textPrimary)
                    } else Box(
                        Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(palette222.primaryAccent.copy(alpha = 0.28f), palette222.elevatedSurface)))
                            .border(1.dp, palette222.secondaryAccent.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center
                    ) { Icon(area.icon, contentDescription = null, tint = palette222.secondaryAccent) }
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (palette222.vipTheme != null) "DashPilot PRO · ${palette222.vipTheme.title}" else "DashPilot PRO",
                            color = palette222.secondaryAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (page != ProPage.RANKED) {
                            FixedAnimatedTitle222(
                                text = page?.title ?: area.label,
                                palette = palette222,
                                fx = designPrefs222.titleFx,
                                reduceMotion = effectiveReduceMotion222,
                                fontSize = 20.sp
                            )
                        }
                    }
                    IconButton(onClick = { showOnboarding222 = true }) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "Tutorial", tint = palette222.secondaryAccent, modifier = Modifier.size(20.dp))
                    }
                    val currentPage = page
                    if (currentPage != null) {
                        val pinned = currentPage.name in favorites
                        IconButton(onClick = {
                            favorites = if (pinned) favorites - currentPage.name else favorites + currentPage.name
                            menuPrefs.edit().putStringSet("favorites", favorites.toSet()).apply()
                        }) {
                            Icon(if (pinned) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = if (pinned) "Quitar de favoritos" else "Añadir a favoritos",
                                tint = if (pinned) Color(0xFFF59E0B) else palette222.textSecondary)
                        }
                    } else Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (!masterActive || botPaused) palette222.elevatedSurface else palette222.secondaryAccent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, if (!masterActive || botPaused) palette222.borderColor else palette222.secondaryAccent.copy(alpha = 0.6f))
                    ) {
                        Text(if (!masterActive || botPaused) "En pausa" else "● Motor ON",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            color = if (!masterActive || botPaused) palette222.textSecondary else palette222.secondaryAccent,
                            fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            if(navAtTop) nav()
            if (page == null && area == ProArea.HOME) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    placeholder = { Text("Buscar funciones y ajustes") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) IconButton(onClick = { search = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                )
            }
            if (page == ProPage.SUMMARY) {
                CommandCenterProHome(
                    theme = theme,
                    history = history,
                    modifier = Modifier.weight(1f),
                    onOpenClans = {
                        com.dashpilotauto.app.billing.RankedManager.requestOpenClansTab()
                        open(ProPage.RANKED)
                    },
                    onOpenWallet = { open(ProPage.WALLET) }
                )
            } else {
                key(area, page) {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val remoteTabFeatures = page?.let { com.dashpilotauto.app.billing.RemoteFeatureManager.activeForTab(it.name, licenseUi.activeTier, accountRemoteFeatures) }.orEmpty()
                        if (remoteTabFeatures.isNotEmpty()) {
                            items(remoteTabFeatures, key = { "rf_${it.id}" }) { rf ->
                                Surface(
                                    color = theme.cardSurface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(rf.title, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                            val tagTxt = rf.badge.ifBlank { rf.minTier.uppercase() }
                                            Text(tagTxt, color = theme.primaryAccent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        }
                                        if (rf.description.isNotBlank()) {
                                            Text(rf.description, color = theme.textSecondary, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }
                        val activeCoachKey = page?.name
                        if (activeCoachKey != null) {
                            item(key = "coachmark_222_$activeCoachKey") {
                                TabCoachmarkBanner222(pageKey = activeCoachKey, palette = palette222)
                            }
                        }
                        when (page) {
                            null -> if (area == ProArea.HOME && search.isNotBlank()) {
                                if (searchResults.isEmpty()) item {
                                    Text("No encontramos funciones con esa búsqueda.", color = theme.textSecondary)
                                }
                                items(searchResults, key = { it.name }) { target ->
                                    ProMenuRow(theme, target) { open(target) }
                                }
                            } else if (area == ProArea.HOME) {
                                item(key = "home_readiness_222") {
                                    HomeOnboardingReadinessCard222(
                                        palette = palette222,
                                        permissions = permSnap222,
                                        onOpenPermissions = { open(ProPage.PERMISSIONS) },
                                        onOpenWallet = { open(ProPage.WALLET) },
                                        onOpenTutorial = { showOnboarding222 = true }
                                    )
                                }
                                item {
                                    SectionBlockCard(theme, "Control principal", theme.primaryAccent, Icons.Rounded.Tune,
                                        if (masterActive && !botPaused) "ACTIVO" else "PAUSA") {
                                        ToggleOnlyRow(theme, "Motor principal", masterActive, theme.primaryAccent) { active ->
                                            AppPrefs.setMasterAppActive(context, active)
                                            if (!active) onToggleBubbleService(false)
                                            else if (bubbleEnabled) onToggleBubbleService(true)
                                        }
                                        ToggleOnlyRow(theme, "Autoclick habilitado", !botPaused, theme.primaryAccent) {
                                            AppPrefs.setBotPaused(context, !it)
                                        }
                                        ToggleOnlyRow(theme, "Burbuja flotante", bubbleEnabled, theme.primaryAccent, onToggleBubbleService)
                                    }
                                }
                                item {
                                    if (context.packageName == "com.dashpilotauto.app") {
                                        Surface(color = theme.cardSurface, shape = RoundedCornerShape(20.dp),
                                            border = BorderStroke(1.dp, theme.borderColor)) {
                                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                RealOperationControlCard()
                                                if (realConfig.simulatorEnabled) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val launch = Intent()
                                                                .setClassName(
                                                                    "com.dashersim.pro",
                                                                    "com.dashersim.pro.MainActivity"
                                                                )
                                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

                                                            runCatching {
                                                                context.startActivity(launch)
                                                                android.util.Log.i(
                                                                    "DashPilotLaunchPRO",
                                                                    "SIM_LAUNCH_REQUESTED"
                                                                )
                                                            }.onFailure { error ->
                                                                android.util.Log.w(
                                                                    "DashPilotLaunchPRO",
                                                                    "SIM_LAUNCH_FAILED",
                                                                    error
                                                                )
                                                                Toast.makeText(
                                                                    context,
                                                                    "No se pudo abrir Dasher Sim Pro. Comprueba que esté instalado y habilitado.",
                                                                    Toast.LENGTH_LONG
                                                                ).show()
                                                            }
                                                        },
                                                        modifier = Modifier.fillMaxWidth()
                                                    ) { Text("Abrir Dasher Sim Pro") }
                                                }
                                            }
                                        }
                                    }
                                }
                                item { Text("Favoritos", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                                if (favorites.isEmpty()) item {
                                    Text("Marca la estrella de una pantalla para añadirla aquí.", color = theme.textSecondary)
                                }
                                items(ProPage.entries.filter { it.name in favorites }, key = { it.name }) { target ->
                                    ProMenuRow(theme, target) { open(target) }
                                }
                                item {
                                    SummaryTotalsBanner(theme, acceptedSum, history.filter { !it.accepted }.sumOf { it.payout },
                                        accepted.size, history.count { !it.accepted })
                                }
                            } else {
                                val groups = ProPage.entries.filter { it.area == area }.groupBy { shellGroup(it) }
                                val priority = when(area) {
                                    ProArea.ACTIVITY -> "Registros y ganancias"
                                    ProArea.SETTINGS -> if(shell in listOf(1,3,4,6,9)) "Personalización" else "Cuenta y planes"
                                    ProArea.DELIVERY -> if(shell==2 || shell==8) "Cliente y acceso" else "En ruta"
                                    else -> "Decisiones"
                                }
                                groups.keys.sortedBy { if(it==priority) 0 else 1 }.forEach { section ->
                                    item(key="section_"+section) {
                                        Text(if(shell==3 || shell==7) section.uppercase(Locale.ROOT) else section,
                                            color=palette222.textPrimary,fontWeight=FontWeight.ExtraBold,
                                            fontSize=if(shell==5) 13.sp else 16.sp,modifier=Modifier.padding(top=6.dp))
                                    }
                                    items(groups.getValue(section).sortedBy { when(it) {
                                        ProPage.HISTORY,ProPage.THEMES,ProPage.CUENTA -> 0
                                        else -> 1
                                    } },key={it.name}) { target ->
                                        ProMenuRow(theme,target) { open(target) }
                                    }
                                }
                            }
                            ProPage.FILTERS -> {
                                item(key = "cloud_backup_card") {
                                    CloudBackupCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item(key = "auto_schedule_profiles_card") {
                                    AutoScheduleProfilesCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item { FiltersAndArTypedSection(theme) }
                            }
                            ProPage.STORES -> item { StoreBlacklistTabScreen(theme) }
                            ProPage.ORDER_ASSIST -> {
                                item(key = "personal_profitability_card") {
                                    PersonalProfitabilityCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item { OrderAssistantTabScreen(theme) }
                            }
                            ProPage.PROMOS -> item { PromosTabScreen(theme) }
                            ProPage.OFFER_LAB -> {
                                item { MultiPlatformReviewCard() }
                                item { MarginalReviewCard() }
                                item { SmartOfferLabCard(theme) }
                            }
                            ProPage.ROUTES -> {
                                item { ProRouteControls(theme) }
                                item { JourneyReviewCard() }
                                item { GpsHeatmapCard(theme.textPrimary, theme.textSecondary, theme.primaryAccent, theme.cardSurface) }
                                item { RouteIntelligenceHudCard(light, theme.secondaryAccent, bubbleState.payout,
                                    bubbleState.miles, bubbleState.minutes, bubbleState.hasOffer, bubbleState.capturedAtMs) }
                            }
                            ProPage.MESSAGES -> item { MessagesTabSection(theme) }
                            ProPage.STAGES -> {
                                item { DeliveryIntelligenceCard() }
                                item { SmartChatBubbleStatusCard(light, theme.secondaryAccent) }
                            }
                            ProPage.CLIENTS -> item { CustomersTabSection() }
                            ProPage.GATES -> item { PortonesTabSection(theme) }
                            ProPage.SUMMARY -> Unit
                            ProPage.GAMIFICATION -> {
                                item { GamificationTabScreen(theme) }
                                item(key = "community_212") { Community212Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "pulse_215r2") { Pulse215R2Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "market_216") { Workspace216Card(theme.cardSurface, theme.textPrimary, "filters") }
                                item(key = "training_212") { Training212Card(theme.cardSurface, theme.textPrimary) }
                            }
                            ProPage.MOTIVATION -> item { ShiftMotivationTabScreen(theme) }
                            ProPage.PROTECTION -> {
                                item { DriverProtectionTabScreen(theme) }
                                item(key = "thermal_216") { Thermal216Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "street_protection_218") { StreetProtection218Card(theme = theme) }
                            }
                            ProPage.TAP_EFFECTS -> {
                                item { TapEffectsConfigTabScreen(theme) }
                            }
                            ProPage.AUTOMATION_PRO -> {
                                item { AutomationControlTabScreen(theme) }
                                item(key = "operational_center_2124") { HomeProSuiteLauncherCard(theme) }
                            }
                            ProPage.HISTORY -> {
                                item(key="panel_shift_2128") { PanelResetCard(theme) }
                                item(key = "driver_review_211") { DriverReview211Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "driver_ledger_211") { DriverLedger211Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "field_journal_215r2") { FieldJournal215R2Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "journal_sync_216") { JournalSync216Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "evidence_216") { EvidenceVault216Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "fleet_216") { Workspace216Card(theme.cardSurface, theme.textPrimary, "fleet") }
                                item(key = "weekly_shift_report_card") {
                                    WeeklyShiftReportCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item(key = "dynamic_goal_pace_card") {
                                    DynamicGoalPaceCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item(key = "tax_csv_exporter_card") {
                                    TaxCsvExporterCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item { HistoryTabSection(theme) }
                                item { NetTelemetryBridgeCard(theme, acceptedSum, expenses, totalMiles) { open(ProPage.GATES) } }
                            }
                            ProPage.READINGS -> item {
                                SavedBubbleReadsCard(theme, bubbleState, snapshots,
                                    { AppPrefs.saveCurrentBubbleSnapshot(context) }, { AppPrefs.clearSavedBubbleSnapshots(context) })
                            }
                            ProPage.BUBBLE -> {
                                item { BubbleTabSection(theme) }
                                item { RouteIntelligenceProPanel() }
                            }
                            ProPage.WALLET -> {
                                item(key = "wallet_hub_220") {
                                    com.dashpilotauto.app.billing.WalletHubScreen(
                                        theme = theme,
                                        onOpenPayments = { open(ProPage.PAGOS) },
                                        onOpenRanked = { open(ProPage.RANKED) }
                                    )
                                }
                            }
                            ProPage.PAGOS -> {
                                item(key = "open_wallet_quick_cta") {
                                    com.dashpilotauto.app.ui.HomeWalletStripCard(
                                        theme = theme,
                                        onOpenWallet = { open(ProPage.WALLET) }
                                    )
                                }

                                item(key = "redeem_gift_coupon_card") {
                                    RedeemGiftCouponCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item { com.dashpilotauto.app.billing.StripePaywallScreen(scrollable = false) }
                            }
                            ProPage.CUENTA -> {
                                item { com.dashpilotauto.app.billing.AuthScreen(scrollable = false) }
                                item(key = "account_pro_center") {
                                    AccountProCard(theme.cardSurface, theme.primaryAccent, theme.textPrimary, theme.textSecondary)
                                }
                                item(key = "web_companion_213") { WebCompanion213Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "safety_214") { Safety214Card(theme.cardSurface, theme.textPrimary) }
                                item(key = "entitlement_216") { Workspace216Card(theme.cardSurface, theme.textPrimary, "rights") }
                                item(key = "account_pro_backup") {
                                    CloudBackupCard(theme.cardSurface, theme.primaryAccent, theme.textPrimary, theme.textSecondary)
                                }
                                item(key = "referral_program_card") {
                                    ReferralProgramCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                                item(key = "support_tickets_card") {
                                    SupportTicketsCard(
                                        cardSurface = theme.cardSurface,
                                        primaryAccent = theme.primaryAccent,
                                        textPrimary = theme.textPrimary,
                                        textSecondary = theme.textSecondary
                                    )
                                }
                            }
                            ProPage.RANKED -> {
                                item { com.dashpilotauto.app.billing.RankedScreen(scrollable = false) }
                                item(key = "clan_notice_212") { Community212Card(theme.cardSurface, theme.textPrimary, clan = true) }
                                item(key = "challenge_216") { Workspace216Card(theme.cardSurface, theme.textPrimary, "challenge") }
                            }
                            ProPage.VOICE -> {
                                item { VoiceStudioProCard() }
                                item { VozTabSection(theme) }
                            }
                            ProPage.THEMES -> item { ThemesTabSection(theme = theme, onOpenWallet = { open(ProPage.WALLET) }) }
                            ProPage.PACKAGES -> item { PackagesTabSection(theme) }
                            ProPage.PERMISSIONS -> {
                                item { RequiredPermissionsSetupCard(theme) }
                                item { OutlinedButton(onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth()) {
                                    Text("Abrir Ajustes de Accesibilidad")
                                } }
                            }
                            ProPage.DIAGNOSTICS -> {
                                item { com.dashpilotauto.app.bloque1.Bloque1ProHubCard(theme) }
                                item { com.dashpilotauto.app.bloque2.Bloque2ProHubCard(theme) }
                                item { DriverStreetControlsCard() }
                                item { DiagnosticsProCard() }
                            }
                            ProPage.UPDATES -> item { UpdatesTabSection(theme) }
                        }
                    }
                }
            }
            if(!navAtTop) nav()
        }
        }
    }
}

private fun normalizeProSearch(text: String): String =
    java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)

@Composable
private fun ProMenuRow(theme: AppThemeStyle, target: ProPage, onClick: () -> Unit) {
    val context = LocalContext.current
    val designPrefs by VisualDesignPrefs222.state.collectAsState()
    val walletUi by com.dashpilotauto.app.billing.WalletManager220.state.collectAsState()
    val palette = VisualDesignPrefs222.resolvePalette(theme, theme.vipStoreKey)
    val perms = remember(target) { OnboardingUxManager222.checkPermissions(context) }
    val rawBadge = OnboardingUxManager222.badgeForPage(target.name, perms)
    val badgeSpec = VisualDesignPrefs222.resolveSemanticBadge(rawBadge)

    val mode = shellId(theme,palette)
    val tight = mode==5 || mode==3
    Surface(
        onClick = onClick,
        shape = shellShape(mode),
        color = palette.cardSurface,
        border = BorderStroke(
            width = if (badgeSpec?.label == "OBLIGATORIO") 1.5.dp else palette.borderWidthDp.dp,
            color = if (badgeSpec?.label == "OBLIGATORIO") Color(0xFFEF4444).copy(alpha = 0.7f) else palette.borderColor.copy(alpha = 0.75f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(if(tight) 9.dp else 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val mark: @Composable ()->Unit = {
            Box(
                Modifier
                    .size(if(tight) 36.dp else 46.dp)
                    .clip(shellShape(mode))
                    .background(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(palette.primaryAccent.copy(alpha = 0.24f), palette.elevatedSurface)
                        )
                    )
                    .border(1.dp, (badgeSpec?.color ?: palette.secondaryAccent).copy(alpha = 0.4f), shellShape(mode)),
                contentAlignment = Alignment.Center
            ) {
                Icon(target.icon, contentDescription = null, tint = badgeSpec?.color ?: palette.secondaryAccent)
            }
            }
            val trailing = mode==2 || mode==6 || mode==8
            if(!trailing) mark()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        target.title,
                        color = palette.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (badgeSpec != null) {
                        SemanticBadgeChip222(badgeSpec)
                    }
                }
                Text(target.detail, color = palette.textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if(trailing) mark() else Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textSecondary)
        }
    }
}

@Composable
private fun ProRouteControls(theme: AppThemeStyle) {
    val context = LocalContext.current
    var store by remember { mutableStateOf(AppPrefs.isStoreDirectionsAutoEnabled(context)) }
    var pickup by remember { mutableStateOf(AppPrefs.isPickupRouteAutoEnabled(context)) }
    var apt by remember { mutableStateOf(AppPrefs.isAptFlagEnabled(context)) }
    var delayOn by remember { mutableStateOf(AppPrefs.isRouteDelayEnabled(context)) }
    var delayText by remember { mutableStateOf(AppPrefs.getRouteDelaySeconds(context).toString()) }
    SectionBlockCard(theme, "Indicaciones automáticas", theme.primaryAccent, Icons.Rounded.Navigation) {
        ToggleOnlyRow(theme, "Hacia la tienda", store, theme.primaryAccent) {
            store = it; AppPrefs.setStoreDirectionsAutoEnabled(context, it)
        }
        ToggleOnlyRow(theme, "Hacia el cliente al recoger", pickup, theme.primaryAccent) {
            pickup = it; AppPrefs.setPickupRouteAutoEnabled(context, it)
        }
        ToggleOnlyRow(theme, "Marcar apartamento o edificio", apt, theme.primaryAccent) {
            apt = it; AppPrefs.setAptFlagEnabled(context, it)
        }
        TypedFilterRow(theme, "Espera antes de indicaciones (seg)", delayText, delayOn, KeyboardType.Number,
            onValueChange = { delayText = it }, onToggle = { delayOn = it; AppPrefs.setRouteDelayEnabled(context, it) })
        Button(onClick = {
            delayText.trim().toIntOrNull()?.let { AppPrefs.setRouteDelaySeconds(context, it) }
            delayText = AppPrefs.getRouteDelaySeconds(context).toString()
        }, modifier = Modifier.fillMaxWidth(), enabled = (delayText.toIntOrNull() ?: -1) in 0..15) { Text("Guardar retraso") }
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
    SectionBlockCard(
        theme = theme,
        title = "Lecturas Guardadas en App",
        accent = Color(0xFF4ADE80),
        icon = Icons.Rounded.Bookmarks,
        badgeText = "${snapshots.size}"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onSaveSnapshot) {
                Text("Guardar lectura", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            if (snapshots.isNotEmpty()) {
                TextButton(onClick = onClearSnapshots) {
                    Text("Limpiar", color = Color(0xFFF87171), fontSize = 12.sp)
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

@Composable
private fun FiltersAndArTypedSection(theme: AppThemeStyle) {
    val ctxFilters = LocalContext.current
    val modeFilters = VoiceCommandEngine.decisionMode.collectAsState().value
    val hapticOn = VoiceCommandEngine.hapticFeedbackEnabled.collectAsState().value
    val context = LocalContext.current

    SectionBlockCard(
        theme = theme,
        title = "Control Voz vs. Autoclick Automático",
        accent = theme.primaryAccent,
        icon = Icons.Rounded.RecordVoiceOver,
        badgeText = if (modeFilters == AutomationDecisionMode.VOICE_COMMANDS) "SOLO VOZ" else "AUTO"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Solo comandos de voz (sin clic automático)", color = theme.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            ThemedSwitch(
                checked = modeFilters == AutomationDecisionMode.VOICE_COMMANDS,
                onCheckedChange = { onlyVoice ->
                    VoiceCommandEngine.setDecisionMode(
                        ctxFilters,
                        if (onlyVoice) AutomationDecisionMode.VOICE_COMMANDS
                        else AutomationDecisionMode.FILTERS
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
            Text("Vibración al ejecutar comando de voz", color = theme.textPrimary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            ThemedSwitch(
                checked = hapticOn,
                onCheckedChange = { v -> VoiceCommandEngine.setHapticFeedbackEnabled(ctxFilters, v) },
                theme = theme
            )
        }
    }

    var autoAccept by remember { mutableStateOf(AppPrefs.isAutoAcceptEnabled(context)) }
    var autoReject1 by remember { mutableStateOf(AppPrefs.isAutoRejectStep1Enabled(context)) }
    var autoReject2 by remember { mutableStateOf(AppPrefs.isAutoRejectStep2Enabled(context)) }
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

    var acceptDelayOn by remember { mutableStateOf(AppPrefs.isAutoAcceptDelayEnabled(context)) }
    var acceptDelayText by remember { mutableStateOf(AppPrefs.getAutoAcceptDelaySec(context).toString()) }

    var step1DelayOn by remember { mutableStateOf(AppPrefs.isStep1DelayEnabled(context)) }
    var step1DelayText by remember { mutableStateOf(AppPrefs.getActionDelay(context).toString()) }

    var step2DelayOn by remember { mutableStateOf(AppPrefs.isStep2DelayEnabled(context)) }
    var step2DelayText by remember { mutableStateOf(AppPrefs.getStep2Delay(context).toString()) }

    fun applyTypedConfig() {
        AppPrefs.setAutoAcceptEnabled(context, autoAccept)
        AppPrefs.setAutoRejectStep1Enabled(context, autoReject1)
        AppPrefs.setAutoRejectStep2Enabled(context, autoReject2)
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

        AppPrefs.setAutoAcceptDelayEnabled(context, acceptDelayOn)
        acceptDelayText.trim().toIntOrNull()?.let { AppPrefs.setAutoAcceptDelaySec(context, it) }

        AppPrefs.setStep1DelayEnabled(context, step1DelayOn)
        step1DelayText.trim().toIntOrNull()?.let { AppPrefs.setActionDelay(context, it) }

        AppPrefs.setStep2DelayEnabled(context, step2DelayOn)
        step2DelayText.trim().toIntOrNull()?.let { AppPrefs.setStep2Delay(context, it) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionBlockCard(theme, "1. Acciones y Tiempos de Ejecución", theme.primaryAccent, Icons.Rounded.Bolt) {
            ToggleOnlyRow(theme, "Auto-Aceptar orden", autoAccept, Color(0xFF16A34A)) { autoAccept = it; applyTypedConfig() }
            ToggleOnlyRow(theme, "Auto-Rechazar (Capa 1)", autoReject1, Color(0xFFDC2626)) { autoReject1 = it; applyTypedConfig() }
            ToggleOnlyRow(theme, "Confirmar rechazo (Capa 2)", autoReject2, Color(0xFFDC2626)) { autoReject2 = it; applyTypedConfig() }
            ToggleOnlyRow(theme, "Liberar toques en 'Buscando ofertas.'", pauseWhenSearchingOn, Color(0xFF16A34A)) { pauseWhenSearchingOn = it; applyTypedConfig() }
            ToggleOnlyRow(theme, "Cerrar pop-ups molestos", dismissPopups, theme.primaryAccent) { dismissPopups = it; applyTypedConfig() }

            TypedFilterRow(theme, "Espera Auto-Aceptar (seg)", acceptDelayText, acceptDelayOn, KeyboardType.Number,
                onValueChange = { acceptDelayText = it }, onToggle = { acceptDelayOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Espera Capa 1 (seg)", step1DelayText, step1DelayOn, KeyboardType.Number,
                onValueChange = { step1DelayText = it }, onToggle = { step1DelayOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Espera Capa 2 (seg)", step2DelayText, step2DelayOn, KeyboardType.Number,
                onValueChange = { step2DelayText = it }, onToggle = { step2DelayOn = it; applyTypedConfig() })
        }

        SectionBlockCard(theme, "2B. Stacks (+, 2 o 3 Paradas) y Ritmo", Color(0xFF38BDF8), Icons.Rounded.Layers) {
            ToggleOnlyRow(theme, "Filtro inteligente de Stacks (+ / múltiples paradas)", stackSmartOn, Color(0xFF0284C7)) { stackSmartOn = it; applyTypedConfig() }
            TypedFilterRow(theme, "Mínimo por parada en stack ($)", stackMinPerStopText, stackSmartOn, KeyboardType.Decimal,
                onValueChange = { stackMinPerStopText = it }, onToggle = { stackSmartOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "A partir de cuántas paradas (ej. 2 o 3)", stackMinStopsText, stackSmartOn, KeyboardType.Number,
                onValueChange = { stackMinStopsText = it }, onToggle = { stackSmartOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Ritmo máx. stack (min/mi)", stackMaxMpmText, stackSmartOn, KeyboardType.Decimal,
                onValueChange = { stackMaxMpmText = it }, onToggle = { stackSmartOn = it; applyTypedConfig() })
        }

        SectionBlockCard(theme, "2C. Autoclick Pro (Sniper, Semi-Auto y Escudos)", Color(0xFF4ADE80), Icons.Rounded.Security) {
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

            ToggleOnlyRow(theme, "Protección anti-toques en falso y espera de carga", antiFalse, Color(0xFF16A34A)) { antiFalse = it; DashPilotAdvancedStore.setAntiFalseTouchEnabled(context, it) }
            ToggleOnlyRow(theme, "Modo Solo Auto-Rechazo (Semi-Automático)", onlyRejectMode, Color(0xFFF59E0B)) { onlyRejectMode = it; DashPilotAdvancedStore.setOnlyAutoRejectMode(context, it) }
            TypedFilterRow(theme, "Acelerador Sniper (pago instantáneo $)", sniperPay, sniperOn, KeyboardType.Decimal,
                onValueChange = { sniperPay = it; it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setFastSniperMinPayout(context, v) } },
                onToggle = { sniperOn = it; DashPilotAdvancedStore.setFastSniperEnabled(context, it) })
            TypedFilterRow(theme, "Segundo vistazo antes de rechazar (seg)", doubleCheckSec, doubleCheckOn, KeyboardType.Decimal,
                onValueChange = { doubleCheckSec = it; it.replace(",", ".").toFloatOrNull()?.let { v -> DashPilotAdvancedStore.setDoubleCheckDelaySec(context, v) } },
                onToggle = { doubleCheckOn = it; DashPilotAdvancedStore.setDoubleCheckDelayEnabled(context, it) })
            ToggleOnlyRow(theme, "Confirmación automática de motivo de rechazo", autoDeclineReason, Color(0xFF0284C7)) { autoDeclineReason = it; DashPilotAdvancedStore.setAutoDeclineReasonEnabled(context, it) }
            ToggleOnlyRow(theme, "Escudo dinámico de Tasa de Aceptación (AR)", dynamicArOn, Color(0xFF7C3AED)) { dynamicArOn = it; DashPilotAdvancedStore.setDynamicArFloorEnabled(context, it) }
            ToggleOnlyRow(theme, "Evaluador inteligente de Add-On en ruta", addOnOn, Color(0xFF0284C7)) { addOnOn = it; DashPilotAdvancedStore.setMidRouteAddOnEnabled(context, it) }
            ToggleOnlyRow(theme, "Retardo humanizado + anti-bucle de 8s", humanJitter, Color(0xFF16A34A)) { humanJitter = it; DashPilotAdvancedStore.setHumanJitterEnabled(context, it) }
        }

        SectionBlockCard(theme, "2D. Motores Potentes de Autoclick", Color(0xFF00E5FF), Icons.Rounded.Bolt, "PRO") {
            val powerCfg by com.dashpilotauto.app.engine.AutoclickPowerEngines.config.collectAsState()
            var addOnMilesTxt by remember(powerCfg.addOnMaxExtraMiles) { mutableStateOf("%.1f".format(Locale.US, powerCfg.addOnMaxExtraMiles)) }
            var addOnDpmTxt by remember(powerCfg.addOnMinDpm) { mutableStateOf("%.2f".format(Locale.US, powerCfg.addOnMinDpm)) }
            var shopMaxTxt by remember(powerCfg.shopMaxItems) { mutableStateOf(powerCfg.shopMaxItems.toString()) }
            var shopExtraTxt by remember(powerCfg.shopExtraPayPerItem) { mutableStateOf("%.2f".format(Locale.US, powerCfg.shopExtraPayPerItem)) }

            ToggleOnlyRow(theme, "Motor Anti-Pausa (Auto-Resume Dash)", powerCfg.autoResumeDashEnabled, Color(0xFF22C55E)) { v ->
                com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { it.copy(autoResumeDashEnabled = v) }
            }
            ToggleOnlyRow(theme, "Auto-Motivo de Rechazo (Capa 3)", powerCfg.autoDeclineReasonEnabled, Color(0xFF38BDF8)) { v ->
                com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { it.copy(autoDeclineReasonEnabled = v) }
            }
            ToggleOnlyRow(theme, "Radar Worry-Free Unassign (en burbuja)", powerCfg.worryFreeUnassignRadarEnabled, Color(0xFFF59E0B)) { v ->
                com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { it.copy(worryFreeUnassignRadarEnabled = v) }
            }
            TypedFilterRow(theme, "Sniper Add-On: Máx millas extra", addOnMilesTxt, powerCfg.addOnSniperEnabled, KeyboardType.Decimal,
                onValueChange = { addOnMilesTxt = it; it.replace(",", ".").toDoubleOrNull()?.let { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { c -> c.copy(addOnMaxExtraMiles = v) } } },
                onToggle = { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { it.copy(addOnSniperEnabled = v) } })
            TypedFilterRow(theme, "Sniper Add-On: Mínimo $/milla", addOnDpmTxt, powerCfg.addOnSniperEnabled, KeyboardType.Decimal,
                onValueChange = { addOnDpmTxt = it; it.replace(",", ".").toDoubleOrNull()?.let { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { c -> c.copy(addOnMinDpm = v) } } },
                onToggle = { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { it.copy(addOnSniperEnabled = v) } })
            TypedFilterRow(theme, "Shop & Deliver: Máximo de artículos", shopMaxTxt, powerCfg.shopDeliverAuditEnabled, KeyboardType.Number,
                onValueChange = { shopMaxTxt = it; it.trim().toIntOrNull()?.let { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { c -> c.copy(shopMaxItems = v) } } },
                onToggle = { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { it.copy(shopDeliverAuditEnabled = v) } })
            TypedFilterRow(theme, "Shop & Deliver: Extra $ por artículo", shopExtraTxt, powerCfg.shopDeliverAuditEnabled, KeyboardType.Decimal,
                onValueChange = { shopExtraTxt = it; it.replace(",", ".").toDoubleOrNull()?.let { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { c -> c.copy(shopExtraPayPerItem = v) } } },
                onToggle = { v -> com.dashpilotauto.app.engine.AutoclickPowerEngines.update(context) { it.copy(shopDeliverAuditEnabled = v) } })
        }

        SectionBlockCard(theme, "2E. Presets, Bluetooth y Respaldo Maestro", Color(0xFF38BDF8), Icons.Rounded.Tune, "PRO") {
            val masterState by com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.state.collectAsState()
            var carNameTxt by remember(masterState.carBluetoothName) { mutableStateOf(masterState.carBluetoothName) }
            var importJsonTxt by remember { mutableStateOf("") }

            Text("Presets Rápidos de Turno (1 Toque)", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                masterState.presets.forEach { preset ->
                    val active = masterState.activePresetId == preset.id
                    Button(
                        onClick = { com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.selectPreset(context, preset.id) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = if (active) Color(0xFF0284C7) else theme.elevatedSurface)
                    ) {
                        Text("${preset.emoji} ${preset.label}", color = if (active) Color.White else theme.textPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
            Text(
                "Activo: ${masterState.activePreset.emoji} ${masterState.activePreset.label} · Mín $${masterState.activePreset.minPay} · $${masterState.activePreset.minDpm}/mi · Máx ${masterState.activePreset.maxMiles} mi",
                color = Color(0xFF38BDF8),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold
            )

            ToggleOnlyRow(theme, "Auto-Detección Bluetooth del Auto", masterState.carBluetoothAutoEnabled, Color(0xFF22C55E)) { v ->
                com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.updateCarBluetooth(context, v, carNameTxt)
            }
            OutlinedTextField(
                value = carNameTxt,
                onValueChange = {
                    carNameTxt = it
                    com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.updateCarBluetooth(context, masterState.carBluetoothAutoEnabled, it)
                },
                label = { Text("Nombre Bluetooth del auto (ej. Toyota Corolla)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = if (masterState.carAudioConnectedNow) "🟢 Audio Bluetooth del auto conectado ahora" else "⚪ Esperando conexión Bluetooth del auto",
                color = if (masterState.carAudioConnectedNow) Color(0xFF4ADE80) else theme.textSecondary,
                fontSize = 11.5.sp
            )

            Text("Respaldo Maestro Total (JSON 1-Toque)", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(masterState.lastBackupStatus, color = Color(0xFFFDE047), fontSize = 11.5.sp)
            Button(
                onClick = { com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.exportAllToJson(context) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Exportar Todo al Portapapeles (JSON)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

            OutlinedTextField(
                value = importJsonTxt,
                onValueChange = { importJsonTxt = it },
                label = { Text("Pega aquí tu JSON de respaldo para restaurar") },
                maxLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    if (importJsonTxt.isNotBlank()) {
                        com.dashpilotauto.app.engine.MasterConfigAndBackupEngine.importAllFromJson(context, importJsonTxt)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Restaurar Respaldo JSON", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
        }

        SectionBlockCard(theme, "2F. Inteligencia en Ruta (Neto, APT y Propina)", Color(0xFFC084FC), Icons.Rounded.AutoAwesome, "PRO") {
            val routeCfg by com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.config.collectAsState()
            var costPerMileTxt by remember(routeCfg.costPerMileUsd) { mutableStateOf("%.2f".format(Locale.US, routeCfg.costPerMileUsd)) }
            var gateKwTxt by remember { mutableStateOf("") }
            var gateCodeTxt by remember { mutableStateOf("") }

            TypedFilterRow(
                theme, "Costo por milla (gas + desgaste $)", costPerMileTxt, routeCfg.netProfitEnabled, KeyboardType.Decimal,
                onValueChange = {
                    costPerMileTxt = it
                    it.replace(",", ".").toDoubleOrNull()?.let { v ->
                        com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.update(context) { c -> c.copy(costPerMileUsd = v.coerceIn(0.05, 1.50)) }
                    }
                },
                onToggle = { v -> com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.update(context) { it.copy(netProfitEnabled = v) } }
            )
            ToggleOnlyRow(theme, "Radar de Propina Oculta (💎 en burbuja)", routeCfg.hiddenTipRadarEnabled, Color(0xFFC084FC)) { v ->
                com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.update(context) { it.copy(hiddenTipRadarEnabled = v) }
            }
            ToggleOnlyRow(theme, "Detector de Apartamentos + Portón 1-Toque (🏢)", routeCfg.aptDetectorEnabled, Color(0xFF38BDF8)) { v ->
                com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.update(context) { it.copy(aptDetectorEnabled = v) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = gateKwTxt,
                    onValueChange = { gateKwTxt = it },
                    label = { Text("Complejo / Calle") },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
                OutlinedTextField(
                    value = gateCodeTxt,
                    onValueChange = { gateCodeTxt = it },
                    label = { Text("Código") },
                    singleLine = true,
                    modifier = Modifier.weight(0.8f)
                )
            }
            Button(
                onClick = {
                    if (gateKwTxt.isNotBlank() && gateCodeTxt.isNotBlank()) {
                        com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.saveGateCode(context, gateKwTxt, gateCodeTxt)
                        gateKwTxt = ""; gateCodeTxt = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                modifier = Modifier.fillMaxWidth()
            ) { Text("Guardar Código de Portón Rápido", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }

            routeCfg.gateCodes.take(6).forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("🔑 ${item.complexKeyword}: ${item.code}", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { com.dashpilotauto.app.engine.RouteIntelligenceHudEngine.deleteGateCode(context, item.complexKeyword) }) {
                        Text("Borrar", color = Color(0xFFF87171), fontSize = 11.sp)
                    }
                }
            }
        }

        SectionBlockCard(theme, "2G. Salud del Bot (Samsung) y Automatización", Color(0xFF22C55E), Icons.Rounded.HealthAndSafety, "PRO") {
            val health by com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.health.collectAsState()
            val autoCfg by com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.config.collectAsState()
            var deadMinTxt by remember(autoCfg.deadTimeMinutes) { mutableStateOf(autoCfg.deadTimeMinutes.toString()) }

            LaunchedEffect(Unit) {
                com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.refreshHealth(context)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (health.allHealthy) "🟢 Salud del Bot: 5/5 Óptimo" else "🟡 Salud del Bot: ${health.okCount}/5 (revisar rojos)",
                    color = if (health.allHealthy) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp
                )
                TextButton(onClick = { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.refreshHealth(context) }) {
                    Text("Auditar", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                }
            }

            val checks = listOf(
                Triple("Accesibilidad (Autoclick)", health.accessibilityOn) { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.openAccessibilitySettings(context) },
                Triple("Superposición (Burbuja)", health.overlayOn) { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.openOverlaySettings(context) },
                Triple("Batería sin restricciones (Samsung)", health.batteryUnrestricted) { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.openBatterySettings(context) },
                Triple("Notificaciones activas", health.notificationsOn) { com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.openNotificationSettings(context) }
            )
            checks.forEach { (label, ok, fixAction) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = (if (ok) "🟢 " else "🔴 ") + label,
                        color = if (ok) theme.textPrimary else Color(0xFFF87171),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!ok) {
                        TextButton(onClick = fixAction) {
                            Text("Reparar", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
            }

            TypedFilterRow(
                theme, "Alerta de Tiempo Muerto (minutos)", deadMinTxt, autoCfg.deadTimeAlertEnabled, KeyboardType.Number,
                onValueChange = {
                    deadMinTxt = it
                    it.trim().toIntOrNull()?.let { v ->
                        com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.update(context) { c -> c.copy(deadTimeMinutes = v.coerceIn(5, 60)) }
                    }
                },
                onToggle = { v -> com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.update(context) { it.copy(deadTimeAlertEnabled = v) } }
            )
            ToggleOnlyRow(theme, "Modo Nocturno Automático (7PM - 6AM)", autoCfg.autoNightModeEnabled, Color(0xFF38BDF8)) { v ->
                com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.update(context) { it.copy(autoNightModeEnabled = v) }
            }
            ToggleOnlyRow(theme, "Botones rápidos Semáforo de Tienda en burbuja", autoCfg.quickWaitLogEnabled, Color(0xFF22C55E)) { v ->
                com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.update(context) { it.copy(quickWaitLogEnabled = v) }
            }
            Button(
                onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkManually(context) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("🔄 Buscar actualizaciones OTA", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }

        SectionBlockCard(theme, "3. Filtros y AR (Valores Escritos)", Color(0xFFFBBF24), Icons.Rounded.FilterAlt) {
            TypedFilterRow(theme, "Pago mínimo ($)", minPayoutText, minPayoutOn, KeyboardType.Decimal, onValueChange = { minPayoutText = it }, onToggle = { minPayoutOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Mínimo $/milla", minDpmText, minDpmOn, KeyboardType.Decimal, onValueChange = { minDpmText = it }, onToggle = { minDpmOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Millas máximas (mi)", maxMilesText, maxMilesOn, KeyboardType.Decimal, onValueChange = { maxMilesText = it }, onToggle = { maxMilesOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Tiempo máximo (min)", maxTimeText, maxTimeOn, KeyboardType.Number, onValueChange = { maxTimeText = it }, onToggle = { maxTimeOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Cuello botella (min/mi max)", maxMpmText, maxMpmOn, KeyboardType.Decimal, onValueChange = { maxMpmText = it }, onToggle = { maxMpmOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Mínimo por parada ($)", minPerStopText, minPerStopOn, KeyboardType.Decimal, onValueChange = { minPerStopText = it }, onToggle = { minPerStopOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Compensar si $/mi >= ", highRateOverrideText, highRateOverrideOn, KeyboardType.Decimal, onValueChange = { highRateOverrideText = it }, onToggle = { highRateOverrideOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "AR mínimo (%)", minArText, minArOn, KeyboardType.Number, onValueChange = { minArText = it }, onToggle = { minArOn = it; applyTypedConfig() })

            Button(
                onClick = {
                    applyTypedConfig()
                    Toast.makeText(context, "Configuración guardada y aplicada", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
            ) {
                Text("Guardar y aplicar configuración", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = theme.textPrimary)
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
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(theme.elevatedSurface.copy(alpha = 0.55f))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = theme.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        ThemedSwitch(checked = checked, onCheckedChange = onCheckedChange, theme = theme)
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
        ThemedSwitch(checked = enabled, onCheckedChange = onToggle, theme = theme)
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
                modifier = Modifier.weight(1f).border(1.5.dp, Color(0xFF22C55E), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("ACUMULADO ($acceptedCount)", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Black)
                    Text("$${"%.2f".format(acceptedSum)}", color = Color(0xFF22C55E), fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("Órdenes aceptadas", color = Color(0xFF86EFAC), fontSize = 10.sp)
                }
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF450A0A)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f).border(1.5.dp, Color(0xFFEF4444), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("RECHAZADAS ($rejectedCount)", color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Black)
                    Text("$${"%.2f".format(rejectedSum)}", color = Color(0xFFEF4444), fontSize = 24.sp, fontWeight = FontWeight.Black)
                    Text("Órdenes rechazadas", color = Color(0xFFFCA5A5), fontSize = 10.sp)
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
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Balance total evaluado: $${"%.2f".format(totalProcessed)}", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Efectividad: $acceptanceRatePct%", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Black)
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
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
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
                Text(stateWord, color = labelColor, fontWeight = FontWeight.Black, fontSize = 12.sp)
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
                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(labelColor))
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
    val otaCtx = androidx.compose.ui.platform.LocalContext.current
    val otaUi by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = otaUi.progress,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
        label = "otaProgress"
    )
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "otaPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(900),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.syncInstalledInfo(otaCtx)
    }

    val pending = otaUi.updateAvailable
    val accentColor = when {
        otaUi.downloadCompleted -> androidx.compose.ui.graphics.Color(0xFF22C55E)
        otaUi.isDownloading -> androidx.compose.ui.graphics.Color(0xFF38BDF8)
        pending != null -> androidx.compose.ui.graphics.Color(0xFF38BDF8)
        else -> androidx.compose.ui.graphics.Color(0xFF10B981)
    }

    androidx.compose.material3.Surface(
        color = androidx.compose.ui.graphics.Color(0xFF0A101F),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.4.dp,
            color = accentColor.copy(alpha = if (otaUi.isDownloading || otaUi.isChecking) pulseAlpha else 0.7f)
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = androidx.compose.ui.Modifier.padding(18.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = "Centro de Actualizaciones",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                        fontSize = 17.sp
                    )
                    androidx.compose.material3.Text(
                        text = "Versión actual: v${otaUi.installedVersionName}",
                        color = androidx.compose.ui.graphics.Color(0xFF94A3B8),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        fontSize = 12.5.sp
                    )
                }
                androidx.compose.material3.Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    border = androidx.compose.foundation.BorderStroke(1.dp, accentColor.copy(alpha = 0.6f))
                ) {
                    androidx.compose.material3.Text(
                        text = when {
                            otaUi.downloadCompleted -> "LISTA"
                            otaUi.isDownloading -> "${(animatedProgress * 100).toInt()}%"
                            pending != null -> "v${pending.versionName}"
                            else -> "AL DÍA"
                        },
                        color = accentColor,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                        fontSize = 11.5.sp,
                        modifier = androidx.compose.ui.Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            if (otaUi.isDownloading) {
                androidx.compose.foundation.layout.Column(
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                ) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                        trackColor = androidx.compose.ui.graphics.Color(0xFF1E293B),
                        modifier = androidx.compose.ui.Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    )
                    androidx.compose.material3.Text(
                        text = otaUi.statusMessage,
                        color = androidx.compose.ui.graphics.Color(0xFF7DD3FC),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            } else if (otaUi.statusMessage.isNotBlank()) {
                androidx.compose.material3.Text(
                    text = otaUi.statusMessage,
                    color = accentColor,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    fontSize = 12.5.sp
                )
            }

            if (otaUi.errorMessage.isNotBlank()) {
                androidx.compose.material3.Text(
                    text = otaUi.errorMessage,
                    color = androidx.compose.ui.graphics.Color(0xFFF87171),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            if (pending != null) {
                androidx.compose.material3.Surface(
                    color = androidx.compose.ui.graphics.Color(0xFF111B30),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = androidx.compose.ui.Modifier.padding(14.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = "Novedades en v${pending.versionName}",
                            color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                        pending.changelog.take(5).forEach { line ->
                            androidx.compose.material3.Text(
                                text = "• $line",
                                color = androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (otaUi.downloadCompleted) {
                androidx.compose.material3.Button(
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.installDownloadedApk(otaCtx) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF16A34A)
                    ),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(48.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = "📲 Instalar nueva actualización",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                        fontSize = 14.sp
                    )
                }
            } else if (pending != null) {
                androidx.compose.material3.Button(
                    enabled = !otaUi.isDownloading,
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.downloadUpdate(otaCtx) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF0284C7)
                    ),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(48.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = if (otaUi.isDownloading) "Descargando ${(animatedProgress * 100).toInt()}%..." else "⬇️ Actualizar a v${pending.versionName}",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            androidx.compose.material3.Button(
                enabled = !otaUi.isChecking && !otaUi.isDownloading,
                onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkManually(otaCtx) },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color(0xFF1E293B)
                ),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(44.dp)
            ) {
                androidx.compose.material3.Text(
                    text = if (otaUi.isChecking) "Buscando..." else "🔄 Buscar actualizaciones",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 13.sp
                )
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

    SectionBlockCard(theme, "Bóveda de Portones / PIN y Tiendas", Color(0xFF38BDF8), Icons.Rounded.Key, "${savedPins.size}") {
        OutlinedTextField(value = addrInput, onValueChange = { addrInput = it }, label = { Text("Dirección o complejo (ej. 5811 Orchid Ln)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = pinInput, onValueChange = { pinInput = it }, label = { Text("Código / PIN (#1144 o 4589)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                        addrInput = ""; pinInput = ""; refreshTick++
                    }
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text(if (editingKey != null) "Actualizar Código" else "Guardar PIN / Código", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
            if (editingKey != null) {
                TextButton(onClick = { editingKey = null; addrInput = ""; pinInput = "" }) {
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
                        runCatching {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("PIN", item.pinCode))
                        }
                        DashPilotVoiceCopilot.speak(context, "Código ${item.pinCode} copiado")
                    }
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayAddress, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Toca tarjeta para copiar PIN", color = theme.textSecondary, fontSize = 10.sp)
                            }
                            Text(item.pinCode, color = Color(0xFF4ADE80), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { editingKey = item.addressKey; addrInput = item.displayAddress; pinInput = item.pinCode }) {
                                Text("Editar", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = {
                                if (editingKey == item.addressKey) { editingKey = null; addrInput = ""; pinInput = "" }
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
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(st, color = theme.textPrimary, fontSize = 12.sp)
                    TextButton(onClick = { DashPilotAdvancedStore.toggleBlockedMerchant(context, st); refreshTick++ }) {
                        Text("Desbloquear", color = theme.secondaryAccent, fontSize = 11.sp)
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
    val lastText = VoiceCommandController.lastRecognizedText
    val lastCmd = VoiceCommandController.lastTriggeredCommand

    SectionBlockCard(theme, "Comandos de Voz Manos Libres", Color(0xFF10B981), Icons.Rounded.Mic, if (enabled) "ACTIVO" else "OFF") {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Escucha de voz manos libres", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Aceptar • Rechazar • Llegada • Pausar", color = theme.textSecondary, fontSize = 11.sp)
            }
            ThemedSwitch(
                checked = enabled,
                onCheckedChange = {
                    AppPrefs.voiceCommandsEnabled = it
                    if (!it) VoiceCommandController.stopListening()
                },
                theme = theme
            )
        }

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
            ToggleOnlyRow(theme, label, stateVal, Color(0xFF10B981), onChange)
        }

        Button(
            onClick = {
                val prevTts = AppPrefs.voiceTtsConfirmationEnabled
                AppPrefs.voiceTtsConfirmationEnabled = true
                VoiceCommandEngine.speakConfirmation(context, "Prueba de voz activa en DashPilotAuto", "Voice confirmation test active in DashPilotAuto")
                if (!prevTts) AppPrefs.voiceTtsConfirmationEnabled = false
            },
            colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Probar audio TTS", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

        Text("Idioma de reconocimiento", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("es-US" to "Español", "en-US" to "English").forEach { (tag, label) ->
                val selected = localeTag == tag
                Button(
                    onClick = { AppPrefs.voiceLocaleTag = tag },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) Color(0xFF10B981) else theme.elevatedSurface,
                        contentColor = if (selected) Color(0xFF0F172A) else theme.textPrimary
                    ),
                    modifier = Modifier.weight(1f)
                ) { Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }

        Text("Último audio: ${lastText.ifBlank { "Ninguno" }} • Acción: ${lastCmd?.name ?: "—"}", color = Color(0xFF38BDF8), fontSize = 12.sp)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (AppPrefs.voiceCommandsEnabled) {
                        VoiceCommandController.startListening(context, localeTag)
                        Toast.makeText(context, "Escuchando comando de voz...", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Activa primero los comandos de voz", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color.White),
                modifier = Modifier.weight(1f)
            ) { Text("Escuchar voz", fontSize = 12.sp, fontWeight = FontWeight.Bold) }

            Button(
                onClick = {
                    VoiceCommandController.stopListening()
                    Toast.makeText(context, "Micrófono detenido", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = theme.elevatedSurface, contentColor = theme.textPrimary),
                modifier = Modifier.weight(1f)
            ) { Text("Detener", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun RequiredPermissionsSetupCard(theme: AppThemeStyle) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { refreshTick++ }

    val accessibilityOk = remember(refreshTick) {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().contains(context.packageName, ignoreCase = true)
    }
    val overlayOk = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val micOk = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val locOk = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val camOk = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(refreshTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED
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

    SectionBlockCard(
        theme = theme,
        title = if (allReady) "Permisos Verificados" else "Verificación Pendiente",
        accent = if (allReady) Color(0xFF22C55E) else Color(0xFFEF4444),
        icon = Icons.Rounded.VerifiedUser,
        badgeText = "$totalGranted/${statusItems.size}"
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { refreshTick++ }) {
                Text("Verificar ahora", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
        statusItems.chunked(3).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowItems.forEach { (label, active) ->
                    Surface(
                        color = if (active) Color(0xFF14532D) else Color(0xFF7F1D1D),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, if (active) Color(0xFF22C55E) else Color(0xFFEF4444)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "${if (active) "✓" else "✕"} $label",
                            color = if (active) Color(0xFF86EFAC) else Color(0xFFFCA5A5),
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
                                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) { Text("Accesibilidad", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
                if (!overlayOk) {
                    Button(
                        onClick = {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                        modifier = Modifier.weight(1f)
                    ) { Text("Burbuja", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
            }
            if (!micOk || !locOk || !camOk || !notifOk) {
                Button(
                    onClick = {
                        val req = buildList {
                            if (!micOk) add(android.Manifest.permission.RECORD_AUDIO)
                            if (!locOk) add(android.Manifest.permission.ACCESS_FINE_LOCATION)
                            if (!camOk) add(android.Manifest.permission.CAMERA)
                            if (!notifOk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                add(android.Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }.toTypedArray()
                        if (req.isNotEmpty()) runtimePermLauncher.launch(req)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Activar Permisos Pendientes", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
            if (!camOk) {
                OutlinedButton(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:${context.packageName}")
                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Abrir Ajustes de App para Cámara", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFCA5A5))
                }
            }
        }
    }
}

@Composable
private fun ScrollableOrganizedMenu(
    theme: AppThemeStyle,
    tabs: List<AppMenuTab>,
    hiddenTabs: Set<String>,
    layoutMode: MenuLayoutMode,
    onToggleLayoutMode: () -> Unit,
    masterActive: Boolean,
    bubbleEnabled: Boolean,
    botPaused: Boolean,
    acceptedSum: Double,
    acceptedCount: Int,
    onOpenPro: () -> Unit,
    onSelectTab: (AppMenuTab) -> Unit
) {
    val visibleTabs = remember(tabs, hiddenTabs) {
        tabs.filter { tab ->
            tab == AppMenuTab.INICIO || !hiddenTabs.any {
                it.equals(tab.title, ignoreCase = true) || it.equals(tab.shortLabel, ignoreCase = true)
            }
        }
    }
    var focusedIndex by remember(visibleTabs.size) { mutableIntStateOf(0) }
    val focusedTab = visibleTabs.getOrElse(focusedIndex) { AppMenuTab.INICIO }

    val nokiaGreen = if (masterActive) Color(0xFF4ADE80) else Color(0xFFF87171)
    val nokiaBg = theme.background
    val nokiaSurface = theme.cardSurface
    val nokiaBorder = theme.borderColor

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(nokiaBg)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        TextButton(
            onClick = onOpenPro,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Volver al Centro de Mando PRO",
                color = theme.textPrimary
            )
        }

        Surface(
            color = nokiaSurface,
            border = BorderStroke(1.dp, nokiaBorder),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NokiaSignalBars(active = masterActive, barColor = nokiaGreen)
                    Text(
                        text = if (masterActive) "ON" else "OFF",
                        color = nokiaGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Text(
                    text = "MENÚ • ${focusedIndex + 1}/${visibleTabs.size}",
                    color = theme.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black
                )

                Text(
                    text = "$${"%.2f".format(acceptedSum)}",
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        Surface(
            color = nokiaSurface,
            border = BorderStroke(1.5.dp, focusedTab.accent.copy(alpha = 0.7f)),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${focusedIndex + 1}. ${focusedTab.title.uppercase()}",
                        color = focusedTab.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = focusedTab.subtitle,
                        color = theme.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "B:${if (bubbleEnabled) "ON" else "OFF"} • ${if (botPaused) "PAUSA" else "RUN"}",
                    color = theme.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (layoutMode == MenuLayoutMode.NOKIA_GRID_3X3) {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(visibleTabs.chunked(3)) { rowTabs ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            for (col in 0 until 3) {
                                val tab = rowTabs.getOrNull(col)
                                if (tab != null) {
                                    val idx = visibleTabs.indexOf(tab)
                                    val isFocused = idx == focusedIndex
                                    Surface(
                                        onClick = {
                                            if (isFocused) onSelectTab(tab)
                                            else focusedIndex = idx
                                        },
                                        color = if (isFocused) tab.accent.copy(alpha = 0.22f) else nokiaSurface,
                                        border = BorderStroke(
                                            if (isFocused) 2.dp else 1.dp,
                                            if (isFocused) tab.accent else nokiaBorder
                                        ),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(0.95f)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(8.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "${idx + 1}",
                                                color = if (isFocused) tab.accent else theme.textSecondary,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Black,
                                                modifier = Modifier.align(Alignment.End)
                                            )
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.title,
                                                tint = if (isFocused) tab.accent else theme.textPrimary,
                                                modifier = Modifier.size(28.dp)
                                            )
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                text = tab.shortLabel,
                                                color = if (isFocused) Color.White else theme.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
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
            } else {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = nokiaSurface,
                        border = BorderStroke(2.dp, focusedTab.accent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable { onSelectTab(focusedTab) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "OPCIÓN ${focusedIndex + 1} DE ${visibleTabs.size}",
                                color = theme.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(14.dp))
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .background(focusedTab.accent.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                                    .border(1.5.dp, focusedTab.accent, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = focusedTab.icon,
                                    contentDescription = focusedTab.title,
                                    tint = focusedTab.accent,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = focusedTab.title.uppercase(),
                                color = theme.textPrimary,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = focusedTab.subtitle,
                                color = theme.textSecondary,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(20.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        focusedIndex = if (focusedIndex > 0) focusedIndex - 1 else visibleTabs.lastIndex
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("▲ Anterior", color = theme.textPrimary, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        focusedIndex = if (focusedIndex < visibleTabs.lastIndex) focusedIndex + 1 else 0
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Siguiente ▼", color = theme.textPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .fillMaxHeight()
                            .background(theme.elevatedSurface, RoundedCornerShape(3.dp))
                    ) {
                        val stepFraction = if (visibleTabs.size <= 1) 1f else 1f / visibleTabs.size.toFloat()
                        val offsetFraction = if (visibleTabs.size <= 1) 0f else focusedIndex.toFloat() / visibleTabs.size.toFloat()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(stepFraction.coerceIn(0.12f, 1f))
                                .align(Alignment.TopCenter)
                                .offset(y = (offsetFraction * 320).dp)
                                .background(focusedTab.accent, RoundedCornerShape(3.dp))
                        )
                    }
                }
            }
        }

        NokiaSoftkeysBar(
            leftLabel = "Selec.",
            centerLabel = if (layoutMode == MenuLayoutMode.NOKIA_GRID_3X3) "Vista 1×1" else "Vista 3×3",
            rightLabel = "Abrir",
            accent = focusedTab.accent,
            bgColor = nokiaSurface,
            textColor = theme.textPrimary,
            onLeft = {
                focusedIndex = (focusedIndex + 1) % visibleTabs.size
            },
            onCenter = onToggleLayoutMode,
            onRight = { onSelectTab(focusedTab) }
        )
    }
}

private fun shellId(theme:AppThemeStyle,p:ResolvedVisualPalette222):Int = when(p.vipTheme?.storeItemKey) {
    "theme_solar_gold" -> 8
    "theme_cyber_cobalt" -> 9
    else -> when(theme) {
        AppThemeStyle.OBSIDIAN_TELEMETRY -> 0
        AppThemeStyle.COBALT_GLASS_HUD -> 1
        AppThemeStyle.CARBON_AMBER_PRO -> 2
        AppThemeStyle.NEON_CYBER_TACTICAL -> 3
        AppThemeStyle.IOS_PLATINUM_LIGHT -> 4
        AppThemeStyle.STEALTH_OLED_PURE -> 5
        AppThemeStyle.LIQUID_GLASS_PRO -> 6
        AppThemeStyle.HYPER_RACING_HUD -> 7
        AppThemeStyle.PRO_AMOLED -> 5
        AppThemeStyle.PRO_CARBON -> 2
        AppThemeStyle.PRO_DAYLIGHT -> 4
        AppThemeStyle.PRO_GLASS -> 6
        AppThemeStyle.VIP_SOLAR_GOLD -> 8
        AppThemeStyle.VIP_CYBER_COBALT -> 9
    }
}
private fun shellShape(id:Int):androidx.compose.ui.graphics.Shape = when(id) {
    0 -> RoundedCornerShape(12.dp)
    1 -> RoundedCornerShape(20.dp,6.dp,20.dp,6.dp)
    2 -> RoundedCornerShape(4.dp,14.dp,14.dp,4.dp)
    3 -> androidx.compose.foundation.shape.CutCornerShape(10.dp,2.dp,10.dp,2.dp)
    4 -> RoundedCornerShape(17.dp)
    5 -> RoundedCornerShape(3.dp)
    6 -> RoundedCornerShape(26.dp)
    7 -> androidx.compose.foundation.shape.CutCornerShape(0.dp,13.dp,0.dp,13.dp)
    8 -> RoundedCornerShape(22.dp,22.dp,7.dp,7.dp)
    else -> androidx.compose.foundation.shape.CutCornerShape(8.dp)
}
private fun shellGroup(p:ProPage):String = when(p) {
    ProPage.FILTERS,ProPage.STORES,ProPage.ORDER_ASSIST -> "Decisiones"
    ProPage.OFFER_LAB,ProPage.PROMOS -> "Explorar"
    ProPage.ROUTES,ProPage.STAGES -> "En ruta"
    ProPage.MESSAGES,ProPage.CLIENTS,ProPage.GATES -> "Cliente y acceso"
    ProPage.HISTORY,ProPage.SUMMARY,ProPage.READINGS -> "Registros y ganancias"
    ProPage.GAMIFICATION,ProPage.MOTIVATION,ProPage.RANKED -> "Progreso"
    ProPage.PROTECTION,ProPage.AUTOMATION_PRO,ProPage.TAP_EFFECTS -> "Asistencia"
    ProPage.CUENTA,ProPage.PAGOS,ProPage.WALLET -> "Cuenta y planes"
    ProPage.BUBBLE,ProPage.THEMES,ProPage.VOICE -> "Personalización"
    else -> "Sistema"
}

@Composable
private fun ShellNav(id:Int, p:ResolvedVisualPalette222, area:ProArea, warn:Boolean, calm:Boolean, go:(ProArea)->Unit) {
    val top=id in listOf(1,3,5,9)
    val floating=id in listOf(4,6,8)
    val shape=shellShape(id)
    val order=listOf("01234","02134","03124","01324","01234","03214","02134","01234","03124","01324")[id]
    val items=order.map { ProArea.entries[it-'0'] }
    val base=if(top) Modifier else Modifier.navigationBarsPadding()
    Surface(modifier=base.fillMaxWidth().padding(horizontal=if(floating) 12.dp else 0.dp,vertical=if(floating) 6.dp else 0.dp),
        color=if(id==5) p.background else p.cardSurface,
        shape=if(floating) shape else RoundedCornerShape(0.dp),
        border=BorderStroke(1.dp,p.borderColor.copy(alpha=.55f)),shadowElevation=if(floating) 6.dp else 0.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val scrolling=maxWidth<310.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.17f
            val scroll=androidx.compose.foundation.rememberScrollState()
            val density=androidx.compose.ui.platform.LocalDensity.current
            val selected=items.indexOf(area)
            LaunchedEffect(id,selected,scrolling,scroll.maxValue) {
                if(scrolling) scroll.scrollTo(with(density){(selected*86).dp.roundToPx()}.coerceAtMost(scroll.maxValue))
            }
            Row((if(scrolling) Modifier.horizontalScroll(scroll) else Modifier.fillMaxWidth()).padding(4.dp),
                horizontalArrangement=Arrangement.spacedBy(3.dp),verticalAlignment=Alignment.CenterVertically) {
                items.forEachIndexed { i,t ->
                    val on=area==t
                    val progress by androidx.compose.animation.core.animateFloatAsState(
                        targetValue=if(on) 1f else 0f,
                        animationSpec=androidx.compose.animation.core.tween(if(calm) 0 else 180+id*14),label="nav2128")
                    val accent=if(p.isLight) p.primaryAccent else p.secondaryAccent
                    val tint=if(on) p.textPrimary else p.textSecondary
                    val width=if(scrolling) Modifier.width(86.dp) else Modifier.weight(if(on && id in listOf(1,6,7)) 1.36f else 1f)
                    val stripe=if(id==7 || id==3 || id==9) 3.dp else 2.dp
                    Column(width.heightIn(min=48.dp).clip(shape)
                        .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(
                            accent.copy(alpha=progress*if(id==5) .06f else .22f),p.elevatedSurface.copy(alpha=progress*.45f))))
                        .selectable(selected=on,role=androidx.compose.ui.semantics.Role.Tab,onClick={go(t)})
                        .padding(vertical=5.dp),horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.spacedBy(3.dp,Alignment.CenterVertically)) {
                        if(top) Spacer(Modifier.fillMaxWidth(.57f).height(stripe).background(accent.copy(alpha=progress)))
                        if(id==3 || id==7) Text("0${i+1}",fontSize=9.sp,color=tint,fontWeight=FontWeight.Bold)
                        if(id==2 || id==9) Text(t.label,color=tint,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Box {
                            if(id!=5 || (warn && t==ProArea.SETTINGS)) Icon(t.icon,null,tint=if(on) accent else tint,
                                modifier=Modifier.size(20.dp).graphicsLayer {
                                    val wave=progress*(1f-progress)*4f
                                    rotationZ=when(id){ 2,7 -> -9f*wave; 6,8 -> 10f*wave; else -> 0f }
                                    translationY=if(id==0 || id==4) -4.dp.toPx()*wave else 0f
                                    scaleX=1f+.12f*progress
                                    scaleY=scaleX
                                })
                            if(warn && t==ProArea.SETTINGS) Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(Color(0xFFEF4444),CircleShape))
                        }
                        if(id!=2 && id!=9) Text(t.label,fontSize=if(id==5) 11.sp else 10.sp,
                            maxLines=1,overflow=TextOverflow.Ellipsis,color=tint,fontWeight=if(on) FontWeight.Black else FontWeight.Medium)
                        if(!top) Spacer(Modifier.fillMaxWidth(if(id==4) .21f else .62f).height(stripe).background(accent.copy(alpha=progress),CircleShape))
                    }
                }
            }
        }
    }
}
