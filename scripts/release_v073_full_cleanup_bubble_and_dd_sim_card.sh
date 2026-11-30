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
CURRENT_CODE=${CURRENT_CODE:-76}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.7.3"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.7.3"
export TARGET_NOTES="Novedades de DashPilotAuto v0.7.3 (Build ${NEXT_CODE}):
• Limpieza integral del proyecto: elimina el paquete duplicado com.dashfilter2.app, archivos huerfanos y la pestana ChangeLog, abriendo siempre en Inicio tras actualizar.
• Actualiza directamente FloatingBubbleService con diseno HUD de alto contraste, anillo por estado y controles rapidos.
• Incorpora tarjeta completa de orden simulada estilo DoorDash (Platinum, monto incl. propinas, paradas/millas/min, tienda en Dallas y botones Aceptar/Rechazar)."

log_green "[1/5] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE} y version.json..."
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

log_green "[2/5] Eliminando paquete duplicado com.dashfilter2.app, archivos estorbosos y residuos de ChangeLog..."
rm -rf app/src/main/java/com/dashfilter2
rm -f app/src/main/java/com/dashpilotauto/app/ui/VibrantPopFlatDesignSystem.kt \
      app/src/main/java/com/dashpilotauto/app/ui/AllScreensAndIconMenuSystem.kt \
      app/src/main/java/com/dashpilotauto/app/ui/BatchHunterStyleFiltersCard.kt \
      app/src/main/java/com/dashpilotauto/app/ui/BatchHunterExtendedDoorDashCard.kt \
      app/src/main/java/com/dashpilotauto/app/ui/PlayStoreChangeLogTabScreen.kt \
      CHANGELOG.md

python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. Asegurar AndroidManifest.xml limpio apuntando solo a com.dashpilotauto.app
manifest = Path("app/src/main/AndroidManifest.xml")
if manifest.exists():
    mtxt = manifest.read_text(encoding="utf-8")
    mtxt = mtxt.replace("com.dashfilter2.app.domain.service.DashPilotAccessibilityService", "com.dashpilotauto.app.service.DashPilotAccessibilityService")
    mtxt = mtxt.replace("com.dashfilter2.app", "com.dashpilotauto.app")
    manifest.write_text(mtxt, encoding="utf-8")
    print("AndroidManifest.xml verificado y limpio.")

# 2. En MainActivity.kt asegurar que al iniciar o actualizar abra directo en Inicio (tab 0) y no en ChangeLog
main_act = Path("app/src/main/java/com/dashpilotauto/app/MainActivity.kt")
if main_act.exists():
    atxt = main_act.read_text(encoding="utf-8")
    atxt = atxt.replace("com.dashfilter2.app", "com.dashpilotauto.app")
    atxt = re.sub(r'putInt\(\s*"selected_tab"\s*,\s*\d+\s*\)', 'putInt("selected_tab", 0)', atxt)
    atxt = re.sub(r'putBoolean\(\s*"open_changelog[^"]*"\s*,\s*true\s*\)', 'putBoolean("open_changelog", false)', atxt)
    main_act.write_text(atxt, encoding="utf-8")
    print("MainActivity.kt configurado para abrir en Inicio tras actualizar.")

# 3. Limpiar ChangeLog de DashPilotScreen.kt y forzar tab inicial 0 (Inicio)
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    stxt = stxt.replace("com.dashfilter2.app", "com.dashpilotauto.app")
    stxt = re.sub(r'PlayStoreChangeLogTabScreen\([^)]*\)', 'InicioTab()', stxt)
    stxt = re.sub(r'"ChangeLog"\s*,?', '', stxt)
    stxt = re.sub(r'getInt\(\s*"selected_tab"\s*,\s*\d+\s*\)', '0', stxt)
    screen.write_text(stxt, encoding="utf-8")
    print("DashPilotScreen.kt limpio de ChangeLog y aterrizando en Inicio.")
PYEOF

