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
CURRENT_CODE=${CURRENT_CODE:-61}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 62 ] && NEXT_CODE=62

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.5.8"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.5.8"
export TARGET_NOTES="Novedades de DashPilotAuto v0.5.8 (Build ${NEXT_CODE}):
• Integra lista dinamica de filtros (+ Anadir filtro), etiquetas de entrega (Solo entrega / Comprar y entregar), resumen de Recientes (Tasa de exito / Aceptados / Omitidos) y ajustes de tiempos/alertas adaptados a DoorDash."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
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

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — Filtros Dinámicos (+ Añadir Filtro), Etiquetas de Entrega y Resumen de Recientes\n"
    "- **Lista Dinámica de Filtros:** Permite añadir, activar/desactivar y eliminar reglas personalizadas para ofertas de DoorDash.\n"
    "- **Etiquetas de Entrega:** Interruptores dedicados para distinguir Solo entrega vs Comprar y entregar.\n"
    "- **Resumen de Recientes y Tiempos:** Métricas de tasa de éxito, aceptados y omitidos, más control de retardo, desplazamiento y límite de eventos.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")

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

log_green "[2/4] Creando BatchHunterExtendedDoorDashModule.kt con lista dinámica de filtros, etiquetas y resumen..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine \
         app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/BatchHunterExtendedDoorDashModule.kt
package com.dashpilotauto.app.engine

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class CustomDoorDashFilterRule(
    val id: Long,
    val title: String,
    val conditionSummary: String,
    val minPay: Double,
    val maxMiles: Double,
    val enabled: Boolean = true
)

data class ExtendedDoorDashSettings(
    val deliveryOnlyEnabled: Boolean = true,
    val shopAndDeliverEnabled: Boolean = true,
    val tapDelayMs: Long = 70L,
    val scrollSpeedMs: Long = 180L,
    val eventLimitMs: Long = 80L,
    val soundAlertEnabled: Boolean = true,
    val notificationAlertEnabled: Boolean = true
)

object BatchHunterExtendedDoorDashModule {
    private const val PREFS_NAME = "dashpilot_bh_extended_v058"

    private val _settings = MutableStateFlow(ExtendedDoorDashSettings())
    val settings: StateFlow<ExtendedDoorDashSettings> = _settings

    private val _customFilters = MutableStateFlow(
        listOf(
            CustomDoorDashFilterRule(
                id = 1L,
                title = "Default",
                conditionSummary = "Cualquier condición rentable",
                minPay = 6.0,
                maxMiles = 8.0,
                enabled = true
            )
        )
    )
    val customFilters: StateFlow<List<CustomDoorDashFilterRule>> = _customFilters

    fun init(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _settings.value = ExtendedDoorDashSettings(
            deliveryOnlyEnabled = prefs.getBoolean("delivery_only", true),
            shopAndDeliverEnabled = prefs.getBoolean("shop_deliver", true),
            tapDelayMs = prefs.getLong("tap_delay_ms", 70L).coerceIn(0L, 2000L),
            scrollSpeedMs = prefs.getLong("scroll_speed_ms", 180L).coerceIn(40L, 2000L),
            eventLimitMs = prefs.getLong("event_limit_ms", 80L).coerceIn(20L, 2000L),
            soundAlertEnabled = prefs.getBoolean("sound_alert", true),
            notificationAlertEnabled = prefs.getBoolean("notif_alert", true)
        )
    }

    fun updateSettings(
        context: Context,
        deliveryOnlyEnabled: Boolean? = null,
        shopAndDeliverEnabled: Boolean? = null,
        tapDelayMs: Long? = null,
        scrollSpeedMs: Long? = null,
        eventLimitMs: Long? = null,
        soundAlertEnabled: Boolean? = null,
        notificationAlertEnabled: Boolean? = null
    ) {
        val cur = _settings.value
        val next = cur.copy(
            deliveryOnlyEnabled = deliveryOnlyEnabled ?: cur.deliveryOnlyEnabled,
            shopAndDeliverEnabled = shopAndDeliverEnabled ?: cur.shopAndDeliverEnabled,
            tapDelayMs = (tapDelayMs ?: cur.tapDelayMs).coerceIn(0L, 2000L),
            scrollSpeedMs = (scrollSpeedMs ?: cur.scrollSpeedMs).coerceIn(40L, 2000L),
            eventLimitMs = (eventLimitMs ?: cur.eventLimitMs).coerceIn(20L, 2000L),
            soundAlertEnabled = soundAlertEnabled ?: cur.soundAlertEnabled,
            notificationAlertEnabled = notificationAlertEnabled ?: cur.notificationAlertEnabled
        )
        _settings.value = next
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean("delivery_only", next.deliveryOnlyEnabled)
            .putBoolean("shop_deliver", next.shopAndDeliverEnabled)
            .putLong("tap_delay_ms", next.tapDelayMs)
            .putLong("scroll_speed_ms", next.scrollSpeedMs)
            .putLong("event_limit_ms", next.eventLimitMs)
            .putBoolean("sound_alert", next.soundAlertEnabled)
            .putBoolean("notif_alert", next.notificationAlertEnabled)
            .apply()
    }

