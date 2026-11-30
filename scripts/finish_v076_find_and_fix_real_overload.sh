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

export TARGET_VER_NAME="0.7.6"
export TARGET_VER_CODE="82"
export TARGET_TAG="v0.7.6"
export TARGET_NOTES="Novedades de DashPilotAuto v0.7.6 (Build 82):
• Corrige el desfase de pestanas a partir de Diario (Notificacion en Vivo, Actualizacion, Permisos, Comando de Voz y Contacto).
• Resuelve el conflicto de sobrecargas entre archivos para VoiceModeSelectorAndBubbleCard y SimulatorVoiceTestCard."

log_green "[1/3] Buscando definiciones duplicadas en todo app/src/main/java y limpiando conflicto..."
python3 - <<'PYEOF'
from pathlib import Path
import re

target_names = ["VoiceModeSelectorAndBubbleCard", "SimulatorVoiceTestCard"]
primary_file = Path("app/src/main/java/com/dashpilotauto/app/ui/VoiceModeSelectorAndBubbleCard.kt")

# Restaurar primero nombres limpios en primary_file si el script anterior agregó 'Alt2'
if primary_file.exists():
    ptxt = primary_file.read_text(encoding="utf-8")
    ptxt = re.sub(r'\b(VoiceModeSelectorAndBubbleCard|SimulatorVoiceTestCard)Alt\d+\b', r'\1', ptxt)
    primary_file.write_text(ptxt, encoding="utf-8")

def remove_composable_fn(text: str, fn_name: str) -> tuple[str, bool]:
    pat = re.compile(r'(?:@Composable\s+)?(?:private\s+|internal\s+)?fun\s+' + re.escape(fn_name) + r'\s*\(')
    removed = False
    while True:
        m = pat.search(text)
        if not m:
            break
        start = m.start()
        # Retroceder a inicio de línea para incluir @Composable si estaba en línea anterior
        line_start = text.rfind("\n", 0, start)
        block_start = 0 if line_start == -1 else line_start + 1
        prev_line_end = block_start - 1
        if prev_line_end > 0:
            prev_line_start = text.rfind("\n", 0, prev_line_end - 1)
            prev_line = text[(0 if prev_line_start == -1 else prev_line_start + 1):prev_line_end]
            if "@Composable" in prev_line:
                block_start = 0 if prev_line_start == -1 else prev_line_start + 1

        # Buscar '{' de apertura de la función
        brace_idx = text.find("{", m.end())
        if brace_idx == -1:
            break
        depth = 0
        i = brace_idx
        in_str = False
        esc = False
        while i < len(text):
            ch = text[i]
            if in_str:
                if esc:
                    esc = False
                elif ch == "\\":
                    esc = True
                elif ch == '"':
                    in_str = False
            else:
                if ch == '"':
                    in_str = True
                elif ch == "{":
                    depth += 1
                elif ch == "}":
                    depth -= 1
                    if depth == 0:
                        end_idx = i + 1
                        while end_idx < len(text) and text[end_idx] in "\r\n":
                            end_idx += 1
                        text = text[:block_start] + text[end_idx:]
                        removed = True
                        break
            i += 1
        if depth != 0:
            break
    return text, removed

for kt in sorted(Path("app/src/main/java").rglob("*.kt")):
    txt = kt.read_text(encoding="utf-8")
    for name in target_names:
        matches = [m.start() for m in re.finditer(r'\bfun\s+' + re.escape(name) + r'\s*\(', txt)]
        if matches:
            print(f"{kt}: {len(matches)} ocurrencia(s) de fun {name}")
            if kt != primary_file:
                txt, did_rm = remove_composable_fn(txt, name)
                if did_rm:
                    print(f"  -> Eliminada definición duplicada de {name} en {kt}")
    kt.write_text(txt, encoding="utf-8")
PYEOF

log_green "[2/3] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v076_real_overload.log"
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

log_green "[3/3] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): remove duplicate composable declarations across UI files and publish v0.7.6" || true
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
