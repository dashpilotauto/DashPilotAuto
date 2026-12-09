#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y agregando insignia '*' rojo en cuadros con nuevas funciones..."
git add -A
git commit -m "BACKUP before v3.23.10 red asterisk indicator on updated tabs" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: estado reactivo para pestañas con funciones nuevas en la versión actual
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")

if "val tabsWithNewFeatures = mutableStateListOf" not in ptxt:
    if "import androidx.compose.runtime.mutableStateListOf" not in ptxt:
        ptxt = ptxt.replace(
            "import androidx.compose.runtime.mutableStateOf",
            "import androidx.compose.runtime.mutableStateListOf\nimport androidx.compose.runtime.mutableStateOf",
            1,
        )
    helper_new_tabs = '''    val tabsWithNewFeatures = mutableStateListOf("VOZ", "BURBUJA", "FILTROS_AR")

    fun hasNewFeaturesForTab(tabName: String): Boolean = tabsWithNewFeatures.contains(tabName)

    fun markTabNewFeaturesSeen(tabName: String) {
        tabsWithNewFeatures.remove(tabName)
    }
'''
    anchor_prefs = "    var voiceTtsConfirmationEnabled by mutableStateOf(true)"
    if anchor_prefs in ptxt:
        ptxt = ptxt.replace(anchor_prefs, anchor_prefs + "\n\n" + helper_new_tabs, 1)
    else:
        ptxt = ptxt.replace("object AppPrefs {", "object AppPrefs {\n" + helper_new_tabs, 1)
    prefs_path.write_text(ptxt, encoding="utf-8")
    print("OK: Estado tabsWithNewFeatures añadido en AppPrefs.kt.")

# 2. DashPilotScreen.kt: dibujar '*' rojo dentro del cuadro de la pestaña y marcar como visto al abrirla
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

old_menu_pair = '''        pair.forEach { tab ->
            androidx.compose.material3.Card(
                onClick = { onSelectTab(tab) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(theme.cardCornerDp.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = theme.cardSurface),
                border = androidx.compose.foundation.BorderStroke(theme.borderWidthDp.dp, theme.borderColor),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.title,
                        tint = theme.primaryAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = tab.title,
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                }
            }
        }'''

new_menu_pair = '''        pair.forEach { tab ->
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
        }'''

if "hasNewBadge" not in stxt:
    if old_menu_pair not in stxt:
        raise SystemExit("ERROR: No se encontró el bloque exacto de MenuPairRow en DashPilotScreen.kt")
    stxt = stxt.replace(old_menu_pair, new_menu_pair, 1)
    screen_path.write_text(stxt, encoding="utf-8")
    print("OK: Asterisco rojo '*' agregado en MenuPairRow de DashPilotScreen.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32310_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.10 (32310)..."
bash scripts/build_and_publish_release.sh "3.23.10" "32310" "Agrega insignia con asterisco rojo (*) dentro de los cuadros de pestañas con funciones nuevas en el menú principal."

log_green "[ 92%] Instalando APK en teléfono vía ADB y abriendo DashPilotAuto..."
if command -v adb >/dev/null 2>&1; then
    adb install -r app/build/outputs/apk/debug/app-debug.apk || true
    adb shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