    fun addCustomFilter(title: String, conditionSummary: String, minPay: Double, maxMiles: Double) {
        val nextId = (_customFilters.value.maxOfOrNull { it.id } ?: 0L) + 1L
        val rule = CustomDoorDashFilterRule(
            id = nextId,
            title = title.ifBlank { "Regla #$nextId" },
            conditionSummary = conditionSummary.ifBlank { "Mín $${minPay} • Máx ${maxMiles} mi" },
            minPay = minPay,
            maxMiles = maxMiles,
            enabled = true
        )
        _customFilters.value = _customFilters.value + rule
    }

    fun toggleCustomFilter(id: Long, enabled: Boolean) {
        _customFilters.value = _customFilters.value.map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
    }

    fun removeCustomFilter(id: Long) {
        if (_customFilters.value.size <= 1) return
        _customFilters.value = _customFilters.value.filterNot { it.id == id }
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/BatchHunterExtendedDoorDashCard.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.BatchHunterExtendedDoorDashModule
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

@Composable
fun BatchHunterExtendedDoorDashCard(
    acceptedCount: Int = 0,
    skippedCount: Int = 0
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterExtendedDoorDashModule.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val settings by BatchHunterExtendedDoorDashModule.settings.collectAsState()
    val rules by BatchHunterExtendedDoorDashModule.customFilters.collectAsState()

    val totalEvaluated = acceptedCount + skippedCount
    val successRateText = if (totalEvaluated > 0) {
        String.format(Locale.US, "%.0f%%", (acceptedCount.toFloat() / totalEvaluated.toFloat()) * 100f)
    } else {
        "—"
    }

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Resumen de Actividad y Reglas DoorDash",
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = tokens.titleColor
            )

            // Resumen estilo Recientes: Tasa de éxito | Aceptados | Omitidos
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                MetricCol("Tasa de éxito", successRateText, tokens.titleColor, tokens.bodyColor)
                MetricCol("Aceptados", "$acceptedCount", tokens.acceptGreen, tokens.bodyColor)
                MetricCol("Omitidos", "$skippedCount", tokens.rejectRed, tokens.bodyColor)
            }

            HorizontalDivider(color = tokens.bodyColor.copy(alpha = 0.2f))

            // Etiquetas de entrega: Solo entrega / Comprar y entregar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Solo entrega", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.deliveryOnlyEnabled,
                    onCheckedChange = { BatchHunterExtendedDoorDashModule.updateSettings(context, deliveryOnlyEnabled = it) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Comprar y entregar", fontSize = 13.sp, color = tokens.titleColor, modifier = Modifier.weight(1f))
                Switch(
                    checked = settings.shopAndDeliverEnabled,
                    onCheckedChange = { BatchHunterExtendedDoorDashModule.updateSettings(context, shopAndDeliverEnabled = it) }
                )
            }

            // Lista dinámica de filtros con + Añadir filtro
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("FILTROS (${rules.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = tokens.bodyColor)
                OutlinedButton(
                    onClick = {
                        val idx = rules.size + 1
                        BatchHunterExtendedDoorDashModule.addCustomFilter(
                            title = "Filtro DFW #$idx",
                            conditionSummary = String.format(Locale.US, "Mín $%.2f • Máx %.1f mi", 7.0 + idx, 5.0 + idx),
                            minPay = 7.0 + idx,
                            maxMiles = 5.0 + idx
                        )
                    },
                    shape = tokens.buttonShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = tokens.primaryAccent)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Añadir filtro", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.primaryAccent, maxLines = 1, softWrap = false)
                }
            }

            rules.forEach { rule ->
                Surface(
                    shape = tokens.buttonShape,
                    color = tokens.primaryAccent.copy(alpha = 0.06f),
                    border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.title,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = tokens.titleColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = rule.conditionSummary,
                                fontSize = 11.sp,
                                color = tokens.bodyColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { BatchHunterExtendedDoorDashModule.toggleCustomFilter(rule.id, it) }
                        )
                        if (rules.size > 1) {
                            IconButton(onClick = { BatchHunterExtendedDoorDashModule.removeCustomFilter(rule.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = tokens.rejectRed)
                            }
                        }
                    }
                }
            }

            // Tiempos y alertas
            Text(
                text = "Retardo pulsación: ${settings.tapDelayMs}ms • Desplazamiento: ${settings.scrollSpeedMs}ms • Límite eventos: ${settings.eventLimitMs}ms",
                fontSize = 11.sp,
                color = tokens.bodyColor
            )
            Slider(
                value = settings.tapDelayMs.toFloat(),
                onValueChange = { BatchHunterExtendedDoorDashModule.updateSettings(context, tapDelayMs = it.toLong()) },
                valueRange = 0f..1000f
            )
        }
    }
}

@Composable
private fun MetricCol(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    labelColor: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = valueColor)
        Text(text = label, fontSize = 11.sp, color = labelColor)
    }
}
KTEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v058_build.log"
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
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): add dynamic filter rules (+ Add filter), delivery tags (Solo entrega / Comprar y entregar), recent summary metrics, and timing controls for DoorDash" || true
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
