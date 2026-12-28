#!/usr/bin/env bash
# One coordinated release. Do not run during an active delivery or while users are making payments.
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
from pathlib import Path
import re
s=Path("app/build.gradle.kts").read_text()
assert re.search(r'versionName\s*=\s*"2\.0\.87"',s) and re.search(r'versionCode\s*=\s*32603\b',s), "Este flujo exige la base 2.0.87 (32603). No repitas el incremento."
PY
bash scripts/verificar_2088.sh
command -v gh >/dev/null
gh auth status
if git show-ref --verify --quiet refs/tags/v2.0.88 || [ -n "$(git ls-remote --tags origin refs/tags/v2.0.88)" ]; then
  echo "La etiqueta v2.0.88 ya existe. No se publicará otra versión."; exit 1
fi
echo "El servidor nuevo exige sesión en operaciones antiguas. Actualiza los clientes a v2.0.88; los anteriores necesitan actualizarse para esos canjes, estadísticas, perfil y pagos vinculados."
echo "El export D1 puede interrumpir consultas brevemente. No restaurar SQL de forma automática: contiene datos privados y el hash v2 no es legible en el Worker anterior."
printf 'Escribe RESPALDAR para exportar D1/KV y subir una versión del Worker sin desplegar: '
read -r answer
[ "$answer" = RESPALDAR ] || { echo "Cancelado."; exit 1; }
python3 scripts/backup_cloudflare_pro.py --confirm
umask 077
OUT=$(mktemp -d "$HOME/DashPilotAuto_Backups/publish_2088.XXXXXX")
W=(npx --yes wrangler@4.177.0)
CONFIG=stripe_backend/wrangler.jsonc
"${W[@]}" versions upload --config "$CONFIG" --keep-vars --tag v2.0.88 --message "DashPilotAuto v2.0.88: seguridad y cuentas" | tee "$OUT/upload.log"
VERSION=$(python3 - "$OUT/upload.log" <<'PY'
import re,sys
from pathlib import Path
s=Path(sys.argv[1]).read_text()
m=re.findall(r'Worker Version ID:\s*([0-9a-fA-F-]{36})',s)
assert len(m)==1,"No se pudo identificar la versión subida; no se desplegará."
print(m[0])
PY
)
"${W[@]}" versions view "$VERSION" --config "$CONFIG" --json > "$OUT/new-version.json"
# Do not print actual bindings or credential values. Reject unknown schema or missing secrets.
python3 - "$OUT/new-version.json" <<'PY'
import json,sys
from pathlib import Path
data=json.loads(Path(sys.argv[1]).read_text())
pairs=set()
def walk(x):
    if isinstance(x,dict):
        if isinstance(x.get("name"),str) and isinstance(x.get("type"),str):pairs.add((x["name"],x["type"]))
        for v in x.values():walk(v)
    elif isinstance(x,list):
        for v in x:walk(v)
walk(data)
for key in ("ADMIN_KEY","ADMIN_SUPPORT_KEY","ADMIN_FINANCE_KEY","ADMIN_OPERATIONS_KEY","STRIPE_SECRET_KEY","STRIPE_WEBHOOK_SECRET","ACCOUNT_TOTP_KEY"):
    assert (key,"secret_text") in pairs,"No se verificó secreto: "+key
assert ("DB","d1") in pairs and ("LICENSES_KV","kv_namespace") in pairs,"Faltan recursos D1/KV"
print("Bindings de producción verificados sin mostrar credenciales.")
PY
echo "Worker subido: $VERSION (aún sin tráfico)"
printf 'Escribe ACTIVAR para desplegar en producción: '
read -r answer
[ "$answer" = ACTIVAR ] || { echo "Worker queda subido, no desplegado."; exit 1; }
"${W[@]}" versions deploy "$VERSION@100%" --config "$CONFIG" --message "DashPilotAuto v2.0.88" --yes
"${W[@]}" deployments status --name dashpilot-billing
python3 - <<'PY'
import json,urllib.request,urllib.error
base="https://dashpilot-billing.ofrankandrade.workers.dev"
for path,expected in [("/plans",200),("/app-config",200),("/admin/access",401),("/user/account-pro",401)]:
    req=urllib.request.Request(base+path,headers={"User-Agent":"DashPilotAuto-Diagnostic/2.0.88","Accept":"application/json"})
    try:
        with urllib.request.urlopen(req,timeout=20) as f: code=f.status; data=json.load(f)
    except urllib.error.HTTPError as e: code=e.code; data=json.load(e)
    print(path,code)
    assert code==expected and isinstance(data,dict),"Comprobación de producción fallida."
PY
# Existing script increments exactly once, commits, tags, signs/verifies APK, publishes OTA,
# verifies remote artifact and installs on connected Samsung. Confirmation PUBLICAR.
bash scripts/release_ota.sh "Seguridad de cuentas, dispositivos, notificaciones, estadísticas admin y protección del lanzamiento"
