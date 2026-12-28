#!/usr/bin/env bash
# Flujo unificado DashPilotAuto: guardar en Git + Cloudflare Worker + OTA GitHub + ADB Samsung
# Modos:
#   --full         (por defecto) Worker (RESPALDAR -> ACTIVAR) + OTA (PUBLICAR) + Git backup
#   --worker-only  Worker (RESPALDAR -> ACTIVAR) + Git commit/push/backup (sin subir versión APK)
#   --ota-only     Solo OTA GitHub + Git commit/tag/backup + ADB Samsung (sin tocar Worker)
#   --save-only    Solo guardar respaldo en Git (commit + push + backup/ultimo-estable)
set -euo pipefail
cd "$(dirname "$0")/.."

MODE="full"
case "${1:-}" in
  --full|--worker-only|--ota-only|--save-only)
    MODE="${1#--}"
    shift
    ;;
esac

MSG="${1:-Actualización DashPilotAuto PRO}"
BRANCH="$(git rev-parse --abbrev-ref HEAD)"

get_version() {
  python3 - <<'PY'
from pathlib import Path
import re
s = Path("app/build.gradle.kts").read_text(encoding="utf-8")
m = re.search(r'versionName\s*=\s*"([^"]+)"', s)
print(m.group(1) if m else "0.0.0")
PY
}

save_git_backup() {
  local commit_msg="$1"
  local ver
  ver="$(get_version)"
  git add -A
  if ! git diff --cached --quiet; then
    git commit -m "$commit_msg"
  else
    echo "ℹ️ Sin cambios pendientes para commit en Git."
  fi
  git branch -f "backup/v${ver}" HEAD
  git branch -f "backup/ultimo-estable" HEAD
  git push origin "$BRANCH"
  git push -f origin "backup/v${ver}" "backup/ultimo-estable"
  echo "✅ Git sincronizado: rama ${BRANCH}, backup/v${ver} y backup/ultimo-estable."
}

echo "🚀 DashPilotAuto | Modo: ${MODE} | Rama: ${BRANCH} | Versión actual: v$(get_version)"
git status -s

case "$MODE" in
  save-only)
    save_git_backup "chore(backup): ${MSG}"
    ;;

  worker-only)
    ./scripts/publicar_pro.sh --worker-only "$MSG"
    save_git_backup "deploy(worker): ${MSG}"
    ;;

  ota-only)
    bash scripts/release_ota.sh "$MSG"
    VER_NEW="$(get_version)"
    git branch -f "backup/v${VER_NEW}" HEAD
    git push -f origin "backup/v${VER_NEW}"
    echo "✅ OTA v${VER_NEW} y respaldo backup/v${VER_NEW} publicados."
    ;;

  full)
    ./scripts/publicar_pro.sh "$MSG"
    VER_NEW="$(get_version)"
    git branch -f "backup/v${VER_NEW}" HEAD
    git push -f origin "backup/v${VER_NEW}"
    echo "✅ Despliegue completo listo (Worker + OTA v${VER_NEW} + Git)."
    ;;
esac
