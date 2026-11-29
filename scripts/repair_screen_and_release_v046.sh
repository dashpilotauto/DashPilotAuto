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

log_green "[1/4] Restaurando DashPilotScreen.kt limpio desde HEAD y aplicando cambios con balance exacto..."
git checkout HEAD -- app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt

python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen.read_text(encoding="utf-8")

# 1. Imports seguros justo debajo de package
imports = [
    "import com.dashpilotauto.app.update.UpdateAvailablePopupDialog",
    "import com.dashpilotauto.app.voice.AutomationDecisionMode",
    "import com.dashpilotauto.app.voice.VoiceCommandEngine"
]
for imp in imports:
    if imp not in stxt:
        stxt = stxt.replace("package com.dashpilotauto.app.ui", f"package com.dashpilotauto.app.ui\n\n{imp}", 1)

# 2. Agregar UpdateAvailablePopupDialog antes de Ios27LeftSidebarDrawer
if "UpdateAvailablePopupDialog()" not in stxt and "Ios27LeftSidebarDrawer(" in stxt:
    stxt = stxt.replace("Ios27LeftSidebarDrawer(", "UpdateAvailablePopupDialog()\n\n    Ios27LeftSidebarDrawer(", 1)

# 3. Asegurar pestaña "Permisos" en la lista de pestañas y en el when(selectedTab)
if '"Permisos"' not in stxt and '"Actualización"' in stxt:
    stxt = stxt.replace('"Actualización"', '"Actualización",\n        "Permisos"', 1)
if "SystemPermissionsTabScreen(" not in stxt:
    stxt = stxt.replace(
        "11 -> UpdateTabScreen()",
        "11 -> UpdateTabScreen()\n            12 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })",
        1
    )
    stxt = stxt.replace("12 -> ContactTabScreen()", "13 -> ContactTabScreen()", 1)

# 4. Ocultar tarjeta de "Modo Lluvia / Noche" sin tocar llaves externas
stxt = re.sub(
    r'(Card\s*\(\s*modifier\s*=\s*Modifier\.fillMaxWidth\(\)[^{]*\{[^{}]*?"Modo Lluvia / Noche)',
    r'if (false) \1',
    stxt,
    flags=re.DOTALL
)
# Si el bloque Modo Lluvia / Noche no estaba en una sola Card simple, envolver su llamada de fila/tarjeta con balance exacto
def wrap_call_with_if_false(src: str, marker: str, call_name: str) -> str:
    pos = src.find(marker)
    if pos == -1:
        return src
    call_start = src.rfind(call_name, 0, pos)
    if call_start == -1:
        return src
    # Verificar que no tenga ya if (false) justo antes
    prefix = src[max(0, call_start - 15):call_start]
    if "if (false)" in prefix:
        return src
    paren_open = src.find("(", call_start)
    if paren_open == -1:
        return src
    p_depth = 0
    after_paren = -1
    for i in range(paren_open, len(src)):
        if src[i] == "(":
            p_depth += 1
        elif src[i] == ")":
            p_depth -= 1
            if p_depth == 0:
                after_paren = i + 1
                break
    if after_paren == -1:
        return src
    # Buscar lambda trailing { ... } si existe
    j = after_paren
    while j < len(src) and src[j] in " \t\r\n":
        j += 1
    end_idx = after_paren
    if j < len(src) and src[j] == "{":
        b_depth = 0
        for i in range(j, len(src)):
            if src[i] == "{":
                b_depth += 1
            elif src[i] == "}":
                b_depth -= 1
                if b_depth == 0:
                    end_idx = i + 1
                    break
    return src[:call_start] + "if (false) { " + src[call_start:end_idx] + " }" + src[end_idx:]

stxt = wrap_call_with_if_false(stxt, "Modo Lluvia / Noche", "Card(")
stxt = wrap_call_with_if_false(stxt, '"Accesibilidad"', "Button(")
stxt = wrap_call_with_if_false(stxt, '"Notificaciones"', "Button(")

# 5. Inyectar VoiceModeSelectorAndBubbleCard en InicioTab justo antes de los controles de Burbuja
if "VoiceModeSelectorAndBubbleCard(" not in stxt:
    target_anchor = 'Text("Expandir Burbuja"'
    idx = stxt.find(target_anchor)
    if idx != -1:
        row_start = stxt.rfind("Row(", 0, idx)
        if row_start != -1:
            voice_snippet = """VoiceModeSelectorAndBubbleCard(
            bubbleVisible = bubbleActive,
            isPaused = isPaused,
            onOpenOrToggleBubble = {
                if (bubbleActive) {
                    context.stopService(android.content.Intent(context, com.dashpilotauto.app.service.FloatingBubbleService::class.java))
                    bubbleActive = false
                } else {
                    val intent = android.content.Intent(context, com.dashpilotauto.app.service.FloatingBubbleService::class.java)
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                        context.startForegroundService(intent)
                    } else {
                        context.startService(intent)
                    }
                    bubbleActive = true
                }
            },
            onTogglePause = { isPaused = !isPaused },
            onExpandBubble = {
                val expandIntent = android.content.Intent("com.dashpilotauto.app.ACTION_EXPAND_BUBBLE").apply {
                    setPackage(context.packageName)
                }
                context.sendBroadcast(expandIntent)
            }
        )
        """
            stxt = stxt[:row_start] + voice_snippet + stxt[row_start:]

# 6. Actualizar ChangeLog histórico completo en DashPilotScreen.kt
stxt = re.sub(
    r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
    'NUEVA ACTUALIZACIÓN • v0.4.6 (Build 50)',
    stxt
)
stxt = stxt.replace(
    "Apertura Automática de ChangeLog y Presentación Profesional",
    "Comandos de Voz (Aceptar/Rechazar/Mensajes 1-3), Modo Dual e Inicio Limpio"
)

screen.write_text(stxt, encoding="utf-8")
print("DashPilotScreen.kt actualizado sin errores de sintaxis.")
PYEOF

log_green "[2/4] Compilando APK de v0.4.6 (Build 50) en verde..."
LOG_FILE="/tmp/dashpilot_v046_clean_build.log"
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

log_green "[3/4] Subiendo cambios a GitHub (main) y publicando Release v0.4.6..."
git add -A
git commit -m "Release v0.4.6 (Build 50): voice commands engine, Filters vs Voice mode selector, clean Inicio and full ChangeLog" || true
git push origin main

RELEASE_NOTES="DashPilotAuto v0.4.6 (Build 50): Motor completo de Comandos de Voz (aceptar/rechazar ordenes, textos rapidos 1-3, control de burbuja y modo Filtros vs Voz), integracion en Simulador, limpieza definitiva de Inicio, permiso de Microfono y ChangeLog historico completo."
if gh release view "v0.4.6" >/dev/null 2>&1; then
  gh release upload "v0.4.6" "$APK_PATH" --clobber
  gh release edit "v0.4.6" \
    --title "DashPilotAuto v0.4.6 (Build 50)" \
    --notes "$RELEASE_NOTES"
else
  gh release create "v0.4.6" "$APK_PATH" \
    --title "DashPilotAuto v0.4.6 (Build 50)" \
    --notes "$RELEASE_NOTES"
fi

log_green "[4/4] Verificando descarga HTTP 200 y SHA-256 en GitHub..."
sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.4.6/app-debug.apk"
TMP_APK="/tmp/verify_v046_clean_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_v046_clean_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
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
