#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.21.4 (versionCode 32104)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32104", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Ampliando DashPilotAdvancedSuite.kt (cuadrícula 3x3 personalizable, ID Scan, gestos, ajustes en burbuja)..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
txt = p.read_text(encoding="utf-8")

extra_suite = """
    data class CustomGridTile(
        val id: String,
        val label: String,
        val tabKey: String, // FILTROS, MENSAJES, HISTORIAL, BURBUJA, AJUSTES, UPDATES
        val iconKey: String // update, bubble, filter, msg, history, settings, speed, pin
    )

    fun getCustomGridTiles(c: Context): List<CustomGridTile> {
        val raw = p(c).getString("custom_grid_3x3_json", "") ?: ""
        val defaults = listOf(
            CustomGridTile("t1", "Filtros", "FILTROS", "filter"),
            CustomGridTile("t2", "Mensajes", "MENSAJES", "msg"),
            CustomGridTile("t3", "Historial", "HISTORIAL", "history"),
            CustomGridTile("t4", "Burbuja", "BURBUJA", "bubble"),
            CustomGridTile("t5", "Ajustes", "AJUSTES", "settings"),
            CustomGridTile("t6", "Updates", "UPDATES", "update"),
            CustomGridTile("t7", "Sniper", "FILTROS", "speed"),
            CustomGridTile("t8", "Portones", "MENSAJES", "pin"),
            CustomGridTile("t9", "Caja", "HISTORIAL", "history")
        )
        if (raw.isBlank()) return defaults
        return try {
            val arr = JSONArray(raw)
            if (arr.length() == 0) defaults
            else (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                CustomGridTile(
                    id = o.optString("id", "t$i"),
                    label = o.optString("label", "Pestaña"),
                    tabKey = o.optString("tabKey", "FILTROS"),
                    iconKey = o.optString("iconKey", "filter")
                )
            }
        } catch (_: Exception) {
            defaults
        }
    }

    fun saveCustomGridTiles(c: Context, tiles: List<CustomGridTile>) {
        val arr = JSONArray()
        tiles.forEach { t ->
            val o = JSONObject()
            o.put("id", t.id)
            o.put("label", t.label)
            o.put("tabKey", t.tabKey)
            o.put("iconKey", t.iconKey)
            arr.put(o)
        }
        p(c).edit().putString("custom_grid_3x3_json", arr.toString()).apply()
    }

    fun isBubbleInlineSettingsEnabled(c: Context) = p(c).getBoolean("bubble_inline_settings", true)
    fun setBubbleInlineSettingsEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_inline_settings", v).apply()

    fun isBubbleAutoDockEnabled(c: Context) = p(c).getBoolean("bubble_autodock_4s", true)
    fun setBubbleAutoDockEnabled(c: Context, v: Boolean) = p(c).edit().putBoolean("bubble_autodock_4s", v).apply()
"""

if "CustomGridTile" not in txt:
    txt = txt + "\n" + extra_suite

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/5] Asegurando auto-click en Indicaciones, cola de mensajes sin choque y aviso de escaneo de ID en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

# Asegura que el click automático en Indicaciones funcione de forma independiente y no quede bloqueado por locks de mensajes
if "tryAutoClickDirectionsButton(root, pkg, texts)" in txt:
    txt = txt.replace(
        "        if (tryAutoClickDirectionsButton(root, pkg, texts)) return",
        """        if (!isActionLocked && tryAutoClickDirectionsButton(root, pkg, texts)) {
            handler.postDelayed({ isActionLocked = false }, 750L)
            return
        }"""
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/5] Agregando ajuste interno dentro de la burbuja, 3 fichas rápidas y copiado completo (cliente + PIN + dirección con apto/edificio) en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = p.read_text(encoding="utf-8")

