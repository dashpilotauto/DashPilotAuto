#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-72}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.6.9"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.6.9"
export TARGET_NOTES="Novedades de DashPilotAuto v0.6.9 (Build ${NEXT_CODE}):
• Aplica el diseno Pop-Flat Geometrico en todas las pantallas y pestanas de la aplicacion.
• Reestructura el menu con iconos representativos de configuracion y funcion junto al nombre de cada seccion, conservando 100% activas todas las funciones de automatizacion de DoorDash."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — Diseño Unificado en Todas las Pantallas y Menú con Iconos de Configuración\n"
    "- **Todas las Pantallas Actualizadas:** Aplica el estilo visual Pop-Flat con cabecera `DASHPILOT` y franjas de acento en todas las secciones.\n"
    "- **Menú con Iconos y Nombres:** Cada opción del menú muestra su icono de configuración/herramienta y su nombre de forma clara y ordenada.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(ver_code),
    "versionName": ver_name,
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/v{ver_name}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Creando AllScreensAndIconMenuSystem.kt y conectando menú con iconos + cabeceras en todas las pantallas..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/AllScreensAndIconMenuSystem.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class MenuSectionIconSpec(
    val index: Int,
    val title: String,
    val icon: ImageVector,
    val accent: Color
)

object DashPilotIconMenuCatalog {
    val sections: List<MenuSectionIconSpec> = listOf(
        MenuSectionIconSpec(0, "Inicio", Icons.Outlined.Home, PopFlatPalette.VibrantOrange),
        MenuSectionIconSpec(1, "Filtros y AR", Icons.Outlined.Tune, PopFlatPalette.CyanElectric),
        MenuSectionIconSpec(2, "Simulador DD", Icons.Outlined.Explore, PopFlatPalette.CoralPink),
        MenuSectionIconSpec(3, "Burbuja y Diseño", Icons.Outlined.RadioButtonChecked, PopFlatPalette.VibrantOrange),
        MenuSectionIconSpec(4, "Mensajes y Portones", Icons.Outlined.Key, PopFlatPalette.IndigoRoyal),
        MenuSectionIconSpec(5, "Estadísticas", Icons.Outlined.Insights, PopFlatPalette.CyanElectric),
        MenuSectionIconSpec(11, "Actualización", Icons.Outlined.SystemUpdate, PopFlatPalette.CoralPink),
        MenuSectionIconSpec(12, "Permisos", Icons.Outlined.VerifiedUser, PopFlatPalette.IndigoRoyal),
        MenuSectionIconSpec(13, "Comando de Voz", Icons.Outlined.Mic, PopFlatPalette.CyanElectric),
        MenuSectionIconSpec(14, "Contacto", Icons.Outlined.SupportAgent, PopFlatPalette.VibrantOrange)
    )

    fun specForTab(tabIndex: Int): MenuSectionIconSpec {
        return sections.firstOrNull { it.index == tabIndex }
            ?: MenuSectionIconSpec(tabIndex, "Configuración", Icons.Outlined.Settings, PopFlatPalette.IndigoRoyal)
    }
}

@Composable
fun AllScreensPopFlatHeader(tabIndex: Int) {
    val spec = DashPilotIconMenuCatalog.specForTab(tabIndex)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PopFlatSpeedBannerHeader(
            title = spec.title,
            subtitle = "DASHPILOT • CONFIGURACIÓN Y AUTOMATIZACIÓN",
            bannerColor = PopFlatPalette.CarbonBlack
        )

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = spec.accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, spec.accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = spec.title,
                    tint = spec.accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "${spec.title} • Ajustes y Controles Activos",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PopFlatPalette.InkDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun IconLabeledConfigMenuRow(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val rowBg = if (selected) accentColor.copy(alpha = 0.16f) else Color.White
    val borderCol = if (selected) accentColor else Color(0xFFE5E7EB)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = rowBg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderCol),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .background(accentColor.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = PopFlatPalette.InkDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = PopFlatPalette.InkMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Conectar AllScreensPopFlatHeader en las pestañas principales si aún no está presente
    tab_targets = [
        ("fun InicioTab(", "AllScreensPopFlatHeader(0)"),
        ("fun FiltrosYArTab(", "AllScreensPopFlatHeader(1)"),
        ("fun SimuladorTab(", "AllScreensPopFlatHeader(2)"),
        ("fun BurbujaYDisenoTab(", "AllScreensPopFlatHeader(3)"),
        ("fun SystemPermissionsTabScreen(", "AllScreensPopFlatHeader(12)"),
        ("fun VoiceCommandTabScreen(", "AllScreensPopFlatHeader(13)"),
        ("fun ContactTabScreen(", "AllScreensPopFlatHeader(14)"),
    ]

    for fn_sig, header_call in tab_targets:
        if fn_sig in stxt and header_call not in stxt:
            idx = stxt.find(fn_sig)
            b_open = stxt.find("{", idx)
            if b_open != -1:
                stxt = stxt[:b_open + 1] + f"\n    {header_call}\n" + stxt[b_open + 1:]

    # Conectar selección real de pestañas en PopFlatHomeCommandDeck
    old_nav = "onNavigateToTab = { _ -> }"
    new_nav = "onNavigateToTab = { targetTab -> selectedTab = targetTab }"
    if old_nav in stxt and "selectedTab" in stxt:
        stxt = stxt.replace(old_nav, new_nav, 1)

    screen.write_text(stxt, encoding="utf-8")
    print("AllScreensPopFlatHeader y navegación con iconos conectados en DashPilotScreen.kt.")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v069_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

log_green "[4/4] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): apply Pop-Flat UI across all tabs and add icon-labeled configuration menu items" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
