#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.16.1..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3161", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.16.1{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Pasando theme: AppThemeStyle a las composables hijas en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

# Llamadas desde DashPilotScreen
txt = txt.replace(
    """            SavedBubbleReadsCard(
                currentState = bubbleState,""",
    """            SavedBubbleReadsCard(
                theme = theme,
                currentState = bubbleState,"""
)
txt = txt.replace(
    "                item { SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount) }\n                item { FiltersAndArTypedSection() }",
    "                item { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }\n                item { FiltersAndArTypedSection(theme) }"
)
txt = txt.replace(
    "            ClassicSection.FILTROS_AR -> {\n                item { FiltersAndArTypedSection() }\n            }",
    "            ClassicSection.FILTROS_AR -> {\n                item { FiltersAndArTypedSection(theme) }\n            }"
)
txt = txt.replace(
    "                item { SummaryTotalsBanner(acceptedSum, rejectedSum, acceptedCount, rejectedCount) }",
    "                item { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }"
)

# Firmas de composables hijas
txt = txt.replace(
    """private fun SavedBubbleReadsCard(
    currentState: BubbleLiveOfferState,""",
    """private fun SavedBubbleReadsCard(
    theme: AppThemeStyle,
    currentState: BubbleLiveOfferState,"""
)
txt = txt.replace(
    "private fun FiltersAndArTypedSection() {",
    "private fun FiltersAndArTypedSection(theme: AppThemeStyle) {"
)

# Llamadas internas dentro de FiltersAndArTypedSection
txt = txt.replace(
    "                ToggleOnlyRow(\"Auto-Aceptar orden\", autoAccept, Color(0xFF16A34A)) {",
    "                ToggleOnlyRow(theme, \"Auto-Aceptar orden\", autoAccept, Color(0xFF16A34A)) {"
)
txt = txt.replace(
    "                ToggleOnlyRow(\"Auto-Rechazar (Capa 1)\", autoReject1, Color(0xFFDC2626)) {",
    "                ToggleOnlyRow(theme, \"Auto-Rechazar (Capa 1)\", autoReject1, Color(0xFFDC2626)) {"
)
txt = txt.replace(
    "                ToggleOnlyRow(\"Confirmar rechazo (Capa 2)\", autoReject2, Color(0xFFDC2626)) {",
    "                ToggleOnlyRow(theme, \"Confirmar rechazo (Capa 2)\", autoReject2, Color(0xFFDC2626)) {"
)
txt = txt.replace(
    "                ToggleOnlyRow(\"Liberar toques en 'Buscando ofertas.'\", pauseWhenSearchingOn, Color(0xFF16A34A)) {",
    "                ToggleOnlyRow(theme, \"Liberar toques en 'Buscando ofertas.'\", pauseWhenSearchingOn, Color(0xFF16A34A)) {"
)
txt = txt.replace(
    "                ToggleOnlyRow(\"Cerrar pop-ups molestos\", dismissPopups, Color(0xFF2563EB)) {",
    "                ToggleOnlyRow(theme, \"Cerrar pop-ups molestos\", dismissPopups, Color(0xFF2563EB)) {"
)
txt = txt.replace(
    "                ToggleOnlyRow(\"Pulsar 'Indicaciones' hacia la tienda\", storeIndicationsOn, Color(0xFF2563EB)) {",
    "                ToggleOnlyRow(theme, \"Pulsar 'Indicaciones' hacia la tienda\", storeIndicationsOn, Color(0xFF2563EB)) {"
)
txt = txt.replace(
    "                ToggleOnlyRow(\"Pulsar 'Indicaciones' al recoger orden\", pickupIndicationsOn, Color(0xFF2563EB)) {",
    "                ToggleOnlyRow(theme, \"Pulsar 'Indicaciones' al recoger orden\", pickupIndicationsOn, Color(0xFF2563EB)) {"
)
txt = txt.replace(
    "                ToggleOnlyRow(\"Marcar entrega en Apto / Edificio\", aptFlagOn, Color(0xFFFBBF24)) {",
    "                ToggleOnlyRow(theme, \"Marcar entrega en Apto / Edificio\", aptFlagOn, Color(0xFFFBBF24)) {"
)

txt = txt.replace(
    "                TypedFilterRow(\"Espera Capa 1 (seg)\",",
    "                TypedFilterRow(theme, \"Espera Capa 1 (seg)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Espera Capa 2 (seg)\",",
    "                TypedFilterRow(theme, \"Espera Capa 2 (seg)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Espera antes de 'Indicaciones' (seg)\",",
    "                TypedFilterRow(theme, \"Espera antes de 'Indicaciones' (seg)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Pago mínimo ($)\",",
    "                TypedFilterRow(theme, \"Pago mínimo ($)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Mínimo $/milla\",",
    "                TypedFilterRow(theme, \"Mínimo $/milla\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Millas máximas (mi)\",",
    "                TypedFilterRow(theme, \"Millas máximas (mi)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Tiempo máximo (min)\",",
    "                TypedFilterRow(theme, \"Tiempo máximo (min)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Cuello botella (min/mi max)\",",
    "                TypedFilterRow(theme, \"Cuello botella (min/mi max)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Mínimo por parada ($)\",",
    "                TypedFilterRow(theme, \"Mínimo por parada ($)\","
)
txt = txt.replace(
    "                TypedFilterRow(\"Compensar si $/mi >= \",",
    "                TypedFilterRow(theme, \"Compensar si $/mi >= \","
)
txt = txt.replace(
    "                TypedFilterRow(\"AR mínimo (%)\",",
    "                TypedFilterRow(theme, \"AR mínimo (%)\","
)

# Firmas de ToggleOnlyRow, TypedFilterRow y SummaryTotalsBanner
txt = txt.replace(
    """private fun ToggleOnlyRow(
    label: String,""",
    """private fun ToggleOnlyRow(
    theme: AppThemeStyle,
    label: String,"""
)
txt = txt.replace(
    """private fun TypedFilterRow(
    label: String,""",
    """private fun TypedFilterRow(
    theme: AppThemeStyle,
    label: String,"""
)
txt = txt.replace(
    """private fun SummaryTotalsBanner(
    acceptedSum: Double,""",
    """private fun SummaryTotalsBanner(
    theme: AppThemeStyle,
    acceptedSum: Double,"""
)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.16.1 e instalando..."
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
git commit -m "FIX v3.16.1: Pass AppThemeStyle parameter into helper composables in DashPilotScreen.kt" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.16.1 COMPILADO"
log_green "=========================================================="