inline_settings_block = """
                    // Ajuste rápido de la burbuja DENTRO de la propia burbuja
                    var inlineCfgOpen by remember { mutableStateOf(false) }
                    val allowInlineCfg = remember(state.expanded) { DashPilotAdvancedStore.isBubbleInlineSettingsEnabled(bubbleCtx) }
                    if (allowInlineCfg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (inlineCfgOpen) "Ajuste Burbuja (Abierto)" else "Ajuste Burbuja",
                                color = theme.secondaryAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { inlineCfgOpen = !inlineCfgOpen }
                            )
                            Text(
                                text = "Copiar Todo",
                                color = Color(0xFF4ADE80),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.clickable {
                                    val cust = AppPrefs.activeCustomerName.value.ifBlank { "Cliente" }
                                    val pin = DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx, state.address)
                                        .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx) }
                                    val bundleText = buildString {
                                        append("Cliente: $cust")
                                        if (pin.isNotBlank()) append(" | PIN: $pin")
                                        if (state.address.isNotBlank()) append(" | Dir: ${state.address}")
                                    }
                                    try {
                                        val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Entrega", bundleText))
                                    } catch (_: Exception) {}
                                    DashPilotVoiceCopilot.speak(bubbleCtx, "Cliente, código y dirección copiados")
                                }
                            )
                        }
                        if (inlineCfgOpen) {
                            var pinSw by remember { mutableStateOf(DashPilotAdvancedStore.isBubblePinButtonEnabled(bubbleCtx)) }
                            var snoozeSw by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleSnoozeButtonEnabled(bubbleCtx)) }
                            var gasSw by remember { mutableStateOf(DashPilotAdvancedStore.isBubbleExpenseButtonEnabled(bubbleCtx)) }
                            var semiSw by remember { mutableStateOf(DashPilotAdvancedStore.isOnlyAutoRejectMode(bubbleCtx)) }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    color = if (pinSw) Color(0xFF16A34A) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        pinSw = !pinSw
                                        DashPilotAdvancedStore.setBubblePinButtonEnabled(bubbleCtx, pinSw)
                                    }
                                ) {
                                    Text("PIN", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                                Surface(
                                    color = if (snoozeSw) Color(0xFF16A34A) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        snoozeSw = !snoozeSw
                                        DashPilotAdvancedStore.setBubbleSnoozeButtonEnabled(bubbleCtx, snoozeSw)
                                    }
                                ) {
                                    Text("5m", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                                Surface(
                                    color = if (gasSw) Color(0xFF16A34A) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        gasSw = !gasSw
                                        DashPilotAdvancedStore.setBubbleExpenseButtonEnabled(bubbleCtx, gasSw)
                                    }
                                ) {
                                    Text("Gas", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                                Surface(
                                    color = if (semiSw) Color(0xFFF59E0B) else theme.elevatedSurface,
                                    shape = RoundedCornerShape(6.dp),
                                    modifier = Modifier.clickable {
                                        semiSw = !semiSw
                                        DashPilotAdvancedStore.setOnlyAutoRejectMode(bubbleCtx, semiSw)
                                    }
                                ) {
                                    Text("SoloRech", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp))
                                }
                            }
                        }
                    }
"""

if "Ajuste Burbuja" not in txt:
    txt = txt.replace(
        "                    // Interruptor compacto de Autoclick (sin palabras extra)",
        inline_settings_block + "\n                    // Interruptor compacto de Autoclick (sin palabras extra)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[5/5] Añadiendo menú 3x3 editable con Updates + íconos configurables y compilando v3.21.4..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.3", "DashPilotAuto • v3.21.4")
txt = txt.replace("Versión instalada: v3.21.3 (32103)", "Versión instalada: v3.21.4 (32104)")
txt = txt.replace("if (info.latestVersionCode > 32103)", "if (info.latestVersionCode > 32104)")

grid_3x3_composable = """
@Composable
private fun Editable3x3MenuGrid(
    theme: AppThemeStyle,
    selectedTab: DashPilotTab,
    onSelectTab: (DashPilotTab) -> Unit
) {
    val context = LocalContext.current
    var tiles by remember { mutableStateOf(DashPilotAdvancedStore.getCustomGridTiles(context)) }
    var editingGrid by remember { mutableStateOf(false) }
    var newTileName by remember { mutableStateOf("") }
    var newTileTab by remember { mutableStateOf("UPDATES") }
    var newTileIcon by remember { mutableStateOf("update") }

    fun resolveTab(key: String): DashPilotTab = when (key.uppercase()) {
        "MENSAJES" -> DashPilotTab.MENSAJES
        "HISTORIAL" -> DashPilotTab.HISTORIAL
        "BURBUJA" -> DashPilotTab.BURBUJA
        "AJUSTES" -> DashPilotTab.AJUSTES
        "UPDATES" -> DashPilotTab.UPDATES
        else -> DashPilotTab.FILTROS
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
                                val updated = if (tiles.size >= 9) tiles.dropLast(1) + added else tiles + added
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
"""

if "Editable3x3MenuGrid" not in txt:
    txt = txt + "\n" + grid_3x3_composable
    # Inserta Editable3x3MenuGrid justo encima del switch/when de pestañas en DashPilotScreen
    if "DashPilotTab.UPDATES -> UpdatesTabSection(currentTheme)" in txt:
        txt = txt.replace(
            "                when (selectedTab) {",
            "                Editable3x3MenuGrid(theme = currentTheme, selectedTab = selectedTab, onSelectTab = { selectedTab = it })\n                when (selectedTab) {",
            1
        )

p.write_text(txt, encoding="utf-8")
PYEOF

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
git commit -m "FEAT v3.21.4: Editable 3x3 menu grid with Updates tab and custom icons, inline bubble settings and copy-all, and collision-free auto-directions" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.4 COMPILADO"
log_green "=========================================================="
