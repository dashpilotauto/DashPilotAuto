#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
Y="\033[1;33m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }
log_yellow() { printf "${Y}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando v3.22.17 antes de corregir..."
PREV_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.17-debug.apk"
if [ ! -f "$PREV_APK" ]; then
  PREV_APK="app/build/outputs/apk/debug/app-debug.apk"
fi
if [ -f "$PREV_APK" ]; then
  cp "$PREV_APK" "backups/DashPilotAuto-v3.22.17-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.17: Snapshot before v3.22.18 Kotlin compile fix" || true
git tag -f backup-v3.22.17 HEAD

log_green "[2/4] Corrigiendo constantes de DownloadManager en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
if adv_p.exists():
    txt = adv_p.read_text(encoding="utf-8")
    txt = txt.replace("COLUMN_STATUS", "android.app.DownloadManager.COLUMN_STATUS")
    txt = txt.replace("COLUMN_BYTES_SO_FAR", "android.app.DownloadManager.COLUMN_BYTES_SO_FAR")
    txt = txt.replace("COLUMN_TOTAL_SIZE_BYTES", "android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES")
    txt = txt.replace("android.app.android.app.DownloadManager.", "android.app.DownloadManager.")
    adv_p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo referencias info/ctx en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    lines = sp.read_text(encoding="utf-8").splitlines()
    full_txt = "\n".join(lines)

    # Detecta nombre de variable de contexto en el archivo
    ctx_match = re.findall(r"\bval\s+([A-Za-z0-9_]*ctx[A-Za-z0-9_]*|context)\b", full_txt)
    real_ctx = ctx_match[-1] if ctx_match else "LocalContext.current"

    # Detecta variable que representa la información de release/actualización
    info_match = re.findall(r"\b(?:var|val)\s+([A-Za-z0-9_]*(?:Release|Update|Manifest|Info)[A-Za-z0-9_]*)\b", full_txt)
    real_info = next((m for m in reversed(info_match) if m != "info"), None)

    # Limpia la llamada inyectada en torno a la línea 1245-1256 y la reconstruye usando variables válidas del bloque
    start_idx = max(0, 1235)
    end_idx = min(len(lines), 1260)
    block = "\n".join(lines[start_idx:end_idx])

    if "DashPilotAutoUpdaterHelper.downloadAndInstallApk" in block:
        # Extrae la indentación del bloque
        m_ind = re.search(r"^(\s*)com\.dashpilotauto\.app\.util\.DashPilotAutoUpdaterHelper\.downloadAndInstallApk", block, flags=re.MULTILINE)
        ind = m_ind.group(1) if m_ind else "                                "
        url_expr = f"{real_info}?.apkUrl ?: \"https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.18.apk\"" if real_info else "\"https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.18.apk\""
        ver_expr = f"{real_info}?.versionName ?: \"3.22.18\"" if real_info else "\"3.22.18\""
        ctx_expr = real_ctx if real_ctx != "LocalContext.current" else "androidx.compose.ui.platform.LocalContext.current"

        # Elimina líneas anteriores de downloadAndInstallApk dentro del bloque
        cleaned_block_lines = [
            l for l in block.splitlines()
            if "DashPilotAutoUpdaterHelper.downloadAndInstallApk" not in l
            and "context =" not in l
            and "apkUrl =" not in l
            and "versionName =" not in l
            and "onStatus =" not in l
            and l.strip() != ")"
        ]
        replacement_call = (
            f"{ind}com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(\n"
            f"{ind}    context = {ctx_expr},\n"
            f"{ind}    apkUrl = {url_expr},\n"
            f"{ind}    versionName = {ver_expr},\n"
            f"{ind}    onStatus = {{ msg -> statusText = msg }}\n"
            f"{ind})"
        )
        new_block = "\n".join(cleaned_block_lines) + "\n" + replacement_call
        lines[start_idx:end_idx] = new_block.splitlines()

    # Si en algún otro punto queda 'info.' o 'ctx' suelto sin declarar, lo reemplaza con seguridad
    out_txt = "\n".join(lines)
    if real_info:
        out_txt = re.sub(r"\binfo\.", f"{real_info}.", out_txt)
    sp.write_text(out_txt + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando y publicando v3.22.18 (32218)..."
bash scripts/build_and_publish_release.sh "3.22.18" "32218" "Instalación automática directa sin notificaciones y corrección de compilación."
