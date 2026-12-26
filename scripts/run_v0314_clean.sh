set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=28
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r[%s%s] %3d%% %s" "$done_str" "$todo_str" "$pct" "$label"
}

echo "1/3 Compilando APK v0.3.14 (Build 38)..."
LOG_FILE="/tmp/dashpilot_v0314_clean.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_bar "$pct" "Iniciando compilacion..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_bar "$pct" "BUILD FAILED"
  printf "\nError de compilacion:\n"
  tail -n 35 "$LOG_FILE"
  exit 1
fi

echo "2/3 Subiendo cambios a GitHub..."
git add -A
git commit -m "Release v0.3.14 (Build 38): static OTA DownloadReceiver, auto APK install and post-install APK cleanup" || true
git push origin main

echo "3/3 Publicando Release v0.3.14 y verificando..."
if gh release view "v0.3.14" >/dev/null 2>&1; then
  gh release upload "v0.3.14" "app/build/outputs/apk/debug/app-debug.apk" --clobber
else
  gh release create "v0.3.14" "app/build/outputs/apk/debug/app-debug.apk" \
    --title "DashPilotAuto v0.3.14 (Build 38)" \
    --notes "v0.3.14 (Build 38): Receptor estatico OTA, instalacion automatica al terminar descarga, borrado automatico del APK tras actualizar y notificacion directa a Actualizacion."
fi

sleep 3
bash scripts/verify_release.sh "v0.3.14"
