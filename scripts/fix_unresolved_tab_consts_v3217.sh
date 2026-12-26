#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.21.7 (versionCode 32107)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32107", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.7{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Corrigiendo resolución dinámica de pestañas en Editable3x3MenuGrid (DashPilotScreen.kt)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.6", "DashPilotAuto • v3.21.7")
txt = txt.replace("Versión instalada: v3.21.6 (32106)", "Versión instalada: v3.21.7 (32107)")
txt = txt.replace("if (info.latestVersionCode > 32106)", "if (info.latestVersionCode > 32107)")

# Detecta el enum usado en selectedTab: <EnumName> dentro de Editable3x3MenuGrid
m = re.search(r"private fun Editable3x3MenuGrid\([^)]*selectedTab:\s*([A-Za-z0-9_]+)", txt, flags=re.DOTALL)
tab_type = m.group(1) if m else None

if tab_type and tab_type != "String":
    # Reemplaza la función resolveTab completa para usar enumValues<TabType>() sin depender de nombres fijos
    old_resolve = re.search(
        r"fun resolveTab\(key: String\):\s*" + re.escape(tab_type) + r"\s*=\s*when\s*\(key\.uppercase\(\)\)\s*\{.*?\n\s*\}",
        txt,
        flags=re.DOTALL
    )
    new_resolve = f"""fun resolveTab(key: String): {tab_type} {{
        val all = enumValues<{tab_type}>()
        val k = key.trim().uppercase()
        all.firstOrNull {{ it.name.equals(k, ignoreCase = true) }}?.let {{ return it }}
        val aliases = when (k) {{
            "UPDATES" -> listOf("UPDATES", "UPDATE", "AJUSTES", "SETTINGS")
            "BURBUJA" -> listOf("BURBUJA", "BUBBLE", "FILTROS", "FILTERS")
            "FILTROS" -> listOf("FILTROS", "FILTERS", "INICIO", "HOME")
            "MENSAJES" -> listOf("MENSAJES", "MESSAGES", "CHAT")
            "HISTORIAL" -> listOf("HISTORIAL", "HISTORY", "CAJA")
            "AJUSTES" -> listOf("AJUSTES", "SETTINGS", "UPDATES")
            else -> listOf(k)
        }}
        for (alias in aliases) {{
            val hit = all.firstOrNull {{ it.name.equals(alias, ignoreCase = true) }}
            if (hit != null) return hit
        }}
        return all.first()
    }}"""
    if old_resolve:
        txt = txt[:old_resolve.start()] + new_resolve + txt[old_resolve.end():]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.21.7 e instalando..."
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
git commit -m "FIX v3.21.7: Resolve tab enum entries dynamically via enumValues in Editable3x3MenuGrid" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.7 COMPILADO"
log_green "=========================================================="