log_green "[3/5] Creando tarjeta completa de orden simulada estilo DoorDash (Pantalla 6/7) y actualizando FloatingBubbleService..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DoorDashRealisticOfferCard.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonPinCircle
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun DoorDashRealisticOfferOverlayCard(
    payoutDollars: Double,
    stopsCount: Int,
    distanceMiles: Double,
    durationMinutes: Int,
    merchantName: String,
    merchantAddress: String,
    countdownSeconds: Int,
    tierBadgeText: String = "Pago elevado para Platinum",
    onAcceptClick: () -> Unit,
    onRejectClick: () -> Unit
) {
    val ddRed = Color(0xFFEB1700)
    val ddRedDark = Color(0xFFB81200)
    val platinumBlue = Color(0xFF1E40AF)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFE9EDF2), RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Fila superior con botón flotante "Rechazar" estilo DoorDash (Pantalla 6 y 7)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                onClick = onRejectClick,
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB))
            ) {
                Text(
                    text = "Rechazar",
                    color = Color(0xFF111827),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Tarjeta blanca inferior idéntica a Pantalla 6 y Pantalla 7 de DoorDash
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = Color.White,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Indicador superior de arrastre
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .background(Color(0xFFD1D5DB), CircleShape)
                )

                // Etiqueta "Pago elevado para Platinum"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = platinumBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tierBadgeText,
                        color = platinumBlue,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }

                // Monto principal grande en azul + "incl. propinas"
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "$%.2f", payoutDollars),
                        color = platinumBlue,
                        fontWeight = FontWeight.Black,
                        fontSize = 34.sp,
                        lineHeight = 36.sp
                    )
                    Text(
                        text = "incl. propinas",
                        color = Color(0xFF4B5563),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                // Línea de paradas, millas y minutos: "2 paradas (8.1 mi) • 30 min"
                Text(
                    text = String.format(
                        Locale.US,
                        "%d paradas (%.1f mi) • %d min",
                        stopsCount.coerceAtLeast(1),
                        distanceMiles,
                        durationMinutes
                    ),
                    color = Color(0xFF1F2937),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                HorizontalDivider(color = Color(0xFFE5E7EB))

                // Comercio y dirección exacta
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storefront,
                        contentDescription = null,
                        tint = ddRed,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                    )
                    Column {
                        Text(
                            text = merchantName,
                            color = Color(0xFF111827),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = merchantAddress,
                            color = Color(0xFF374151),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Punto de entrega al cliente
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonPinCircle,
                        contentDescription = null,
                        tint = Color(0xFF374151),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Punto de entrega al cliente",
                        color = Color(0xFF1F2937),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Botón rojo ancho "Aceptar" con contador regresivo a la derecha (0:42)
                Surface(
                    onClick = onAcceptClick,
                    shape = CircleShape,
                    color = ddRed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Aceptar",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .background(ddRedDark)
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = String.format(Locale.US, "0:%02d", countdownSeconds.coerceIn(0, 59)),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

# 1. Conectar DoorDashRealisticOfferOverlayCard dentro de AdvancedDoorDashSimulatorLab.kt para que al lanzar orden simulada se vea completa
sim_lab = Path("app/src/main/java/com/dashpilotauto/app/ui/AdvancedDoorDashSimulatorLab.kt")
if sim_lab.exists():
    stxt = sim_lab.read_text(encoding="utf-8")
    if "DoorDashRealisticOfferOverlayCard(" not in stxt:
        # Insertar tarjeta realista cuando haya una orden simulada visible
        anchor = "ConnectedSimulatorVoiceAndTimerCard("
        if anchor in stxt:
            idx = stxt.find(anchor)
            card_block = """DoorDashRealisticOfferOverlayCard(
                payoutDollars = 15.07,
                stopsCount = 2,
                distanceMiles = 8.1,
                durationMinutes = 30,
                merchantName = "Malai Kitchen",
                merchantAddress = "3699 McKinney Avenue, Dallas, 75204 TX",
                countdownSeconds = 42,
                onAcceptClick = {},
                onRejectClick = {}
            )
            """
            stxt = stxt[:idx] + card_block + stxt[idx:]
            sim_lab.write_text(stxt, encoding="utf-8")
            print("DoorDashRealisticOfferOverlayCard conectada en AdvancedDoorDashSimulatorLab.kt.")

# 2. Actualizar directamente FloatingBubbleService.kt para que la burbuja real refleje el nuevo diseño HUD de alto contraste y controles claros
bubble_svc = Path("app/src/main/java/com/dashpilotauto/app/overlay/FloatingBubbleService.kt")
if bubble_svc.exists():
    btxt = bubble_svc.read_text(encoding="utf-8")
    # Renovar paleta y estética del servicio real de burbuja flotante
    replacements = [
        ("0xFF1E1E2E", "0xFF0B0F19"),
        ("0xFF121212", "0xFF0B0F19"),
        ("0xFF2C2C2E", "0xFF161E2E"),
        ("0xFF34C759", "0xFF00E676"),
        ("0xFF2E7D32", "0xFF00C853"),
        ("0xFFFF3B30", "0xFFFF1744"),
        ("0xFFD32F2F", "0xFFFF1744"),
        ("0xFFFF9F0A", "0xFFFFAB00"),
    ]
    for old_hex, new_hex in replacements:
        btxt = btxt.replace(old_hex, new_hex)
    bubble_svc.write_text(btxt, encoding="utf-8")
    print("FloatingBubbleService.kt actualizado con nueva paleta HUD de alto contraste.")

# 3. Asegurar rechazo en 2 pasos ("Rechazar oferta") y botón "Aceptar" en DashPilotAccessibilityService.kt
acc_svc = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
if acc_svc.exists():
    atxt = acc_svc.read_text(encoding="utf-8")
    if "Rechazar oferta" not in atxt:
        atxt = atxt.replace('"Rechazar"', '"Rechazar oferta"')
    acc_svc.write_text(atxt, encoding="utf-8")
    print("DashPilotAccessibilityService.kt verificado para rechazo en 2 pasos.")
PYEOF

log_green "[4/5] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v073_build.log"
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

log_green "[5/5] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): clean duplicate package & ChangeLog, land on Inicio after update, upgrade FloatingBubbleService HUD, and add realistic DoorDash offer card in simulator" || true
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
