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

export TARGET_VER_NAME="0.7.4"
export TARGET_VER_CODE="78"
export TARGET_TAG="v0.7.4"
export TARGET_NOTES="Novedades de DashPilotAuto v0.7.4 (Build 78):
• Elimina el bloque de novedades e historial de actualizaciones que aparecia en la pestana Diario.
• Aplica cambios visibles en la burbuja flotante y su panel desplegado en FloatingBubbleService."

log_green "[1/3] Inspeccionando y reparando llamadas a Text(...) sin parámetro 'text' en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    raw = screen.read_text(encoding="utf-8")
    lines = raw.splitlines()

    for target_line in (2848, 2894):
        s = max(0, target_line - 6)
        e = min(len(lines), target_line + 5)
        print(f"--- Contexto alrededor de línea {target_line} ---")
        for i in range(s, e):
            print(f"{i+1}: {lines[i]}")

    # Reparar llamadas Text( ... ) donde se haya omitido el primer argumento o 'text = ...'
    # Caso 1: Text(\n  modifier = ... ) sin 'text' ni 'text ='
    def fix_text_blocks(text: str) -> str:
        out = []
        i = 0
        n = len(text)
        while i < n:
            m = re.search(r'\bText\s*\(', text[i:])
            if not m:
                out.append(text[i:])
                break
            start_match = i + m.start()
            open_paren = i + m.end() - 1
            out.append(text[i:open_paren + 1])

            # Encontrar paréntesis de cierre balanceado respetando strings y comentarios
            depth = 1
            j = open_paren + 1
            in_str = False
            escape = False
            while j < n and depth > 0:
                ch = text[j]
                if in_str:
                    if escape:
                        escape = False
                    elif ch == '\\':
                        escape = True
                    elif ch == '"':
                        in_str = False
                else:
                    if ch == '"':
                        in_str = True
                    elif ch == '(':
                        depth += 1
                    elif ch == ')':
                        depth -= 1
                j += 1

            inner = text[open_paren + 1 : j - 1]
            # Revisar si inner tiene algún argumento posicional inicial o 'text =' o 'text='
            stripped_inner = inner.strip()
            has_text_arg = bool(
                re.search(r'(?<!\w)text\s*=', inner)
                or (stripped_inner and not re.match(r'^[a-zA-Z0-9_]+\s*=', stripped_inner))
            )
            if not has_text_arg:
                if stripped_inner:
                    inner = 'text = "", ' + stripped_inner
                else:
                    inner = 'text = ""'
            out.append(inner)
            if j <= n and text[j - 1] == ')':
                out.append(')')
            i = j
        return "".join(out)

    repaired = fix_text_blocks(raw)
    screen.write_text(repaired, encoding="utf-8")
    print("Reparación de llamadas Text(...) aplicada en DashPilotScreen.kt.")
PYEOF

log_green "[2/3] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v074_fixtext.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): fix missing text argument in Text composables and publish v0.7.4" || true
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
