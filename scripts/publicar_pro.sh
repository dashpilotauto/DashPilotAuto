#!/usr/bin/env bash
# Flujo coordinado PRO: RESPALDAR -> ACTIVAR (Cloudflare Worker) -> PUBLICAR (OTA GitHub + Samsung)
set -euo pipefail
cd "$(dirname "$0")/.."

WORKER_ONLY=0
if [ "${1:-}" = "--worker-only" ]; then
  WORKER_ONLY=1
  shift
fi
MSG="${1:-Actualización DashPilotAuto PRO}"

CUR_VER=$(python3 - <<'PY'
from pathlib import Path
import re
s = Path("app/build.gradle.kts").read_text(encoding="utf-8")
m = re.search(r'versionName\s*=\s*"([^"]+)"', s)
assert m, "No se encontró versionName en app/build.gradle.kts"
print(m.group(1))
PY
)

if [ -f "scripts/verificar_2088.sh" ]; then
  bash scripts/verificar_2088.sh
fi

command -v gh >/dev/null
gh auth status

echo "Versión base actual: v${CUR_VER} | Mensaje: ${MSG}"
echo "El export D1 puede interrumpir consultas brevemente. No restaurar SQL de forma automática."
printf 'Escribe RESPALDAR para exportar D1/KV y subir una versión del Worker sin desplegar: '
read -r answer
[ "$answer" = RESPALDAR ] || { echo "Cancelado."; exit 1; }

python3 scripts/backup_cloudflare_pro.py --confirm

umask 077
mkdir -p "$HOME/DashPilotAuto_Backups"
OUT=$(mktemp -d "$HOME/DashPilotAuto_Backups/publish_${CUR_VER}.XXXXXX")
W=(npx --yes wrangler@4.177.0)
CONFIG=stripe_backend/wrangler.jsonc

"${W[@]}" versions upload --config "$CONFIG" --keep-vars --tag "v${CUR_VER}" --message "DashPilotAuto v${CUR_VER}: ${MSG}" | tee "$OUT/upload.log"

VERSION=$(python3 - "$OUT/upload.log" <<'PY'
import re, sys
from pathlib import Path
s = Path(sys.argv[1]).read_text(encoding="utf-8")
m = re.findall(r'Worker Version ID:\s*([0-9a-fA-F-]{36})', s)
assert len(m) == 1, "No se pudo identificar la versión subida; no se desplegará."
print(m[0])
PY
)

"${W[@]}" versions view "$VERSION" --config "$CONFIG" --json > "$OUT/new-version.json"

python3 - "$OUT/new-version.json" <<'PY'
import json, sys
from pathlib import Path
data = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
pairs = set()
def walk(x):
    if isinstance(x, dict):
        if isinstance(x.get("name"), str) and isinstance(x.get("type"), str):
            pairs.add((x["name"], x["type"]))
        for v in x.values(): walk(v)
    elif isinstance(x, list):
        for v in x: walk(v)
walk(data)
for key in ("ADMIN_KEY", "ADMIN_SUPPORT_KEY", "ADMIN_FINANCE_KEY", "ADMIN_OPERATIONS_KEY", "STRIPE_SECRET_KEY", "STRIPE_WEBHOOK_SECRET", "ACCOUNT_TOTP_KEY"):
    assert (key, "secret_text") in pairs, "No se verificó secreto: " + key
assert ("DB", "d1") in pairs and ("LICENSES_KV", "kv_namespace") in pairs, "Faltan recursos D1/KV"
print("✅ Bindings y secretos de producción verificados sin exponer credenciales.")
PY

echo "Worker subido: $VERSION (aún sin tráfico)"
printf 'Escribe ACTIVAR para desplegar en producción: '
read -r answer
[ "$answer" = ACTIVAR ] || { echo "Worker queda subido, no desplegado."; exit 1; }

"${W[@]}" versions deploy "$VERSION@100%" --config "$CONFIG" --message "DashPilotAuto v${CUR_VER}: ${MSG}" --yes
"${W[@]}" deployments status --name dashpilot-billing

python3 - "$CUR_VER" <<'PY'
import json, sys, urllib.request, urllib.error
ver = sys.argv[1]
base = "https://dashpilot-billing.ofrankandrade.workers.dev"
for path, expected in [("/plans", 200), ("/app-config", 200), ("/admin/access", 401), ("/user/account-pro", 401)]:
    req = urllib.request.Request(base + path, headers={"User-Agent": f"DashPilotAuto-Diagnostic/{ver}", "Accept": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=20) as f:
            code = f.status
            data = json.load(f)
    except urllib.error.HTTPError as e:
        code = e.code
        data = json.load(e)
    print(path, code)
    assert code == expected and isinstance(data, dict), "Comprobación de producción fallida en " + path
print("✅ Smoke test de producción OK.")
PY

if [ "$WORKER_ONLY" -eq 1 ]; then
  echo "✅ Worker desplegado en producción (modo --worker-only, sin crear nueva versión OTA)."
  exit 0
fi

bash scripts/release_ota.sh "$MSG"
