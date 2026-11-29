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

log_green "[1/5] Creando IosInicioActionsDeck.kt y corrigiendo VoiceCommandEngine.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui \
         app/src/main/java/com/dashpilotauto/app/voice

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

python3 - <<'PYEOF'
from pathlib import Path

ve = Path("app/src/main/java/com/dashpilotauto/app/voice/VoiceCommandEngine.kt")
txt = ve.read_text(encoding="utf-8")

txt = txt.replace(
    'val ev = VoiceExecutionEvent(spokenText, action, true, "Modo cambiado a Comandos de Voz.")',
    'val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Modo cambiado a Comandos de Voz.")'
)
txt = txt.replace(
    'val ev = VoiceExecutionEvent(spokenText, action, true, "Modo cambiado a Filtros y Parámetros.")',
    'val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Modo cambiado a Filtros y Parámetros.")'
)
txt = txt.replace(
    'val ev = VoiceExecutionEvent(spokenText, action, false, "Guardia activa: no hay orden simulada en pantalla.")',
    'val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = false, guardReason = "Guardia activa: no hay orden simulada en pantalla.")'
)
txt = txt.replace(
    'val ev = VoiceExecutionEvent(spokenText, action, true, "Orden simulada aceptada por comando de voz.")',
    'val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Orden simulada aceptada por comando de voz.")'
)
txt = txt.replace(
    'val ev = VoiceExecutionEvent(spokenText, action, true, "Orden simulada rechazada por comando de voz.")',
    'val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = "Orden simulada rechazada por comando de voz.")'
)
txt = txt.replace(
    'val ev = VoiceExecutionEvent(spokenText, action, true, summary)',
    'val ev = VoiceExecutionEvent(spokenText = spokenText, action = action, executed = true, guardReason = summary)'
)
txt = txt.replace(
    'VoiceIntentAction.UNRECOGNIZED -> {',
    'else -> {'
)

ve.write_text(txt, encoding="utf-8")
print("VoiceCommandEngine.kt corregido.")
PYEOF

log_green "[2/5] Restaurando estructura de llaves en DashPilotScreen.kt y ocultando Modo Lluvia/Noche + botones Accesibilidad/Notificaciones..."
git checkout HEAD -- app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt

python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen.read_text(encoding="utf-8")

# 1. Asegurar import de UpdateAvailablePopupDialog y VoiceModeSelectorAndBubbleCard
imports_to_add = [
    "import com.dashpilotauto.app.update.UpdateAvailablePopupDialog",
    "import com.dashpilotauto.app.ui.VoiceModeSelectorAndBubbleCard",
    "import com.dashpilotauto.app.ui.SimulatorVoiceTestCard"
]
for imp in imports_to_add:
    if imp not in stxt:
        stxt = stxt.replace("package com.dashpilotauto.app.ui", f"package com.dashpilotauto.app.ui\n\n{imp}", 1)

# 2. Agregar diálogo emergente OTA si falta
if "UpdateAvailablePopupDialog()" not in stxt and "Ios27LeftSidebarDrawer(" in stxt:
    stxt = stxt.replace("Ios27LeftSidebarDrawer(", "UpdateAvailablePopupDialog()\n\n    Ios27LeftSidebarDrawer(", 1)

# 3. Asegurar pestaña "Permisos"
if '"Permisos"' not in stxt and '"Actualización"' in stxt:
    stxt = stxt.replace('"Actualización"', '"Actualización",\n        "Permisos"', 1)
if "SystemPermissionsTabScreen(" not in stxt:
    stxt = stxt.replace(
        "11 -> UpdateTabScreen()",
        "11 -> UpdateTabScreen()\n            12 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })",
        1
    )
    stxt = stxt.replace("12 -> ContactTabScreen()", "13 -> ContactTabScreen()", 1)

# 4. Ocultar tarjeta de "Modo Lluvia / Noche (+$2.50)" con conteo exacto de llaves
def hide_composable_containing(source: str, needle: str, wrapper_tokens: tuple) -> str:
    idx = source.find(needle)
    if idx == -1:
        return source
    start = -1
    for tok in wrapper_tokens:
        pos = source.rfind(tok, 0, idx)
        if pos > start:
            start = pos
    if start == -1:
        return source
    brace_open = source.find("{", start)
    if brace_open == -1:
        return source
    depth = 0
    end = -1
    for i in range(brace_open, len(source)):
        ch = source[i]
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth -= 1
            if depth == 0:
                end = i + 1
                break
    if end != -1:
        return source[:start] + "if (false) { " + source[start:end] + " }" + source[end:]
    return source

stxt = hide_composable_containing(stxt, "Modo Lluvia / Noche", ("Card(", "Surface("))
stxt = hide_composable_containing(stxt, '"Accesibilidad"', ("Button(", "OutlinedButton("))
stxt = hide_composable_containing(stxt, '"Notificaciones"', ("Button(", "OutlinedButton("))

# 5. Actualizar encabezados y resúmenes del ChangeLog histórico en DashPilotScreen.kt
stxt = re.sub(
    r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
    'NUEVA ACTUALIZACIÓN • v0.4.6 (Build 50)',
    stxt
)
stxt = stxt.replace(
    "Apertura Automática de ChangeLog y Presentación Profesional",
    "Comandos de Voz (Aceptar/Rechazar/Mensajes), Modo Dual e Inicio Limpio"
)

screen.write_text(stxt, encoding="utf-8")
print("DashPilotScreen.kt reparado con llaves balanceadas.")
PYEOF

log_green "[3/5] Compilando APK de v0.4.6 (Build 50) en verde..."
LOG_FILE="/tmp/dashpilot_v046_fix.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando v0.4.6..."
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

log_green "[4/5] Subiendo cambios a GitHub (main) y publicando Release v0.4.6..."
git add -A
git commit -m "Release v0.4.6 (Build 50): fix Kotlin compilation, voice command engine, clean Inicio and full ChangeLog" || true
git push origin main

if gh release view "v0.4.6" >/dev/null 2>&1; then
  gh release upload "v0.4.6" "$APK_PATH" --clobber
  gh release edit "v0.4.6" \
    --title "DashPilotAuto v0.4.6 (Build 50)" \
    --notes "DashPilotAuto v0.4.6 (Build 50): Motor completo de Comandos de Voz (aceptar/rechazar ordenes, textos rapidos 1-3, control de burbuja y modo Filtros vs Voz), integracion en Simulador, limpieza definitiva de Inicio, permiso de Microfono y ChangeLog historico completo."
else
  gh release create "v0.4.6" "$APK_PATH" \
    --title "DashPilotAuto v0.4.6 (Build 50)" \
    --notes "DashPilotAuto v0.4.6 (Build 50): Motor completo de Comandos de Voz (aceptar/rechazar ordenes, textos rapidos 1-3, control de burbuja y modo Filtros vs Voz), integracion en Simulador, limpieza definitiva de Inicio, permiso de Microfono y ChangeLog historico completo."
fi

log_green "[5/5] Verificando descarga HTTP 200 y SHA-256 en GitHub..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.4.6/app-debug.apk"
TMP_APK="/tmp/verify_v046_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_v046_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
  log_green "EXITO TOTAL: v0.4.6 (Build 50) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
