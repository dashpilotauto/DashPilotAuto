#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.20.6..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3206", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.20.6{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Actualizando HistoryTabSection.kt para sumar órdenes aceptadas por fecha en Diario y días guardados en Semana..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
txt = p.read_text(encoding="utf-8")

# Helper para normalizar cualquier timestamp al inicio del día (00:00:00.000)
day_norm_helper = """
private fun startOfDayMillis(ms: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun endOfDayMillis(dayStartMs: Long): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = dayStartMs
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }
    return cal.timeInMillis
}
"""

if "startOfDayMillis" not in txt:
    txt = txt.replace("private fun startOfTodayMs(): Long {", day_norm_helper + "\nprivate fun startOfTodayMs(): Long {")

# Pasa acceptedOrders a SaveThreeTabsDialog
txt = txt.replace(
    """        SaveThreeTabsDialog(
            theme = theme,
            initialTab = initialSaveTab,
            dailyEntries = dailyList,""",
    """        SaveThreeTabsDialog(
            theme = theme,
            initialTab = initialSaveTab,
            acceptedOrders = acceptedOrders,
            dailyEntries = dailyList,"""
)

old_sig = """private fun SaveThreeTabsDialog(
    theme: AppThemeStyle,
    initialTab: SaveModalTab,
    dailyEntries: List<DailyEarningsEntry>,"""

new_sig = """private fun SaveThreeTabsDialog(
    theme: AppThemeStyle,
    initialTab: SaveModalTab,
    acceptedOrders: List<OrderHistoryRecord>,
    dailyEntries: List<DailyEarningsEntry>,"""

if old_sig in txt:
    txt = txt.replace(old_sig, new_sig)

old_daily_state = """    var selectedDayMillis by remember { mutableStateOf(startOfTodayMs()) }
    var dailyAmountText by remember { mutableStateOf("0.00") }
    val formattedDay = remember(selectedDayMillis) { formatSpanishFullDate(selectedDayMillis) }"""

new_daily_state = """    var selectedDayMillis by remember { mutableStateOf(startOfTodayMs()) }
    val dayRangeStart = remember(selectedDayMillis) { startOfDayMillis(selectedDayMillis) }
    val dayRangeEnd = remember(dayRangeStart) { endOfDayMillis(dayRangeStart) }
    val acceptedOrdersForDay = remember(acceptedOrders, dayRangeStart, dayRangeEnd) {
        acceptedOrders.filter { it.timestampMs in dayRangeStart..dayRangeEnd }
    }
    val autoDaySum = remember(acceptedOrdersForDay) {
        acceptedOrdersForDay.sumOf { it.payout }
    }
    var dailyAmountText by remember(dayRangeStart, autoDaySum) {
        mutableStateOf("%.2f".format(autoDaySum))
    }
    val formattedDay = remember(dayRangeStart) { formatSpanishFullDate(dayRangeStart) }"""

if old_daily_state in txt:
    txt = txt.replace(old_daily_state, new_daily_state)

# Muestra el conteo y suma detectada de órdenes aceptadas en la pestaña Diario y sincroniza el día normalizado
txt = txt.replace(
    '                        HighContrastField(dailyAmountText, { dailyAmountText = it }, "Monto total del día ($)", theme, keyboardType = KeyboardType.Decimal)',
    """                        Text(
                            text = "Órdenes aceptadas en fecha: ${acceptedOrdersForDay.size} • Detectado: $${"%.2f".format(autoDaySum)}",
                            color = theme.secondaryAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        HighContrastField(dailyAmountText, { dailyAmountText = it }, "Monto total del día ($)", theme, keyboardType = KeyboardType.Decimal)"""
)

txt = txt.replace(
    """                                    dateMillis = selectedDayMillis,
                                    dateLabel = formattedDay,
                                    totalAmount = amt,
                                    ordersCount = 0""",
    """                                    dateMillis = dayRangeStart,
                                    dateLabel = formattedDay,
                                    totalAmount = amt,
                                    ordersCount = acceptedOrdersForDay.size"""
)

# En Semana, suma los días guardados en el rango de lunes a domingo (normalizando también su fecha)
old_week_sum = """    val summedDaysInWeek = remember(dailyEntries, weekStartMillis, weekEndMillis) {
        dailyEntries.filter { it.dateMillis in weekStartMillis..weekEndMillis }
    }"""

new_week_sum = """    val summedDaysInWeek = remember(dailyEntries, weekStartMillis, weekEndMillis) {
        dailyEntries.filter { entry ->
            val dMs = startOfDayMillis(entry.dateMillis)
            dMs in weekStartMillis..weekEndMillis
        }
    }"""

if old_week_sum in txt:
    txt = txt.replace(old_week_sum, new_week_sum)

txt = txt.replace(
    'text = "Días guardados en rango: ${summedDaysInWeek.size} • Suma automática: $${"%.2f".format(autoWeekSum)}"',
    'text = "Días guardados (Lun-Dom): ${summedDaysInWeek.size} • Total días: $${"%.2f".format(autoWeekSum)}"'
)

p.write_text(txt, encoding="utf-8")

screen_p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_p.exists():
    stxt = screen_p.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.20.5", "DashPilotAuto • v3.20.6")
    screen_p.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.20.6 e instalando..."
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
git commit -m "V3.20.6: Auto-sum accepted orders by selected date in Diario and sum saved daily cards in Semana" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.20.6 COMPILADO"
log_green "=========================================================="
