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

log_green "[1/4] Respaldando versión actual v3.22.0 (APK + etiqueta Git backup-v3.22.0)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.0-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.0: Snapshot before v3.22.1 Updates tile and inert '+' tile" || true
git tag -f backup-v3.22.0 HEAD

log_green "[2/4] Actualizando versión a v3.22.1 (versionCode 32201)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32201", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.1{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[3/4] Actualizando DashPilotScreen.kt con cuadro Updates y cuadro con solo el ícono '+' sin acción..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.22.0", "DashPilotAuto • v3.22.1")
txt = txt.replace("Versión instalada: v3.22.0 (32200)", "Versión instalada: v3.22.1 (32201)")
txt = txt.replace("if (info.latestVersionCode > 32200)", "if (info.latestVersionCode > 32201)")

# 1. Asegura que UPDATES esté en AppMenuTab
if "UPDATES(" not in txt and 'SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed)' in txt:
    txt = txt.replace(
        'SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed)',
        'SIMULADOR("Simulador", "Simulador", Icons.Rounded.Speed),\n    UPDATES("Updates", "Updates", Icons.Rounded.SystemUpdate)'
    )

# 2. Asegura que when (currentSelection) tenga AppMenuTab.UPDATES -> UpdatesTabSection(theme)
if "AppMenuTab.UPDATES ->" not in txt and "AppMenuTab.HISTORIAL ->" in txt:
    txt = txt.replace(
        "            AppMenuTab.HISTORIAL -> {\n                item { HistoryTabSection(theme) }\n            }",
        "            AppMenuTab.HISTORIAL -> {\n                item { HistoryTabSection(theme) }\n            }\n\n            AppMenuTab.UPDATES -> {\n                item { UpdatesTabSection(theme) }\n            }"
    )

# 3. Reemplaza ThreeByThreeLauncherGrid para mostrar las pestañas de AppMenuTab (incluyendo Updates)
# y un cuadro con solo el ícono '+' sin ninguna acción ni comando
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
                        text = "DashPilotAuto • v3.22.1",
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
}"""

if old_grid_fn:
    txt = txt[:old_grid_fn.start()] + new_grid_fn + txt[old_grid_fn.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.1 y guardando copia nombrada DashPilotAuto-v3.22.1-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.1-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.1-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FEAT v3.22.1: Add Updates tab tile and single inert '+' icon tile without action or command" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.1 COMPILADO"
log_green "Respaldo v3.22.0: backups/DashPilotAuto-v3.22.0-backup.apk (tag: backup-v3.22.0)"
log_green "APK v3.22.1: $NAMED_APK"
log_green "=========================================================="
