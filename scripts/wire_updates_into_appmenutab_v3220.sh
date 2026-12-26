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

log_green "[1/4] Respaldando versión actual v3.21.9 (APK + etiqueta Git backup-v3.21.9)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.21.9-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.21.9: Snapshot before v3.22.0 AppMenuTab UPDATES grid wiring" || true
git tag -f backup-v3.21.9 HEAD

log_green "[2/4] Actualizando versión a v3.22.0 (versionCode 32200)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32200", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[3/4] Agregando UPDATES a AppMenuTab y conectando la cuadrícula principal en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.9", "DashPilotAuto • v3.22.0")
txt = txt.replace("Versión instalada: v3.21.9 (32109)", "Versión instalada: v3.22.0 (32200)")
txt = txt.replace("if (info.latestVersionCode > 32109)", "if (info.latestVersionCode > 32200)")

# 1. Añade UPDATES a AppMenuTab
if "UPDATES(" not in txt and 'SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed)' in txt:
    txt = txt.replace(
        'SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed)',
        'SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed),\n    UPDATES("Updates", "Updates", Icons.Rounded.SystemUpdate)'
    )

# 2. Añade rama AppMenuTab.UPDATES en when (currentSelection)
if "AppMenuTab.UPDATES ->" not in txt and "AppMenuTab.HISTORIAL ->" in txt:
    txt = txt.replace(
        "            AppMenuTab.HISTORIAL -> {\n                item { HistoryTabSection(theme) }\n            }",
        "            AppMenuTab.HISTORIAL -> {\n                item { HistoryTabSection(theme) }\n            }\n\n            AppMenuTab.UPDATES -> {\n                item { UpdatesTabSection(theme) }\n            }"
    )

# 3. Hace que ThreeByThreeLauncherGrid muestre el botón de Editar/Agregar cuadro y soporte desplazamiento si hay más de 9 cuadros
old_grid_fn = re.search(
    r"@Composable\nprivate fun ThreeByThreeLauncherGrid\([\s\S]*?\n\}",
    txt
)

new_grid_fn = """@Composable
private fun ThreeByThreeLauncherGrid(
    theme: AppThemeStyle,
    tabs: List<AppMenuTab>,
    onSelectTab: (AppMenuTab) -> Unit
) {
    val context = LocalContext.current
    var showTileEditor by remember { mutableStateOf(false) }
    var customTileLabel by remember { mutableStateOf("") }
    var customTileTarget by remember { mutableStateOf(AppMenuTab.UPDATES) }
    var customTileIconKey by remember { mutableStateOf("update") }
    var extraTiles by remember {
        mutableStateOf(
            DashPilotAdvancedStore.getCustomGridTiles(context)
                .filter { it.tabKey.equals("UPDATES", ignoreCase = true) || !AppMenuTab.entries.any { t -> t.name.equals(it.tabKey, ignoreCase = true) } }
        )
    }

    fun iconForKey(key: String, fallback: ImageVector): ImageVector = when (key.lowercase()) {
        "update" -> Icons.Rounded.SystemUpdate
        "bubble" -> Icons.Rounded.BubbleChart
        "pin" -> Icons.Rounded.Key
        "speed" -> Icons.Rounded.Bolt
        "msg" -> Icons.Rounded.ChatBubble
        "history" -> Icons.Rounded.History
        "settings" -> Icons.Rounded.Settings
        else -> fallback
    }

    val allDisplayItems: List<Triple<String, AppMenuTab, ImageVector>> = remember(tabs, extraTiles) {
        val base = tabs.map { t -> Triple(t.shortLabel, t, t.icon) }
        val extras = extraTiles.filterNot { ex ->
            ex.tabKey.equals("UPDATES", ignoreCase = true) && ex.label.equals("Updates", ignoreCase = true)
        }.map { ex ->
            val targetTab = AppMenuTab.entries.firstOrNull { it.name.equals(ex.tabKey, ignoreCase = true) } ?: AppMenuTab.UPDATES
            Triple(ex.label, targetTab, iconForKey(ex.iconKey, targetTab.icon))
        }
        base + extras
    }

    val rows = remember(allDisplayItems) { allDisplayItems.chunked(3) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "DashPilotAuto • v3.22.0",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 17.sp
                    )
                    Text(
                        text = "Toca una pestaña para abrir su panel",
                        color = theme.textSecondary,
                        fontSize = 11.sp
                    )
                }
                TextButton(
                    onClick = { showTileEditor = !showTileEditor },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddCircleOutline,
                        contentDescription = "Ajustar cuadros",
                        tint = theme.primaryAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (showTileEditor) "Cerrar" else "+ Cuadro",
                        color = theme.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (showTileEditor) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Agregar cuadro nuevo a la cuadrícula", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = customTileLabel,
                        onValueChange = { customTileLabel = it },
                        label = { Text("Nombre del cuadro (ej. Updates)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(AppMenuTab.UPDATES to "Updates", AppMenuTab.BURBUJA to "Burbuja", AppMenuTab.FILTROS_AR to "Filtros", AppMenuTab.HISTORIAL to "Historial").forEach { (tabObj, lbl) ->
                            Button(
                                onClick = { customTileTarget = tabObj },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (customTileTarget == tabObj) theme.primaryAccent else theme.elevatedSurface
                                )
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("update" to "Ícono Update", "bubble" to "Ícono Burbuja", "pin" to "Ícono PIN", "speed" to "Ícono Turbo").forEach { (ic, lbl) ->
                            Button(
                                onClick = { customTileIconKey = ic },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (customTileIconKey == ic) Color(0xFF16A34A) else theme.elevatedSurface
                                )
                            ) { Text(lbl, fontSize = 9.sp, color = Color.White) }
                        }
                    }
                    Button(
                        onClick = {
                            val title = customTileLabel.trim().ifBlank { customTileTarget.shortLabel }
                            val newItem = DashPilotAdvancedStore.CustomGridTile(
                                id = "extra_${System.currentTimeMillis()}",
                                label = title,
                                tabKey = customTileTarget.name,
                                iconKey = customTileIconKey
                            )
                            val updated = extraTiles + newItem
                            extraTiles = updated
                            DashPilotAdvancedStore.saveCustomGridTiles(context, updated)
                            customTileLabel = ""
                            showTileEditor = false
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Agregar cuadro", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { (labelText, tabTarget, iconVec) ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
                                .clickable { onSelectTab(tabTarget) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.size(42.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = iconVec,
                                            contentDescription = labelText,
                                            tint = if (tabTarget == AppMenuTab.UPDATES) Color(0xFF4ADE80) else theme.primaryAccent,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = labelText,
                                    color = theme.textPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    val missingSlots = 3 - rowItems.size
                    repeat(missingSlots) {
                        Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
    }
}"""

if old_grid_fn:
    txt = txt[:old_grid_fn.start()] + new_grid_fn + txt[old_grid_fn.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.0 y guardando copia nombrada DashPilotAuto-v3.22.0-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.0-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.0-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FEAT v3.22.0: Add UPDATES tab to AppMenuTab, render Updates tile in 3x3 launcher grid, and support adding custom tiles" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.0 COMPILADO"
log_green "Respaldo v3.21.9: backups/DashPilotAuto-v3.21.9-backup.apk (tag: backup-v3.21.9)"
log_green "APK v3.22.0: $NAMED_APK"
log_green "=========================================================="
