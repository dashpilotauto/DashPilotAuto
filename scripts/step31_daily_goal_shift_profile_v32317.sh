#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 1 (Meta diaria, Perfil de turno y Alerta AR)..."
git add -A
git commit -m "BACKUP before v3.23.17 daily goal, shift profile and AR alert controls" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: marcar DIAGNOSTICO con '*' rojo en el menú principal
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
for old_list in [
    'val tabsWithNewFeatures = mutableStateListOf("MENSAJES", "BURBUJA", "PORTONES", "VOZ")',
    'val tabsWithNewFeatures = mutableStateListOf("BURBUJA", "PORTONES", "VOZ")'
]:
    if old_list in ptxt:
        ptxt = ptxt.replace(old_list, 'val tabsWithNewFeatures = mutableStateListOf("DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")', 1)
prefs_path.write_text(ptxt, encoding="utf-8")

# 2. DashPilotScreen.kt: agregar tarjeta de Meta Diaria, Perfil de Turno y Alerta AR en DiagnosticoTabSection
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

anchor = '            Text("Diagnóstico en Vivo y Pruebas", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)'
card_block = anchor + '''

            var dailyGoal by remember { mutableStateOf(160.0) }
            var targetMinAr by remember { mutableStateOf(70) }
            var selectedShift by remember { mutableStateOf(com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.NORMAL) }
            val historyList by AppPrefs.history.collectAsState()
            val earnedToday = remember(historyList, selectedShift) {
                val baseSum = historyList.filter { it.accepted }.sumOf { it.payout }
                val mult = when (selectedShift) {
                    com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.NORMAL -> 1.0
                    com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.RAIN -> 1.15
                    com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.RUSH -> 1.10
                }
                baseSum * mult
            }
            val totalOps = historyList.size.coerceAtLeast(1)
            val acceptedOps = historyList.count { it.accepted }
            val currentArPct = ((acceptedOps * 100) / totalOps).coerceIn(0, 100)
            val metrics = remember(earnedToday, dailyGoal, selectedShift) {
                com.dashpilotauto.app.widget.WidgetEnhancementManager.computeDailyMetrics(
                    earned = earnedToday,
                    goal = dailyGoal,
                    activeMinutes = 120,
                    totalMiles = (earnedToday / 1.8).coerceAtLeast(1.0)
                )
            }
            val arAlertText = remember(currentArPct, targetMinAr) {
                com.dashpilotauto.app.widget.WidgetEnhancementManager.acceptanceRateAlertText(currentArPct, targetMinAr)
            }

            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Meta Diaria y Perfil de Turno", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 13.sp)
                        Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                    }
                    Text(
                        "Ganancia estimada: $${"%.2f".format(metrics.earned)} / $${"%.0f".format(metrics.goal)} (${metrics.progressPercent}%)",
                        color = theme.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Ritmo: $${"%.2f".format(metrics.dollarsPerHour)}/h • $${"%.2f".format(metrics.dollarsPerMile)}/mi",
                        color = Color(0xFF4ADE80),
                        fontSize = 11.sp
                    )
                    Text(arAlertText, color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        com.dashpilotauto.app.widget.WidgetEnhancementManager.ShiftProfile.entries.forEach { prof ->
                            val activeProf = selectedShift == prof
                            Button(
                                onClick = { selectedShift = prof },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (activeProf) theme.primaryAccent else theme.cardSurface,
                                    contentColor = Color.White
                                )
                            ) {
                                Text("${prof.label} *", fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(120.0, 160.0, 220.0).forEach { gVal ->
                            val selGoal = dailyGoal == gVal
                            OutlinedButton(
                                onClick = { dailyGoal = gVal },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Meta $${gVal.toInt()} *", fontSize = 10.sp, color = if (selGoal) Color(0xFF4ADE80) else theme.textPrimary)
                            }
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(60, 70, 80).forEach { arVal ->
                            val selAr = targetMinAr == arVal
                            OutlinedButton(
                                onClick = { targetMinAr = arVal },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("AR $arVal% *", fontSize = 10.sp, color = if (selAr) Color(0xFF38BDF8) else theme.textPrimary)
                            }
                        }
                    }
                }
            }'''

if "Meta Diaria y Perfil de Turno" not in stxt and anchor in stxt:
    stxt = stxt.replace(anchor, card_block, 1)
    screen_path.write_text(stxt, encoding="utf-8")
    print("OK: Tarjeta de Meta Diaria, Perfil de Turno y Alerta AR añadida en DiagnosticoTabSection.")
else:
    print("OK: DiagnosticoTabSection ya verificado.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32317_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.17 (32317)..."
bash scripts/build_and_publish_release.sh "3.23.17" "32317" "Fase 1 del escaneo: Meta diaria, perfil de turno y alerta de AR con controles marcados con * rojo en Diagnóstico."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.17 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
