#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.20.7..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3207", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.7{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Añadiendo preferencias de Stacks en Filtros y Metas Diaria/Semanal en AppPrefs.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

stack_goal_funcs = """
    fun isStackSmartFilterEnabled(c: Context): Boolean = prefs(c).getBoolean("stack_smart_filter_v3207", true)
    fun setStackSmartFilterEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("stack_smart_filter_v3207", v).apply()

    fun getStackMinPerStop(c: Context): Float = prefs(c).getFloat("stack_min_per_stop_v3207", 5.5f)
    fun setStackMinPerStop(c: Context, v: Float) = prefs(c).edit().putFloat("stack_min_per_stop_v3207", v.coerceAtLeast(0f)).apply()

    fun getStackMinStopsTrigger(c: Context): Int = prefs(c).getInt("stack_min_stops_v3207", 2)
    fun setStackMinStopsTrigger(c: Context, v: Int) = prefs(c).edit().putInt("stack_min_stops_v3207", v.coerceAtLeast(2)).apply()

    fun getStackMaxMpm(c: Context): Float = prefs(c).getFloat("stack_max_mpm_v3207", 5.8f)
    fun setStackMaxMpm(c: Context, v: Float) = prefs(c).edit().putFloat("stack_max_mpm_v3207", v.coerceAtLeast(0.5f)).apply()

    fun getDailyEarningsGoal(c: Context): Double = prefs(c).getString("daily_goal_v3207", "150.00")?.toDoubleOrNull() ?: 150.0
    fun setDailyEarningsGoal(c: Context, v: Double) = prefs(c).edit().putString("daily_goal_v3207", v.coerceAtLeast(1.0).toString()).apply()

    fun getWeeklyEarningsGoal(c: Context): Double = prefs(c).getString("weekly_goal_v3207", "900.00")?.toDoubleOrNull() ?: 900.0
    fun setWeeklyEarningsGoal(c: Context, v: Double) = prefs(c).edit().putString("weekly_goal_v3207", v.coerceAtLeast(1.0).toString()).apply()
"""

