#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

log_green "[1/4] Respaldando versión actual v3.21.8 (APK + etiqueta Git backup-v3218)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.21.8-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.21.8: Snapshot before v3.21.9 launcher grid wiring" || true
git tag -f backup-v3218 HEAD

log_green "[2/4] Actualizando versión a v3.21.9 (versionCode 32109)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32109", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.9{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[3/4] Conectando la cuadrícula principal de DashPilotScreen.kt con Updates y el editor de cuadros..."
python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Asegura que los 9 cuadros originales + Updates vengan por defecto en DashPilotAdvancedSuite.kt
adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
adv_txt = adv_p.read_text(encoding="utf-8")

old_defaults = re.search(r"val defaults = listOf\(.*?\n        \)", adv_txt, flags=re.DOTALL)
new_defaults = """val defaults = listOf(
            CustomGridTile("t1", "Inicio", "INICIO", "home"),
            CustomGridTile("t2", "Filtros", "FILTROS", "filter"),
            CustomGridTile("t3", "Mensajes", "MENSAJES", "msg"),
            CustomGridTile("t4", "Historial", "HISTORIAL", "history"),
            CustomGridTile("t5", "Usuarios", "USUARIOS", "users"),
            CustomGridTile("t6", "Burbuja", "BURBUJA", "bubble"),
            CustomGridTile("t7", "Paquetes", "PAQUETES", "packages"),
            CustomGridTile("t8", "Temas", "TEMAS", "themes"),
            CustomGridTile("t9", "Simulador", "SIMULADOR", "sim"),
            CustomGridTile("t10", "Updates", "UPDATES", "update")
        )"""
if old_defaults:
    adv_txt = adv_txt[:old_defaults.start()] + new_defaults + adv_txt[old_defaults.end():]
adv_p.write_text(adv_txt, encoding="utf-8")

# 2. Actualiza DashPilotScreen.kt para que la pantalla inicial muestre todos los cuadros (incluyendo Updates) y el editor
p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.8", "DashPilotAuto • v3.21.9")
txt = txt.replace("Versión instalada: v3.21.8 (32108)", "Versión instalada: v3.21.9 (32109)")
txt = txt.replace("if (info.latestVersionCode > 32108)", "if (info.latestVersionCode > 32109)")

# Añade iconos y mapeo de todas las pestañas reales en resolveTab y resolveIcon
old_resolve_icon = re.search(r"fun resolveIcon\(key: String\) = when \(key\.lowercase\(\)\) \{.*?\n    \}", txt, flags=re.DOTALL)
new_resolve_icon = """fun resolveIcon(key: String) = when (key.lowercase()) {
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
    }"""
if old_resolve_icon:
    txt = txt[:old_resolve_icon.start()] + new_resolve_icon + txt[old_resolve_icon.end():]

# Permite hasta 12 cuadros (4 filas de 3) sin borrar Simulador al agregar Updates
txt = txt.replace("if (tiles.size >= 9) tiles.dropLast(1) + added else tiles + added", "if (tiles.size >= 12) tiles.dropLast(1) + added else tiles + added")

# Inyecta la tarjeta de Updates y el botón de personalización justo debajo del encabezado "Toca una pestaña para abrir su panel"
launcher_header_anchor = 'Text("Toca una pestaña para abrir su panel"'
if launcher_header_anchor in txt and "OpenScrollable3ColLauncherGrid" not in txt:
    launcher_widget = """
@Composable
private fun OpenScrollable3ColLauncherGrid(
    theme: AppThemeStyle,
    onOpenTile: (String) -> Unit
) {
    val context = LocalContext.current
    var tiles by remember {
        mutableStateOf(
            DashPilotAdvancedStore.getCustomGridTiles(context).let { current ->
                if (current.none { it.tabKey.equals("UPDATES", true) }) {
                    val merged = current + DashPilotAdvancedStore.CustomGridTile("t_updates", "Updates", "UPDATES", "update")
                    DashPilotAdvancedStore.saveCustomGridTiles(context, merged)
                    merged
                } else current
            }
        )
    }
    var showEditor by remember { mutableStateOf(false) }
    var customTitle by remember { mutableStateOf("") }
    var customDest by remember { mutableStateOf("UPDATES") }
    var customIcon by remember { mutableStateOf("update") }

    fun iconFor(k: String) = when (k.lowercase()) {
        "home" -> Icons.Rounded.Home
        "filter" -> Icons.Rounded.Tune
        "msg" -> Icons.Rounded.Chat
        "history" -> Icons.Rounded.History
        "users" -> Icons.Rounded.People
        "bubble" -> Icons.Rounded.BubbleChart
        "packages" -> Icons.Rounded.Apps
        "themes" -> Icons.Rounded.Palette
        "sim" -> Icons.Rounded.Speed
        "update" -> Icons.Rounded.SystemUpdate
        "pin" -> Icons.Rounded.Key
        else -> Icons.Rounded.Bolt
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Accesos Rápidos (${tiles.size})", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Black)
            TextButton(
                onClick = { showEditor = !showEditor },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(15.dp), tint = theme.primaryAccent)
                Spacer(Modifier.width(4.dp))
                Text(if (showEditor) "Cerrar editor" else "Agregar / Editar cuadro", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (showEditor) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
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
                        listOf("UPDATES" to "Updates", "BURBUJA" to "Burbuja", "FILTROS" to "Filtros", "HISTORIAL" to "Historial").forEach { (dest, lbl) ->
                            Button(
                                onClick = { customDest = dest },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (customDest == dest) theme.primaryAccent else theme.elevatedSurface)
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("update" to "Update", "bubble" to "Burbuja", "pin" to "PIN", "speed" to "Turbo").forEach { (ic, lbl) ->
                            Button(
                                onClick = { customIcon = ic },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (customIcon == ic) Color(0xFF16A34A) else theme.elevatedSurface)
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val title = customTitle.trim().ifBlank { "Updates" }
                                val next = tiles + DashPilotAdvancedStore.CustomGridTile(
                                    id = "tile_${System.currentTimeMillis()}",
                                    label = title,
                                    tabKey = customDest,
                                    iconKey = customIcon
                                )
                                tiles = next
                                DashPilotAdvancedStore.saveCustomGridTiles(context, next)
                                customTitle = ""
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                        ) { Text("Guardar cuadro", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold) }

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

        tiles.chunked(3).forEach { rowItems ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (i in 0 until 3) {
                    val item = rowItems.getOrNull(i)
                    if (item != null) {
                        Surface(
                            color = theme.cardSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(112.dp)
                                .border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
                                .clickable { onOpenTile(item.tabKey) }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(iconFor(item.iconKey), contentDescription = item.label, tint = Color(0xFF3B82F6), modifier = Modifier.size(22.dp))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(item.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
"""
    txt = txt + "\n" + launcher_widget

    # Añade fila directa con el cuadro Updates debajo de la cuadrícula de 9 cuadros existente en el modo launcher
    sim_card_end = re.search(r'("Simulador".*?\}\s*\}\s*\})', txt, flags=re.DOTALL)
    if sim_card_end and "UpdatesTileDirectRow" not in txt:
        direct_updates_row = """
                // UpdatesTileDirectRow: Fila adicional con el cuadro Updates y acceso a personalizar cuadros
                Spacer(Modifier.height(10.dp))
                OpenScrollable3ColLauncherGrid(
                    theme = currentTheme,
                    onOpenTile = { destKey ->
                        val match = enumValues<""" + (re.search(r"var\s+selectedTab\s+by\s+remember\s*\{\s*mutableStateOf\(\s*([A-Za-z0-9_]+)\.", txt).group(1) if re.search(r"var\s+selectedTab\s+by\s+remember\s*\{\s*mutableStateOf\(\s*([A-Za-z0-9_]+)\.", txt) else "ScreenTab") + """>().firstOrNull {
                            it.name.equals(destKey, ignoreCase = true) ||
                            (destKey == "UPDATES" && it.name.contains("UPDATE", ignoreCase = true)) ||
                            (destKey == "BURBUJA" && it.name.contains("BURBUJA", ignoreCase = true)) ||
                            (destKey == "FILTROS" && it.name.contains("FILTRO", ignoreCase = true)) ||
                            (destKey == "MENSAJES" && it.name.contains("MENSAJE", ignoreCase = true)) ||
                            (destKey == "HISTORIAL" && it.name.contains("HISTORIAL", ignoreCase = true)) ||
                            (destKey == "INICIO" && it.name.contains("INICIO", ignoreCase = true))
                        }
                        if (match != null) {
                            selectedTab = match
                            showLauncherMenu = false
                        }
                    }
                )
"""
        txt = txt[:sim_card_end.end()] + direct_updates_row + txt[sim_card_end.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.21.9 y guardando copia nombrada DashPilotAuto-v3.21.9-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.21.9-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.21.9-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FEAT v3.21.9: Render Updates tile and customizable 3-col grid directly in launcher view" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.9 COMPILADO"
log_green "Respaldo v3.21.8: backups/DashPilotAuto-v3.21.8-backup.apk (tag: backup-v3218)"
log_green "APK v3.21.9: $NAMED_APK"
log_green "=========================================================="
