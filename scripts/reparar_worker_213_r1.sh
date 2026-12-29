#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
W=(npx --yes wrangler@4.177.0)
CONFIG=stripe_backend/wrangler.jsonc
umask 077
mkdir -p "$HOME/DashPilotAuto_Backups"
OUT=$(mktemp -d "$HOME/DashPilotAuto_Backups/worker_213_r1.XXXXXX")
for test in stripe_backend/tests/*_test.mjs; do node "$test"; done
"${W[@]}" deploy --config "$CONFIG" --dry-run --outdir "$OUT/bundle"
"${W[@]}" deployments status --name dashpilot-billing | tee "$OUT/previous-deployment.txt"
if ! grep -Eq '[(]100%[)] (57fe14af-ed4c-4e7d-b06d-b9130766cd51|0df0fa8f-e517-49c2-8d8c-2c2fb3f0ab6f)' "$OUT/previous-deployment.txt"; then
  echo "Despliegue distinto al esperado: no se modifica producción. Revisa el estado." >&2
  exit 1
fi
echo "No se exportará ni migrará D1; no se modificará KV ni se subirán secretos nuevos."
  "${W[@]}" versions upload --config "$CONFIG" --keep-vars --tag "v2.1.3-r1" --message "DashPilotAuto v2.1.3 R1: Worker autónomo" | tee "$OUT/upload.log"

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
print("✅ Bindings y secretos de producción verificados.")
PY


echo "Worker corregido subido: $VERSION"
printf 'Escribe ACTIVAR para desplegar la versión corregida: '
read -r answer
[ "$answer" = ACTIVAR ] || { echo "Cancelado; sin cambio en tráfico."; exit 1; }
"${W[@]}" versions deploy "$VERSION@100%" --config "$CONFIG" --message "DashPilotAuto v2.1.3 R1: Worker autónomo" --yes
"${W[@]}" deployments status --name dashpilot-billing
  python3 - "2.1.2" <<'PY'
import json, sys, urllib.request, urllib.error
ver = sys.argv[1]
base = "https://dashpilot-billing.ofrankandrade.workers.dev"
for path, expected in [("/", 200), ("/plans", 200), ("/app-config", 200), ("/admin/access", 401), ("/user/account-pro", 401), ("/community/overview", 401), ("/admin/community-212", 401), ("/status", 200), ("/admin/commercial-213", 401)]:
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
if ver == "2.1.2":
    req = urllib.request.Request(base + "/companion", headers={"User-Agent": "DashPilotAuto-Diagnostic/2.1.3", "Accept": "text/html"})
    with urllib.request.urlopen(req, timeout=20) as res:
        assert res.status == 200 and "DashPilot Web Companion" in res.read().decode("utf-8")
    print("/companion", 200)
print("✅ Smoke test de producción OK.")
PY
echo "Worker reparado y comprobado. Ahora publica Android con --ota-only."
