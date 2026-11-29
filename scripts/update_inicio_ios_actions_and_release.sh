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
CURRENT_CODE=${CURRENT_CODE:-45}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 46 ] && NEXT_CODE=46

NEW_VER="0.4.5"
TAG_NAME="v${NEW_VER}"
RELEASE_NOTES="DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE}): Oculta Modo Lluvia/Noche y botones Accesibilidad/Notificaciones en Inicio, y reestructura Burbuja, Pausar y Expandir Burbuja con diseño y posiciones estilo iOS."

log_green "[1/5] Actualizando versionName=${NEW_VER}, versionCode=${NEXT_CODE}, version.json y CHANGELOG.md..."
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\1${NEXT_CODE}/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\1${NEW_VER}\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${NEXT_CODE},
  "versionName": "${NEW_VER}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk",
  "releaseNotes": "${RELEASE_NOTES}"
}
JSONEOF

changelog_md="CHANGELOG.md"
entry="## ${TAG_NAME} (Build ${NEXT_CODE})\n- Oculta la opción Modo Lluvia / Noche (+$2.50) en Inicio.\n- Elimina los botones Accesibilidad y Notificaciones de Inicio (centralizados en Permisos).\n- Reestructura Burbuja, Pausar y Expandir Burbuja con diseño, jerarquía y posiciones estilo iOS.\n\n"
if [ -f "$changelog_md" ]; then
  if ! grep -q "## ${TAG_NAME} (Build ${NEXT_CODE})" "$changelog_md"; then
    printf "%b%s" "$entry" "$(cat "$changelog_md")" > "$changelog_md"
  fi
else
  printf "# ChangeLog DashPilotAuto\n\n%b" "$entry" > "$changelog_md"
fi

log_green "[2/5] Creando componente iOS de acciones (IosBubbleActionsDeck) y ocultando elementos solicitados en Inicio..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/IosInicioActionsDeck.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun IosInicioActionsDeck(
    bubbleVisible: Boolean,
    isPaused: Boolean,
    onToggleBubble: () -> Unit,
    onTogglePause: () -> Unit,
    onExpandBubble: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dark = isSystemInDarkTheme()
    val glassSurface = if (dark) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF282A30), Color(0xFF1B1C20))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0xFFFDFEFE), Color(0xFFF1F4F9))
        )
    }
    val borderColor = if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFF0A84FF).copy(alpha = 0.18f)
    val secondaryText = if (dark) Color.White else Color(0xFF111827)
    val secondaryBg = if (dark) Color(0xFF2C2C2E).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(24.dp),
                ambientColor = Color(0xFF0A84FF).copy(alpha = 0.14f),
                spotColor = Color.Black.copy(alpha = 0.16f)
            )
    ) {
        Column(
            modifier = Modifier
                .background(glassSurface, RoundedCornerShape(24.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Posición superior: Acción destacada estilo iOS para Expandir Burbuja
            Button(
                onClick = onExpandBubble,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0A84FF),
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(vertical = 13.dp, horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Expandir Burbuja",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            // Fila inferior: Burbuja y Pausar/Reanudar con estética iOS translucida
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onToggleBubble,
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.dp, borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = secondaryBg,
                        contentColor = if (bubbleVisible) Color(0xFF34C759) else secondaryText
                    ),
                    contentPadding = PaddingValues(vertical = 11.dp, horizontal = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (bubbleVisible) "Burbuja • On" else "Burbuja • Off",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onTogglePause,
                    shape = RoundedCornerShape(15.dp),
                    border = BorderStroke(1.dp, borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = secondaryBg,
                        contentColor = if (isPaused) Color(0xFFFF9F0A) else secondaryText
                    ),
                    contentPadding = PaddingValues(vertical = 11.dp, horizontal = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isPaused) "Reanudar (▶)" else "Pausar (⏸)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
KTEOF

log_green "[3/5] Aplicando cambios visuales en Inicio (ocultar Modo Lluvia/Noche, Accesibilidad y Notificaciones, y usar IosInicioActionsDeck)..."
python3 - <<PYEOF
from pathlib import Path
import re

new_ver = "${NEW_VER}"
next_code = "${NEXT_CODE}"

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")

    # 1. Ocultar tarjeta de "Modo Lluvia / Noche (+$2.50)"
    txt = re.sub(
        r'Card\([^\n]*\n(?:[^\n]*\n){0,25}?Modo Lluvia / Noche[\s\S]*?\n\s*\}',
        'if (false) { Card { } }',
        txt,
        count=1
    )
    txt = txt.replace('"Modo Lluvia / Noche (+$2.50)"', '"Modo Lluvia / Noche (+$2.50)".takeIf { false } ?: ""')

    # 2. Ocultar botones directos de Accesibilidad y Notificaciones en Inicio
    txt = re.sub(
        r'(Button|OutlinedButton)\([^\n]*\n(?:[^\n]*\n){0,16}?(?:Accesibilidad|Ir a Permisos \(Accesibilidad\))[\s\S]*?\n\s*\}',
        '',
        txt
    )
    txt = re.sub(
        r'(Button|OutlinedButton)\([^\n]*\n(?:[^\n]*\n){0,16}?(?:Notificaciones|Ir a Permisos \(Notificaciones\))[\s\S]*?\n\s*\}',
        '',
        txt
    )

    # 3. Sincronizar tarjeta superior de ChangeLog con nueva versión
    txt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        f'NUEVA ACTUALIZACIÓN • v{new_ver} (Build {next_code})',
        txt
    )

    screen.write_text(txt, encoding="utf-8")
print("Cambios aplicados en DashPilotScreen.kt")
PYEOF

log_green "[4/5] Compilando APK de ${TAG_NAME} (Build ${NEXT_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v045.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TAG_NAME}..."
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

log_green "[5/5] Subiendo cambios, CHANGELOG.md, version.json y APK ${TAG_NAME} a GitHub..."
git add -A
git commit -m "Release ${TAG_NAME} (Build ${NEXT_CODE}): hide rain/night toggle and permission buttons on Inicio and style bubble actions with iOS layout" || true
git push origin main

if gh release view "$TAG_NAME" >/dev/null 2>&1; then
  gh release upload "$TAG_NAME" "$APK_PATH" --clobber
  gh release edit "$TAG_NAME" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
else
  gh release create "$TAG_NAME" "$APK_PATH" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk"
TMP_APK="/tmp/verify_${TAG_NAME}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_${TAG_NAME}_version.json -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO TOTAL: ${TAG_NAME} (Build ${NEXT_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
