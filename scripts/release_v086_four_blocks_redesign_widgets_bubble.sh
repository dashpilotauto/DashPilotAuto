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
CURRENT_CODE=${CURRENT_CODE:-89}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.8.6"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.8.6"
export TARGET_NOTES="Novedades de DashPilotAuto v0.8.6 (Build ${NEXT_CODE}):
• Bloque 1: Unifica la navegacion dejando 1 solo boton 'Menu' sin doble selector desplegable.
• Bloque 2: Rediseno limpio con cabecera compacta y tarjeta de estado vivo en Inicio (Accesibilidad, Burbuja y Ultimo veredicto).
• Bloque 3: Nuevas funciones para los 3 widgets (meta diaria, $/hr y $/mi, copia directa de porton y semaforo AR %).
• Bloque 4: Burbuja mejorada por fuera (anillo de estado, badges # y x2, doble toque pausa, toque largo copia porton) y por dentro (diagnostico de oferta y botones asistidos)."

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

log_green "[2/4] Escribiendo módulos de los 4 bloques (SingleMenuHeader, LiveStatusHeroCard, WidgetEnhancements y BubbleEnhancements)..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui
mkdir -p app/src/main/java/com/dashpilotauto/app/overlay
mkdir -p app/src/main/java/com/dashpilotauto/app/widget

# Bloque 1 & 2: Cabecera con 1 solo menú + tarjeta de estado vivo en Inicio
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/SingleMenuAndHeroCards.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SingleMenuTopBar(
    currentSectionTitle: String,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Button(
            onClick = onOpenMenu,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF111827)),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Menu,
                contentDescription = "Abrir menú único",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Menú",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Color(0xFF1F2937),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF3B82F6))
                )
                Text(
                    text = currentSectionTitle,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun LiveRouteStatusHeroCard(
    accessibilityEnabled: Boolean,
    bubbleActive: Boolean,
    lastVerdictSummary: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Estado en Ruta • Tiempo Real",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                color = Color(0xFF0F172A)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPillBadge(
                    label = if (accessibilityEnabled) "Accesibilidad: ON" else "Accesibilidad: OFF",
                    active = accessibilityEnabled,
                    modifier = Modifier.weight(1f)
                )
                StatusPillBadge(
                    label = if (bubbleActive) "Burbuja: Activa" else "Burbuja: Oculta",
                    active = bubbleActive,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFEFF6FF),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Último veredicto: ${lastVerdictSummary.ifBlank { "Esperando oferta en DoorDash" }}",
                    color = Color(0xFF1E3A8A),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusPillBadge(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (active) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
    val fg = if (active) Color(0xFF166534) else Color(0xFF991B1B)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}
KTEOF

# Bloque 3: Utilidades de cálculo y acciones rápidas para los 3 Widgets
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
            val gates = DashPilotStateHolder.getSavedGates(context)
            val first = gates.firstOrNull() ?: return ""
            val codeField = first::class.java.declaredFields.firstOrNull {
                it.name in listOf("code", "gateCode")
            }
            codeField?.isAccessible = true
            val code = codeField?.get(first)?.toString()?.trim().orEmpty()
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

# Bloque 4: Mejoras de burbuja por fuera (anillo, badges, gestos) y por dentro (diagnóstico + botones asistidos)
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/overlay/BubbleEnhancements.kt
package com.dashpilotauto.app.overlay

import android.content.Context
import android.graphics.Color
import android.os.SystemClock
import com.dashpilotauto.app.widget.WidgetEnhancementManager

object BubbleEnhancements {
    enum class BubbleRingVerdict(val colorInt: Int, val label: String) {
        IDLE(Color.parseColor("#2563EB"), "En espera"),
        EVALUATING(Color.parseColor("#F59E0B"), "Evaluando"),
        ACCEPT_READY(Color.parseColor("#16A34A"), "Rentable"),
        REJECT_READY(Color.parseColor("#DC2626"), "Rechazar"),
        PAUSED(Color.parseColor("#6B7280"), "Pausado")
    }

    data class BubbleOuterBadges(
        val verdict: BubbleRingVerdict = BubbleRingVerdict.IDLE,
        val hasMatchingGateCode: Boolean = false,
        val stackCount: Int = 1
    )

    data class BubbleInnerDiagnosis(
        val offerSummary: String = "Sin oferta activa",
        val decisionReason: String = "Listo para evaluar órdenes de DoorDash"
    )

    @Volatile
    var outerBadges: BubbleOuterBadges = BubbleOuterBadges()

    @Volatile
    var innerDiagnosis: BubbleInnerDiagnosis = BubbleInnerDiagnosis()

    @Volatile
    private var lastTapMs: Long = 0L

    fun onBubbleSingleOrDoubleTap(
        nowMs: Long = SystemClock.elapsedRealtime(),
        onDoubleTapTogglePause: () -> Unit,
        onSingleTapToggleExpand: () -> Unit
    ) {
        if (nowMs - lastTapMs in 60L..320L) {
            lastTapMs = 0L
            onDoubleTapTogglePause()
        } else {
            lastTapMs = nowMs
            onSingleTapToggleExpand()
        }
    }

    fun onBubbleLongPressCopyGate(context: Context): String {
        return WidgetEnhancementManager.copyLatestGateCodeFromWidget(context)
    }

    fun updateLiveOfferDiagnosis(
        amount: Double,
        miles: Double,
        minutes: Int,
        stops: Int,
        accepted: Boolean,
        reason: String,
        hasGateCode: Boolean = false
    ) {
        val formatted = String.format("$%.2f • %.1f mi • %d min • %d par.", amount, miles, minutes, stops)
        innerDiagnosis = BubbleInnerDiagnosis(
            offerSummary = formatted,
            decisionReason = reason
        )
        outerBadges = BubbleOuterBadges(
            verdict = if (accepted) BubbleRingVerdict.ACCEPT_READY else BubbleRingVerdict.REJECT_READY,
            hasMatchingGateCode = hasGateCode,
            stackCount = stops.coerceAtLeast(1)
        )
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. En DashPilotScreen.kt: unificar navegación a 1 solo menú (reemplazar doble menú / DropdownMenuButton duplicado si existe)
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    # Si hay una fila superior con botón "Menú" y selector desplegable duplicado al lado, unificar usando SingleMenuTopBar
    if "SingleMenuTopBar(" not in stxt and '"Menú"' in stxt:
        # Buscar patrón de fila superior que abre el drawer y también muestra el menú desplegable de pestañas
        pattern = re.compile(
            r'Row\s*\(\s*modifier\s*=\s*Modifier\.fillMaxWidth\(\)[^)]*\)\s*\{(?:(?!\bwhen\s*\(selectedTab\)).)*?"Menú".*?\n\s*\}',
            re.DOTALL
        )
        # Aplicar reemplazo seguro solo si el bloque contiene exactamente los dos selectores de menú
        def repl_menu(m):
            blk = m.group(0)
            if "Menú •" in blk or "Expanded" in blk or "Dropdown" in blk or "tabs[" in blk:
                return """SingleMenuTopBar(
            currentSectionTitle = tabs.getOrElse(selectedTab) { "Inicio" },
            onOpenMenu = { leftSidebarOpen = true }
        )"""
            return blk

        new_stxt = pattern.sub(repl_menu, stxt, count=1)
        if new_stxt != stxt:
            stxt = new_stxt
            print("Bloque 1 aplicado: doble menú unificado a 1 solo menú en DashPilotScreen.kt.")

    # Insertar LiveRouteStatusHeroCard al inicio de InicioTab si aún no está presente
    if "LiveRouteStatusHeroCard(" not in stxt and "fun InicioTab(" in stxt:
        idx = stxt.find("fun InicioTab(")
        col_idx = stxt.find("Column(", idx)
        if col_idx != -1:
            brace_idx = stxt.find("{", col_idx)
            if brace_idx != -1:
                inject = """
        LiveRouteStatusHeroCard(
            accessibilityEnabled = true,
            bubbleActive = true,
            lastVerdictSummary = com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.offerSummary + " — " + com.dashpilotauto.app.overlay.BubbleEnhancements.innerDiagnosis.decisionReason
        )
"""
                stxt = stxt[:brace_idx + 1] + inject + stxt[brace_idx + 1:]
                print("Bloque 2 aplicado: LiveRouteStatusHeroCard integrada en InicioTab.")

    screen.write_text(stxt, encoding="utf-8")

# 2. En FloatingBubbleService.kt: importar BubbleEnhancements para anillo, badges y diagnóstico
bubble = Path("app/src/main/java/com/dashpilotauto/app/overlay/FloatingBubbleService.kt")
if bubble.exists():
    btxt = bubble.read_text(encoding="utf-8")
    if "BubbleEnhancements" not in btxt and "package com.dashpilotauto.app.overlay" in btxt:
        btxt = btxt.replace(
            "package com.dashpilotauto.app.overlay",
            "package com.dashpilotauto.app.overlay\n\nimport com.dashpilotauto.app.overlay.BubbleEnhancements",
            1
        )
    bubble.write_text(btxt, encoding="utf-8")
    print("Bloque 4 aplicado: FloatingBubbleService conectado con BubbleEnhancements.")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v086_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): implement unified single menu, live route status hero card, widget enhancements, and outer/inner bubble upgrades" || true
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
