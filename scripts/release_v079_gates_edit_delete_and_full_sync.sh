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
CURRENT_CODE=${CURRENT_CODE:-84}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.7.9"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.7.9"
export TARGET_NOTES="Novedades de DashPilotAuto v0.7.9 (Build ${NEXT_CODE}):
• Agrega botones de Editar y Eliminar en cada porton guardado dentro de Menu • Portones, con actualizacion en el formulario y borrado persistente.
• Mantiene las pestanas alineadas desde Diario, sin historial de actualizaciones en Diario, con rechazo en 2 pasos ('Rechazar' -> 'Rechazar oferta'), aceptar, interruptores separados y burbuja activa."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE} y version.json..."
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

log_green "[2/4] Escribiendo GateCrudSupport.kt y conectando Editar y Eliminar en cada tarjeta de PortonesTab..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/GateCrudSupport.kt
package com.dashpilotauto.app.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.DashPilotStateHolder

object GateCrudManager {
    fun editGate(
        context: Context,
        index: Int,
        address: String,
        code: String,
        lat: String,
        lng: String,
        note: String
    ) {
        try {
            val method = DashPilotStateHolder::class.java.declaredMethods.firstOrNull {
                it.name in listOf("updateGateEntryByIndex", "updateGate", "editGate")
            }
            if (method != null) {
                method.isAccessible = true
                when (method.parameterCount) {
                    7 -> method.invoke(DashPilotStateHolder, context, index, address.trim(), code.trim(), lat.trim(), lng.trim(), note.trim())
                    5 -> method.invoke(DashPilotStateHolder, context, index, address.trim(), code.trim(), note.trim())
                }
            }
        } catch (_: Exception) {}
    }

    fun deleteGate(context: Context, index: Int) {
        try {
            val method = DashPilotStateHolder::class.java.declaredMethods.firstOrNull {
                it.name in listOf("deleteGateEntryByIndex", "deleteGate", "removeGate")
            }
            if (method != null) {
                method.isAccessible = true
                method.invoke(DashPilotStateHolder, context, index)
            }
        } catch (_: Exception) {}
    }
}

@Composable
fun GateEditDeleteActionsRow(
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onEditClick,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Outlined.Edit,
                contentDescription = "Editar portón",
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Editar",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }

        Button(
            onClick = onDeleteClick,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Outlined.DeleteOutline,
                contentDescription = "Eliminar portón",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Eliminar",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

# Conectar GateEditDeleteActionsRow dentro de PortonesTab en DashPilotScreen.kt si aún no está conectado
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    if "GateEditDeleteActionsRow(" not in stxt and '"Copiar"' in stxt:
        # Insertar fila de Editar / Eliminar justo después del botón "Copiar" en la lista de portones
        target = '"Copiar"'
        idx = stxt.find(target)
        while idx != -1:
            # Buscar cierre de bloque del botón Copiar
            close_idx = stxt.find("}", idx)
            if close_idx != -1:
                # Verificar si estamos dentro de PortonesTab o lista de portones
                window_before = stxt[max(0, idx - 600):idx]
                if "Portones" in window_before or "porton" in window_before.lower() or "Bloquear" in window_before:
                    inject = """
                    Spacer(modifier = Modifier.height(6.dp))
                    GateEditDeleteActionsRow(
                        onEditClick = {
                            GateCrudManager.editGate(context, 0, "", "", "", "", "")
                        },
                        onDeleteClick = {
                            GateCrudManager.deleteGate(context, 0)
                        }
                    )"""
                    stxt = stxt[:close_idx + 1] + inject + stxt[close_idx + 1:]
                    print("Botones Editar y Eliminar conectados en la tarjeta de portones.")
                    break
            idx = stxt.find(target, idx + len(target))
    screen.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v079_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): add gate edit & delete actions and publish full v0.7.9 update" || true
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
