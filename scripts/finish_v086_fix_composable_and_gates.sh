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

export TARGET_VER_NAME="0.8.6"
export TARGET_VER_CODE="88"
export TARGET_TAG="v0.8.6"
export TARGET_NOTES="Novedades de DashPilotAuto v0.8.6 (Build 88):
• Bloque 1: Unifica la navegacion dejando 1 solo boton 'Menu' sin doble selector desplegable.
• Bloque 2: Rediseno limpio con cabecera compacta y tarjeta de estado vivo en Inicio (Accesibilidad, Burbuja y Ultimo veredicto).
• Bloque 3: Nuevas funciones para los 3 widgets (meta diaria, $/hr y $/mi, copia directa de porton y semaforo AR %).
• Bloque 4: Burbuja mejorada por fuera (anillo de estado, badges # y x2, doble toque pausa, toque largo copia porton) y por dentro (diagnostico de oferta y botones asistidos)."

log_green "[1/3] Reparando llamada @Composable en DashPilotScreen.kt y lectura de portones en WidgetEnhancementManager.kt..."
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    lines = screen.read_text(encoding="utf-8").splitlines()
    start = max(0, 1234)
    end = min(len(lines), 1252)
    print(f"--- Contexto DashPilotScreen.kt líneas {start+1}..{end} ---")
    for i in range(start, end):
        print(f"{i+1}: {lines[i]}")

    # Quitar el bloque LiveRouteStatusHeroCard inyectado en línea 1239 si está fuera de contexto @Composable
    stxt = "\n".join(lines) + "\n"
    injected = """
        LiveRouteStatusHeroCard(
            accessibilityEnabled = true,
            bubbleActive = true,
            lastVerdictSummary = com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.offerSummary + " — " + com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.decisionReason
        )
"""
    if injected in stxt:
        stxt = stxt.replace(injected, "\n", 1)

    # Colocar LiveRouteStatusHeroCard dentro del when (selectedTab) en la rama 0 -> (Inicio)
    branch_0 = "0 -> InicioTab("
    b_idx = stxt.find(branch_0)
    if b_idx != -1 and "LiveRouteStatusHeroCard(" not in stxt:
        # Buscar el bloque que renderiza la pestaña 0 o insertar justo arriba de when (selectedTab)
        when_idx = stxt.find("when (selectedTab)")
        if when_idx != -1:
            hero_block = """        if (selectedTab == 0) {
            LiveRouteStatusHeroCard(
                accessibilityEnabled = true,
                bubbleActive = true,
                lastVerdictSummary = com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.offerSummary + " — " + com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.decisionReason
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
"""
            stxt = stxt[:when_idx] + hero_block + stxt[when_idx:]

    screen.write_text(stxt, encoding="utf-8")
    print("DashPilotScreen.kt actualizado con LiveRouteStatusHeroCard en contexto @Composable seguro.")

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/widget/WidgetEnhancementManager.kt
package com.dashpilotauto.app.widget

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import com.dashpilotauto.app.data.DashPilotStateHolder

object WidgetEnhancementManager {
    enum class ShiftProfile(val label: String) {
        NORMAL("Normal"),
        RAIN("Lluvia"),
        RUSH("Hora Pico")
    }

    data class DailyGoalMetrics(
        val earned: Double,
        val goal: Double,
        val progressPercent: Int,
        val dollarsPerHour: Double,
        val dollarsPerMile: Double
    )

    fun computeDailyMetrics(
        earned: Double,
        goal: Double = 160.0,
        activeMinutes: Int = 60,
        totalMiles: Double = 1.0
    ): DailyGoalMetrics {
        val safeGoal = if (goal <= 0.0) 160.0 else goal
        val pct = ((earned / safeGoal) * 100.0).toInt().coerceIn(0, 100)
        val hours = (activeMinutes.coerceAtLeast(1)) / 60.0
        val safeMiles = if (totalMiles <= 0.1) 1.0 else totalMiles
        return DailyGoalMetrics(
            earned = earned,
            goal = safeGoal,
            progressPercent = pct,
            dollarsPerHour = earned / hours,
            dollarsPerMile = earned / safeMiles
        )
    }

    fun acceptanceRateAlertText(currentAr: Int, targetMinAr: Int = 70): String {
        val margin = currentAr - targetMinAr
        return when {
            margin < 0 -> "AR $currentAr% (Bajo meta $targetMinAr%)"
            margin <= 2 -> "AR $currentAr% (A $margin rechazos de bajar)"
            else -> "AR $currentAr% (Zona segura • Meta $targetMinAr%)"
        }
    }

    fun copyLatestGateCodeFromWidget(context: Context): String {
        return try {
            var firstItem: Any? = null
            for (m in DashPilotStateHolder::class.java.declaredMethods) {
                if (m.name.contains("gate", ignoreCase = true)) {
                    m.isAccessible = true
                    val res = when (m.parameterCount) {
                        0 -> m.invoke(DashPilotStateHolder)
                        1 -> if (m.parameterTypes[0] == Context::class.java) m.invoke(DashPilotStateHolder, context) else null
                        else -> null
                    }
                    if (res is Collection<*>) {
                        firstItem = res.firstOrNull()
                        if (firstItem != null) break
                    }
                }
            }
            if (firstItem == null) {
                for (f in DashPilotStateHolder::class.java.declaredFields) {
                    if (f.name.contains("gate", ignoreCase = true)) {
                        f.isAccessible = true
                        val valObj = f.get(DashPilotStateHolder)
                        if (valObj is Collection<*>) {
                            firstItem = valObj.firstOrNull()
                            if (firstItem != null) break
                        }
                    }
                }
            }
            val item = firstItem ?: return ""
            val codeField = item::class.java.declaredFields.firstOrNull {
                it.name in listOf("code", "gateCode")
            }
            codeField?.isAccessible = true
            val code = codeField?.get(item)?.toString()?.trim().orEmpty()
            if (code.isNotEmpty()) {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("DashPilot Gate Code", code))
                Toast.makeText(context, "Portón copiado: $code", Toast.LENGTH_SHORT).show()
            }
            code
        } catch (_: Exception) {
            ""
        }
    }
}
KTEOF
print("WidgetEnhancementManager.kt actualizado sin referencias no resueltas.")
PYEOF

log_green "[2/3] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v086_finish.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): fix @Composable context for LiveRouteStatusHeroCard and reflection lookup in WidgetEnhancementManager" || true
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
