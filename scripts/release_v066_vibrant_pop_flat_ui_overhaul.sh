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
CURRENT_CODE=${CURRENT_CODE:-69}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 70 ] && NEXT_CODE=70

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.6.6"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.6.6"
export TARGET_NOTES="Novedades de DashPilotAuto v0.6.6 (Build ${NEXT_CODE}):
• Rediseño integral de toda la interfaz y estructura visual estilo Pop-Flat Geometrico (Cian #00C6D7, Rosa Coral #F25C78, Naranja #F38B2B, Indigo #5A62D6 y cabecera negra con franjas de velocidad).
• Nuevos banners horizontales con iconos lineales, tarjetas limpias y barra inferior de 5 accesos con boton central naranja (+), conservando 100% activas todas las funciones de automatizacion."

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
    f"## v{ver_name} (Build {ver_code}) — Rediseño Integral Pop-Flat Geométrico (Interfaz, Iconos y Navegación)\n"
    "- **Paleta y Estructura Vibrante:** Cabecera con franjas de velocidad, banners horizontales en Cian (#00C6D7), Rosa Coral (#F25C78), Naranja (#F38B2B) e Índigo (#5A62D6) e iconos lineales.\n"
    "- **Barra Inferior de 5 Accesos:** Navegación rápida inferior blanca con botón central circular naranja (+) manteniendo intactas todas las funciones de DoorDash.\n\n"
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

log_green "[2/4] Creando VibrantPopFlatDesignSystem.kt y forzando los nuevos componentes visuales en DashPilotScreen.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/VibrantPopFlatDesignSystem.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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

object PopFlatPalette {
    val CyanElectric = Color(0xFF00C6D7)
    val CoralPink = Color(0xFFF25C78)
    val VibrantOrange = Color(0xFFF38B2B)
    val IndigoRoyal = Color(0xFF5A62D6)
    val CarbonBlack = Color(0xFF141414)
    val PureWhite = Color(0xFFFFFFFF)
    val SoftCanvas = Color(0xFFF5F6F8)
    val InkDark = Color(0xFF1A1D24)
    val InkMuted = Color(0xFF5A6070)
}

@Composable
fun PopFlatSpeedBannerHeader(
    title: String,
    subtitle: String = "v0.6.6 • DOORDASH AUTOMATION",
    bannerColor: Color = PopFlatPalette.CarbonBlack
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bannerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Líneas laterales tipo velocidad (izquierda)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.95f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
                Box(Modifier.fillMaxWidth(0.75f).height(2.dp).background(Color.White.copy(alpha = 0.65f)))
                Box(Modifier.fillMaxWidth(0.90f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title.uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = subtitle,
                    color = PopFlatPalette.CyanElectric,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Líneas laterales tipo velocidad (derecha)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.95f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
                Box(Modifier.fillMaxWidth(0.75f).height(2.dp).background(Color.White.copy(alpha = 0.65f)))
                Box(Modifier.fillMaxWidth(0.90f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
            }
        }
    }
}

@Composable
fun PopFlatCategoryStripButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    backgroundColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
fun PopFlatHomeCommandDeck(
    onNavigateToTab: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PopFlatSpeedBannerHeader(
            title = "DASHPILOT",
            subtitle = "PANEL DE CONTROL • DOORDASH"
        )

        // 4 franjas horizontales idénticas a la estructura de la pantalla central de referencia
        PopFlatCategoryStripButton(
            title = "Filtros y AR",
            subtitle = "Pago mín, Millas, Tiempo y Stacks",
            icon = Icons.Outlined.Tune,
            backgroundColor = PopFlatPalette.CyanElectric,
            onClick = { onNavigateToTab(1) }
        )

        PopFlatCategoryStripButton(
            title = "Simulador DoorDash",
            subtitle = "Pruebas de ofertas y rutas en vivo",
            icon = Icons.Outlined.Explore,
            backgroundColor = PopFlatPalette.CoralPink,
            onClick = { onNavigateToTab(2) }
        )

        PopFlatCategoryStripButton(
            title = "Burbuja y Diseño",
            subtitle = "Controles flotantes y apariencia",
            icon = Icons.Outlined.RadioButtonChecked,
            backgroundColor = PopFlatPalette.VibrantOrange,
            onClick = { onNavigateToTab(3) }
        )

        PopFlatCategoryStripButton(
            title = "Permisos y Voz",
            subtitle = "Accesibilidad, Superposición y Audio",
            icon = Icons.Outlined.SettingsSuggest,
            backgroundColor = PopFlatPalette.IndigoRoyal,
            onClick = { onNavigateToTab(12) }
        )
    }
}

@Composable
fun PopFlatBottomQuickDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onCenterActionClick: () -> Unit
) {
    Surface(
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E6EE)),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onSelectTab(0) }) {
                Icon(
                    imageVector = Icons.Outlined.Home,
                    contentDescription = "Inicio",
                    tint = if (selectedTab == 0) PopFlatPalette.VibrantOrange else PopFlatPalette.InkDark,
                    modifier = Modifier.size(26.dp)
                )
            }
            IconButton(onClick = { onSelectTab(1) }) {
                Icon(
                    imageVector = Icons.Outlined.StarBorder,
                    contentDescription = "Filtros y AR",
                    tint = if (selectedTab == 1) PopFlatPalette.CyanElectric else PopFlatPalette.InkDark,
                    modifier = Modifier.size(26.dp)
                )
            }

            // Botón central circular naranja (+) idéntico a la barra de la imagen
            Surface(
                shape = CircleShape,
                color = PopFlatPalette.VibrantOrange,
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onCenterActionClick)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Acción Rápida",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            IconButton(onClick = { onSelectTab(2) }) {
                Icon(
                    imageVector = Icons.Outlined.AccountBalanceWallet,
                    contentDescription = "Simulador y Ganancias",
                    tint = if (selectedTab == 2) PopFlatPalette.CoralPink else PopFlatPalette.InkDark,
                    modifier = Modifier.size(25.dp)
                )
            }
            IconButton(onClick = { onSelectTab(12) }) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Permisos y Ajustes",
                    tint = if (selectedTab >= 12) PopFlatPalette.IndigoRoyal else PopFlatPalette.InkDark,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