if "isStackSmartFilterEnabled" not in txt:
    txt = txt.replace(
        "    fun isMasterAppActive(c: Context)",
        stack_goal_funcs + "\n    fun isMasterAppActive(c: Context)"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Mejorando detección de stacks (+, 2 paradas, 3 paradas) y evaluación en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

old_stops_fn = """    private fun extractStopsCount(joined: String): Int {
        val stopsMatch = Regex(\"\"\"(\\d+)\\s*(paradas|stops|pedidos|orders)\"\"\", RegexOption.IGNORE_CASE).find(joined)
        return stopsMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: 1
    }"""

new_stops_fn = """    private fun extractStopsCount(joined: String): Int {
        val stopsMatch = Regex(\"\"\"(\\d+)\\s*(paradas|stops|pedidos|orders|entregas|pickups)\"\"\", RegexOption.IGNORE_CASE).find(joined)
        val explicitStops = stopsMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (explicitStops != null && explicitStops >= 2) return explicitStops
        val plusMatches = Regex(\"\"\"\\+\\s*(\\d+)?\\s*(parada|stop|pedido|order|entrega)?\"\"\", RegexOption.IGNORE_CASE).findAll(joined).count()
        val hasPlusToken = joined.contains(" + ") || joined.endsWith("+") || joined.contains("orden doble", true) || joined.contains("double order", true)
        return when {
            explicitStops != null -> explicitStops.coerceAtLeast(1)
            plusMatches >= 2 -> 3
            plusMatches == 1 || hasPlusToken -> 2
            else -> 1
        }
    }"""

if old_stops_fn in txt:
    txt = txt.replace(old_stops_fn, new_stops_fn)

old_stack_eval = """        if (AppPrefs.isMinPerStopFilterEnabled(applicationContext) && stops > 1) {
            val minStop = AppPrefs.getMinPerStop(applicationContext).toDouble()
            if (perStop < minStop) failures.add("Por parada $${"%.2f".format(perStop)} < $${"%.2f".format(minStop)}")
        }"""

new_stack_eval = """        if (AppPrefs.isMinPerStopFilterEnabled(applicationContext) && stops > 1) {
            val minStop = AppPrefs.getMinPerStop(applicationContext).toDouble()
            if (perStop < minStop) failures.add("Por parada $${"%.2f".format(perStop)} < $${"%.2f".format(minStop)}")
        }
        if (AppPrefs.isStackSmartFilterEnabled(applicationContext)) {
            val minStopsTrigger = AppPrefs.getStackMinStopsTrigger(applicationContext)
            if (stops >= minStopsTrigger) {
                val stackMinPerStop = AppPrefs.getStackMinPerStop(applicationContext).toDouble()
                if (perStop < stackMinPerStop) {
                    failures.add("Stack ($stops p): $${"%.2f".format(perStop)}/parada < $${"%.2f".format(stackMinPerStop)}")
                }
                val stackMaxMpm = AppPrefs.getStackMaxMpm(applicationContext).toDouble()
                val effectiveStackMpm = if (minutes > 0) (minutes * 0.90) / miles else 0.0
                if (effectiveStackMpm > 0.0 && effectiveStackMpm > stackMaxMpm) {
                    failures.add("Ritmo stack ${"%.1f".format(effectiveStackMpm)}m/mi > ${"%.1f".format(stackMaxMpm)}m/mi")
                }
            }
        }"""

if old_stack_eval in txt:
    txt = txt.replace(old_stack_eval, new_stack_eval)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Añadiendo control de Stacks en Filtros (DashPilotScreen.kt) y Metas + $/mi + $/h en Historial (HistoryTabSection.kt)..."
python3 - <<'PYEOF'
from pathlib import Path

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_p.read_text(encoding="utf-8")
stxt = stxt.replace("DashPilotAuto • v3.20.6", "DashPilotAuto • v3.20.7")

if "stackSmartOn" not in stxt:
    stxt = stxt.replace(
        "    var pauseWhenSearchingOn by remember { mutableStateOf(AppPrefs.isPauseWhenSearchingEnabled(context)) }",
        """    var pauseWhenSearchingOn by remember { mutableStateOf(AppPrefs.isPauseWhenSearchingEnabled(context)) }
    var stackSmartOn by remember { mutableStateOf(AppPrefs.isStackSmartFilterEnabled(context)) }
    var stackMinPerStopText by remember { mutableStateOf("%.2f".format(AppPrefs.getStackMinPerStop(context))) }
    var stackMinStopsText by remember { mutableStateOf(AppPrefs.getStackMinStopsTrigger(context).toString()) }
    var stackMaxMpmText by remember { mutableStateOf("%.1f".format(AppPrefs.getStackMaxMpm(context))) }"""
    )

    stxt = stxt.replace(
        "        AppPrefs.setPauseWhenSearchingEnabled(context, pauseWhenSearchingOn)",
        """        AppPrefs.setPauseWhenSearchingEnabled(context, pauseWhenSearchingOn)
        AppPrefs.setStackSmartFilterEnabled(context, stackSmartOn)
        stackMinPerStopText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setStackMinPerStop(context, it) }
        stackMinStopsText.trim().toIntOrNull()?.let { AppPrefs.setStackMinStopsTrigger(context, it) }
        stackMaxMpmText.replace(",", ".").toFloatOrNull()?.let { AppPrefs.setStackMaxMpm(context, it) }"""
    )

    stack_card = """        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("2B. Stacks (+, 2 o 3 Paradas) y Ritmo", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                ToggleOnlyRow(theme, "Filtro inteligente de Stacks (+ / múltiples paradas)", stackSmartOn, Color(0xFF0284C7)) {
                    stackSmartOn = it; applyTypedConfig()
                }
                TypedFilterRow(theme, "Mínimo por parada en stack ($)", stackMinPerStopText, stackSmartOn, KeyboardType.Decimal,
                    onValueChange = { stackMinPerStopText = it },
                    onToggle = { stackSmartOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "A partir de cuántas paradas (ej. 2 o 3)", stackMinStopsText, stackSmartOn, KeyboardType.Number,
                    onValueChange = { stackMinStopsText = it },
                    onToggle = { stackSmartOn = it; applyTypedConfig() }
                )
                TypedFilterRow(theme, "Ritmo máx. stack (min/mi)", stackMaxMpmText, stackSmartOn, KeyboardType.Decimal,
                    onValueChange = { stackMaxMpmText = it },
                    onToggle = { stackSmartOn = it; applyTypedConfig() }
                )
            }
        }
"""

    stxt = stxt.replace(
        '        Card(\n            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),\n            shape = RoundedCornerShape(18.dp),\n            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))\n        ) {\n            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {\n                Text("3. Filtros y AR (Valores Escritos)",',
        stack_card + '\n        Card(\n            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),\n            shape = RoundedCornerShape(18.dp),\n            modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))\n        ) {\n            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {\n                Text("3. Filtros y AR (Valores Escritos)",'
    )

screen_p.write_text(stxt, encoding="utf-8")

hist_p = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
htxt = hist_p.read_text(encoding="utf-8")

if "dailyGoalText" not in htxt:
    htxt = htxt.replace(
        "    val totalAcceptedEarnings = remember(acceptedOrders) {\n        acceptedOrders.sumOf { it.payout }\n    }",
        """    val totalAcceptedEarnings = remember(acceptedOrders) {
        acceptedOrders.sumOf { it.payout }
    }
    val totalAcceptedMiles = remember(acceptedOrders) {
        acceptedOrders.sumOf { it.miles }
    }
    val totalAcceptedMinutes = remember(acceptedOrders) {
        acceptedOrders.sumOf { it.minutes }
    }
    val avgDollarsPerMile = remember(totalAcceptedEarnings, totalAcceptedMiles) {
        if (totalAcceptedMiles > 0.05) totalAcceptedEarnings / totalAcceptedMiles else 0.0
    }
    val avgDollarsPerHour = remember(totalAcceptedEarnings, totalAcceptedMinutes) {
        if (totalAcceptedMinutes > 0) totalAcceptedEarnings / (totalAcceptedMinutes.toDouble() / 60.0) else 0.0
    }

    var dailyGoal by remember { mutableStateOf(AppPrefs.getDailyEarningsGoal(context)) }
    var weeklyGoal by remember { mutableStateOf(AppPrefs.getWeeklyEarningsGoal(context)) }
    var showGoalsEditor by remember { mutableStateOf(false) }"""
    )

    goals_and_avgs_ui = """                // Promedios reales $/mi y $/h en órdenes aceptadas
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text("PROMEDIO $/MI", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(avgDollarsPerMile)}/mi", color = Color(0xFF38BDF8), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            Text("PROMEDIO $/H", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(avgDollarsPerHour)}/h", color = Color(0xFFFBBF24), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                // Barras de progreso hacia Meta Diaria y Meta Semanal (Lun-Dom)
                val dailyProgress = (dayAcceptedSum / dailyGoal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                val weeklyProgress = (weekAcceptedSum / weeklyGoal.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Meta Hoy: $${"%.2f".format(dayAcceptedSum)} / $${"%.0f".format(dailyGoal)} (${(dailyProgress * 100).toInt()}%)",
                            color = theme.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = { showGoalsEditor = true },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("Metas", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    LinearProgressIndicator(
                        progress = { dailyProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = Color(0xFF22C55E),
                        trackColor = theme.elevatedSurface
                    )

                    Text(
                        text = "Meta Semana (Lun-Dom): $${"%.2f".format(weekAcceptedSum)} / $${"%.0f".format(weeklyGoal)} (${(weeklyProgress * 100).toInt()}%)",
                        color = theme.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    LinearProgressIndicator(
                        progress = { weeklyProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp),
                        color = Color(0xFF38BDF8),
                        trackColor = theme.elevatedSurface
                    )
                }
"""

    htxt = htxt.replace(
        '                Surface(\n                    color = theme.elevatedSurface,\n                    shape = RoundedCornerShape(12.dp),\n                    modifier = Modifier.fillMaxWidth()\n                ) {\n                    Row(\n                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),',
        goals_and_avgs_ui + '\n                Surface(\n                    color = theme.elevatedSurface,\n                    shape = RoundedCornerShape(12.dp),\n                    modifier = Modifier.fillMaxWidth()\n                ) {\n                    Row(\n                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),'
    )

    goals_dialog = """
    if (showGoalsEditor) {
        var dText by remember(dailyGoal) { mutableStateOf("%.2f".format(dailyGoal)) }
        var wText by remember(weeklyGoal) { mutableStateOf("%.2f".format(weeklyGoal)) }
        AlertDialog(
            onDismissRequest = { showGoalsEditor = false },
            containerColor = theme.cardSurface,
            title = { Text("Metas de Ganancias", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HighContrastField(dText, { dText = it }, "Meta diaria ($)", theme, keyboardType = KeyboardType.Decimal)
                    HighContrastField(wText, { wText = it }, "Meta semanal Lun-Dom ($)", theme, keyboardType = KeyboardType.Decimal)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val nextD = dText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(1.0) ?: dailyGoal
                        val nextW = wText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(1.0) ?: weeklyGoal
                        AppPrefs.setDailyEarningsGoal(context, nextD)
                        AppPrefs.setWeeklyEarningsGoal(context, nextW)
                        dailyGoal = nextD
                        weeklyGoal = nextW
                        showGoalsEditor = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoalsEditor = false }) {
                    Text("Cancelar", color = theme.textSecondary)
                }
            }
        )
    }
"""

    htxt = htxt + "\n" + goals_dialog
    hist_p.write_text(htxt, encoding="utf-8")
PYEOF

log_green "[5/5] Compilando APK v3.20.7 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "V3.20.7: Smart stack (+ / 2-3 stops) filter with pace protection and History daily/weekly goals with progress bars and $/mi, $/h averages" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.7 COMPILADO"
log_green "=========================================================="
