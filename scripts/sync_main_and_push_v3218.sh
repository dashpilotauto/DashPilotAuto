#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

log_green "[1/4] Verificando rama y asegurando que el cuadro '+' esté en la cuadrícula principal..."
CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
if [ "$CURRENT_BRANCH" != "main" ]; then
  git checkout main 2>/dev/null || git checkout -b main
  git merge --no-edit "$CURRENT_BRANCH" || true
fi

python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32108", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.8{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

for f in Path("app/src/main/java").rglob("*.kt"):
    txt = f.read_text(encoding="utf-8")
    if "DashPilotAuto • v3.21.7" in txt:
        txt = txt.replace("DashPilotAuto • v3.21.7", "DashPilotAuto • v3.21.8")
    if '"Simulador"' in txt and "PlusMenuTileCard" not in txt and "Icons.Rounded.Add" in txt:
        helper = """
@Composable
private fun PlusMenuTileCard(
    theme: AppThemeStyle,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = theme.cardSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier
            .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Column(
            modifier = Modifier.padding(vertical = 22.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .background(theme.elevatedSurface, RoundedCornerShape(12.dp))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Nueva pestaña",
                    tint = theme.primaryAccent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = "Nueva",
                color = theme.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
"""
        txt = txt + "\n" + helper
        # Busca cualquier bloque que contenga "Simulador" y cierre de fila/columna para añadir la fila abierta con '+'
        idx = txt.find('"Simulador"')
        if idx != -1:
            end_row = txt.find("}", idx)
            if end_row != -1:
                next_end = txt.find("}", end_row + 1)
                insert_pos = (next_end + 1) if next_end != -1 else (end_row + 1)
                plus_row = """
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PlusMenuTileCard(
                    theme = currentTheme,
                    onClick = {},
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.weight(1f))
                Spacer(modifier = Modifier.weight(1f))
            }"""
                txt = txt[:insert_pos] + plus_row + txt[insert_pos:]
    f.write_text(txt, encoding="utf-8")
PYEOF

log_green "[2/4] Compilando APK v3.21.8..."
./gradlew :app:assembleDebug --no-build-cache --console=plain

log_green "[3/4] Sincronizando con origin/main y subiendo a GitHub..."
git add -A
git commit -m "FEAT v3.21.8: Add '+' tile in open 3-column home grid and sync to main" || true
git pull --rebase origin main || log_yellow "Revisa si hubo conflictos de rebase antes de hacer push."
git push origin main

log_green "[4/4] Instalando APK v3.21.8 en el teléfono..."
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_yellow "Conecta el teléfono por USB/ADB o presiona RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_yellow "Conecta el teléfono por USB/ADB o presiona RUN en Android Studio."
else
  log_yellow "ADB no encontrado en PATH; instala app/build/outputs/apk/debug/app-debug.apk desde Android Studio o ADB."
fi

log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.8 SUBIDO Y COMPILADO"
log_green "=========================================================="