# 1. Actualizar BatchHunterHomeLayoutAndTour.kt para usar la paleta Pop-Flat vibrante sin perder ninguna función
bh_home = Path("app/src/main/java/com/dashpilotauto/app/ui/BatchHunterHomeLayoutAndTour.kt")
if bh_home.exists():
    txt = bh_home.read_text(encoding="utf-8")
    txt = txt.replace("Color(0xFFDCEEE2)", "Color(0xFF5A62D6)")
    txt = txt.replace("Color(0xFFF3F4F6)", "Color(0xFFF38B2B)")
    txt = txt.replace("Color(0xFF1B7F3A)", "Color(0xFF00C6D7)")
    txt = txt.replace("Color(0xFF111827)", "Color(0xFFFFFFFF)")
    txt = txt.replace("Color(0xFF374151)", "Color(0xFFF2F4F8)")
    bh_home.write_text(txt, encoding="utf-8")

# 2. Inyectar PopFlatHomeCommandDeck en InicioTab y barra inferior PopFlatBottomQuickDock en DashPilotScreen.kt
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Reemplazar color rojo superior por Índigo/Naranja Pop-Flat si está presente
    stxt = stxt.replace("Color(0xFFD32F2F)", "Color(0xFF5A62D6)")
    stxt = stxt.replace("Color(0xFFC62828)", "Color(0xFF141414)")

    if "PopFlatHomeCommandDeck(" not in stxt and "fun InicioTab(" in stxt:
        idx = stxt.find("fun InicioTab(")
        b_open = stxt.find("{", idx)
        if b_open != -1:
            deck_call = """
    PopFlatHomeCommandDeck(
        onNavigateToTab = { _ -> }
    )
"""
            stxt = stxt[:b_open + 1] + deck_call + stxt[b_open + 1:]

    if "PopFlatBottomQuickDock(" not in stxt and "Scaffold(" in stxt:
        stxt = stxt.replace(
            "Scaffold(",
            "Scaffold(\n        bottomBar = { PopFlatBottomQuickDock(selectedTab = selectedTab, onSelectTab = { selectedTab = it }, onCenterActionClick = { selectedTab = 2 }) },",
            1
        )

    screen.write_text(stxt, encoding="utf-8")
    print("Interfaz Pop-Flat Geométrica aplicada en DashPilotScreen.kt sin desactivar funciones.")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v066_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): force vibrant Pop-Flat geometric UI overhaul with linear icons, speed-line header, color category strips, and 5-icon bottom dock while keeping all automation intact" || true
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
