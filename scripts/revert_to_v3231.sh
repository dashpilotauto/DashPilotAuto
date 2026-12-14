#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

BACKUP_BRANCH="backup/before-v3231-$(date +%Y%m%d-%H%M%S)"
log_green "[ 10%] Guardando respaldo del estado actual en la rama $BACKUP_BRANCH..."
git branch "$BACKUP_BRANCH" HEAD || true

log_green "[ 25%] Buscando commit o tag de v3.23.1..."
TARGET_REF=""
for cand in "v3.23.1" "3.23.1" "refs/tags/v3.23.1" "refs/tags/3.23.1"; do
    if git rev-parse --verify "$cand" >/dev/null 2>&1; then
        TARGET_REF="$cand"
        break
    fi
done

if [ -z "$TARGET_REF" ]; then
    TARGET_REF=$(git log -n 80 --grep="3\.23\.1\|3231" --format="%H" | head -n 1 || true)
fi

if [ -z "$TARGET_REF" ]; then
    echo "No se encontró el tag ni commit de v3.23.1 en el historial local."
    echo "Commits recientes:"
    git log -n 12 --oneline
    exit 1
fi

log_green "[ 40%] Restaurando proyecto a v3.23.1 ($TARGET_REF)..."
git reset --hard "$TARGET_REF"
git clean -fd -e "scripts/revert_to_v3231.sh"

BUILD_LOG="/tmp/dashpilot_revert_v3231.log"
log_green "[ 65%] Compilando v3.23.1 (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    cat "$BUILD_LOG"
    exit 1
}

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 88%] Instalando v3.23.1 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Restauración a v3.23.1 completada (respaldo en $BACKUP_BRANCH)"
