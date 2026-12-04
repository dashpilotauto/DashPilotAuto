#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.20.4..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3204", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Añadiendo estado maestro ENCENDER / STOP en AppPrefs.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

if "_masterAppActiveFlow" not in txt:
    txt = txt.replace(
        "private val _botPausedFlow = MutableStateFlow(false)\n    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()",
        """private val _botPausedFlow = MutableStateFlow(false)
    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()

    private val _masterAppActiveFlow = MutableStateFlow(true)
    val masterAppActiveFlow: StateFlow<Boolean> = _masterAppActiveFlow.asStateFlow()"""
    )

master_funcs = """
    fun isMasterAppActive(c: Context): Boolean = prefs(c).getBoolean("master_app_active_v3204", true)

    fun setMasterAppActive(c: Context, active: Boolean) {
        prefs(c).edit().putBoolean("master_app_active_v3204", active).apply()
        _masterAppActiveFlow.value = active
        _botPausedFlow.value = !active
    }
"""

if "setMasterAppActive" not in txt:
    txt = txt.replace(
        "    fun isBotPaused(c: Context)",
        master_funcs + "\n    fun isBotPaused(c: Context)"
    )

if "loadDailyWeeklyFromPrefs(context)" in txt and "_masterAppActiveFlow.value = isMasterAppActive(context)" not in txt:
    txt = txt.replace(
        "loadDailyWeeklyFromPrefs(context)",
        "loadDailyWeeklyFromPrefs(context)\n        _masterAppActiveFlow.value = isMasterAppActive(context)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Respetando estado STOP/ENCENDER en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

old_paused_check = """        if (AppPrefs.isBotPaused(applicationContext)) {
            AppPrefs.setBubbleTouchPassthrough(false)
            return
        }"""

new_paused_check = """        if (!AppPrefs.isMasterAppActive(applicationContext) || AppPrefs.isBotPaused(applicationContext)) {
            AppPrefs.setBubbleTouchPassthrough(false)
            return
        }"""

if old_paused_check in txt:
    txt = txt.replace(old_paused_check, new_paused_check)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Añadiendo interruptor circular centrado ENCENDER / STOP en la pestaña Inicio de DashPilotScreen.kt y compilando v3.20.4..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.20.3", "DashPilotAuto • v3.20.4")

if "import androidx.compose.foundation.shape.CircleShape" not in txt:
    txt = txt.replace(
        "import androidx.compose.foundation.shape.RoundedCornerShape",
        "import androidx.compose.foundation.shape.CircleShape\nimport androidx.compose.foundation.shape.RoundedCornerShape"
    )

if "val masterActive by AppPrefs.masterAppActiveFlow.collectAsState()" not in txt:
    txt = txt.replace(
        "val theme by AppPrefs.themeStyleFlow.collectAsState()",
        "val theme by AppPrefs.themeStyleFlow.collectAsState()\n    val masterActive by AppPrefs.masterAppActiveFlow.collectAsState()"
    )

circle_switch_composable = """
@Composable
private fun CenteredMasterCircleSwitch(
    theme: AppThemeStyle,
    isActive: Boolean,
    onToggleMaster: (Boolean) -> Unit
) {
    val circleBg = if (isActive) Color(0xFF052E16) else Color(0xFF450A0A)
    val circleBorder = if (isActive) Color(0xFF22C55E) else Color(0xFFEF4444)
    val labelText = if (isActive) "ENCENDER" else "STOP"
    val labelColor = if (isActive) Color(0xFF4ADE80) else Color(0xFFF87171)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Surface(
            color = circleBg,
            shape = CircleShape,
            modifier = Modifier
                .size(92.dp)
                .border(3.dp, circleBorder, CircleShape)
                .clickable { onToggleMaster(!isActive) }
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (isActive) Icons.Rounded.PowerSettingsNew else Icons.Rounded.StopCircle,
                    contentDescription = labelText,
                    tint = labelColor,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = labelText,
                    color = labelColor,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                )
            }
        }
        Text(
            text = if (isActive) "Funciones y burbuja activas" else "Todas las funciones y burbuja detenidas",
            color = theme.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
"""

if "CenteredMasterCircleSwitch" not in txt:
    txt = txt + "\n" + circle_switch_composable

target_inicio = """            AppMenuTab.INICIO -> {
                item { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }"""

replacement_inicio = """            AppMenuTab.INICIO -> {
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
                item { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }"""

if target_inicio in txt:
    txt = txt.replace(target_inicio, replacement_inicio)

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
git commit -m "V3.20.4: Add centered circular ENCENDER / STOP master switch in Inicio tab controlling all app functions and bubble" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.4 COMPILADO"
log_green "=========================================================="
