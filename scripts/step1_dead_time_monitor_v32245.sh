#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_step1_dead_time() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Crear módulo independiente DeadTimeMonitor.kt
monitor_path = Path("app/src/main/java/com/dashpilotauto/app/service/DeadTimeMonitor.kt")
monitor_path.parent.mkdir(parents=True, exist_ok=True)
monitor_code = '''package com.dashpilotauto.app.service

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

object DeadTimeMonitor {
    @Volatile
    private var lastOfferTimestampMs: Long = System.currentTimeMillis()

    @Volatile
    private var alertTriggeredForCurrentStreak: Boolean = false

    fun recordOfferActivity(nowMs: Long = System.currentTimeMillis()) {
        lastOfferTimestampMs = nowMs
        alertTriggeredForCurrentStreak = false
    }

    fun resetStreak(nowMs: Long = System.currentTimeMillis()) {
        lastOfferTimestampMs = nowMs
        alertTriggeredForCurrentStreak = false
    }

    fun elapsedMinutes(nowMs: Long = System.currentTimeMillis()): Long {
        val diffMs = (nowMs - lastOfferTimestampMs).coerceAtLeast(0L)
        return diffMs / 60_000L
    }

    fun checkAndNotifyColdZone(
        context: Context,
        enabled: Boolean,
        thresholdMinutes: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!enabled) {
            alertTriggeredForCurrentStreak = false
            return false
        }
        val safeThreshold = thresholdMinutes.coerceIn(1, 180)
        val elapsed = elapsedMinutes(nowMs)
        if (elapsed >= safeThreshold && !alertTriggeredForCurrentStreak) {
            alertTriggeredForCurrentStreak = true
            vibrateColdZoneAlert(context)
            return true
        }
        return false
    }

    private fun vibrateColdZoneAlert(context: Context) {
        try {
            val pattern = longArrayOf(0L, 280L, 140L, 280L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val vibrator = vm?.defaultVibrator
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(pattern, -1)
                }
            }
        } catch (_: Throwable) {
        }
    }
}
'''
monitor_path.write_text(monitor_code, encoding="utf-8")

# 2. Agregar preferencias en AppPrefs.kt si no existen
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
if prefs_path.exists():
    ptxt = prefs_path.read_text(encoding="utf-8")
    if "deadTimeAlertEnabled" not in ptxt:
        if "import androidx.compose.runtime.mutableStateOf" not in ptxt:
            ptxt = ptxt.replace(
                "package com.dashpilotauto.app.data",
                "package com.dashpilotauto.app.data\n\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.mutableIntStateOf\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.setValue"
            )
        ptxt = re.sub(
            r"(object AppPrefs\s*\{)",
            r"\1\n    var deadTimeAlertEnabled by mutableStateOf(true)\n    var deadTimeThresholdMinutes by mutableIntStateOf(15)\n",
            ptxt,
            count=1
        )
        prefs_path.write_text(ptxt, encoding="utf-8")

# 3. Conectar registro de actividad al detectar ofertas en FloatingOfferBubbleService.kt
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if bubble_path.exists():
    btxt = bubble_path.read_text(encoding="utf-8")
    if "DeadTimeMonitor.recordOfferActivity()" not in btxt:
        target = 'offerText.ifBlank { "$0.00 • 0.0 mi" }'
        if target in btxt:
            btxt = btxt.replace(
                target,
                'target.also { if (offerText.isNotBlank()) DeadTimeMonitor.recordOfferActivity() }',
                1
            )
        bubble_path.write_text(btxt, encoding="utf-8")

# 4. Agregar tarjeta de configuración de Zona Fría en DashPilotScreen.kt
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")
    if "DeadTimeColdZoneCard" not in stxt:
        card_composable = '''
@Composable
private fun DeadTimeColdZoneCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled
    val threshold = com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes
    val elapsed = com.dashpilotauto.app.service.DeadTimeMonitor.elapsedMinutes()
    val options = listOf(5, 10, 15, 20)

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Monitor de Tiempo Muerto",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Sin ofertas: $elapsed min • Límite: $threshold min",
                        color = if (elapsed >= threshold) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled = it
                        if (it) com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { mins ->
                    val selected = threshold == mins
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes = mins },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF334155),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            androidx.compose.material3.Button(
                onClick = {
                    com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0F172A),
                    contentColor = Color(0xFF38BDF8)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador de espera", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
'''
        stxt = stxt.rstrip() + "\n" + card_composable + "\n"

        # Insertar llamada a DeadTimeColdZoneCard() dentro de un @Composable principal si existe
        main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+DashPilotScreen\s*\([^)]*\)\s*\{)", stxt)
        if main_fn:
            idx = main_fn.end()
            stxt = stxt[:idx] + "\n    DeadTimeColdZoneCard()" + stxt[idx:]

        screen_path.write_text(stxt, encoding="utf-8")
PYEOF
}

log_green "[ 20%] Aplicando Paso 1: Monitor de Tiempo Muerto y Alerta de Zona Fría..."
git add -A
git commit -m "BACKUP before v3.22.45 Step 1 DeadTimeMonitor" || true
apply_step1_dead_time

BUILD_LOG="/tmp/dashpilot_v32245_build.log"
COMPILED=0

for attempt in 1 2 3; do
  log_green "[ 50%] Compilando proyecto (intento ${attempt}/3)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  cat "$BUILD_LOG"
  log_green "Error de compilación detectado en el intento ${attempt}."
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar el Paso 1."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.45 (32245)..."
bash scripts/build_and_publish_release.sh "3.22.45" "32245" "Paso 1: Monitor de Tiempo Muerto y Alerta de Zona Fría con umbral configurable (5/10/15/20 min) y reinicio rápido."

log_green "[100%] Build succesfull"
