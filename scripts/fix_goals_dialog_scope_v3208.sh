#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.20.8..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3208", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.8{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Corrigiendo alcance de showGoalsEditor dentro de HistoryTabSection.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

hist_p = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
htxt = hist_p.read_text(encoding="utf-8")

# Extrae cualquier bloque if (showGoalsEditor) { ... } que haya quedado fuera
orphan_match = re.search(r"\n\s*if \(showGoalsEditor\) \{.*?\n\s*\}\n", htxt, flags=re.DOTALL)
orphan_block = ""
if orphan_match:
    orphan_block = orphan_match.group(0).strip()
    htxt = htxt[:orphan_match.start()] + "\n" + htxt[orphan_match.end():]

clean_goals_dialog = """    if (showGoalsEditor) {
        var dText by remember(dailyGoal) { mutableStateOf("%.2f".format(dailyGoal)) }
        var wText by remember(weeklyGoal) { mutableStateOf("%.2f".format(weeklyGoal)) }
        AlertDialog(
            onDismissRequest = { showGoalsEditor = false },
            containerColor = theme.cardSurface,
            title = { Text("Metas de Ganancias", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighContrastField(dText, { dText = it }, "Meta diaria ($)", theme, keyboardType = KeyboardType.Decimal)
                    HighContrastField(wText, { wText = it }, "Meta semanal Lun-Dom ($)", theme, keyboardType = KeyboardType.Decimal)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nextD = dText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(1.0) ?: dailyGoal
                        val nextW = wText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(1.0) ?: weeklyGoal
                        AppPrefs.setDailyEarningsGoal(context, nextD)
                        AppPrefs.setWeeklyEarningsGoal(context, nextW)
                        dailyGoal = nextD
                        weeklyGoal = nextW
                        showGoalsEditor = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalsEditor = false }) {
                    Text("Cancelar", color = theme.textSecondary)
                }
            }
        )
    }"""

# Si ya había uno adentro pero mal formado, lo reemplaza; si no, lo inserta antes de DailyEditorDialog
if "if (showGoalsEditor) {" in htxt:
    htxt = re.sub(
        r"    if \(showGoalsEditor\) \{.*?\n    \}",
        clean_goals_dialog,
        htxt,
        count=1,
        flags=re.DOTALL
    )
else:
    target = "\n@Composable\nprivate fun DailyEditorDialog("
    if target in htxt:
        htxt = htxt.replace(target, "\n" + clean_goals_dialog + "\n" + target, 1)

hist_p.write_text(htxt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.7", "DashPilotAuto • v3.20.8")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.20.8 e instalando..."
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
git commit -m "FIX v3.20.8: Move showGoalsEditor dialog inside HistoryTabSection composable scope" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.8 COMPILADO"
log_green "=========================================================="
