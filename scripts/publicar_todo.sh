#!/usr/bin/env bash
# Flujo maestro DashPilotAuto (Auto): Verificar -> RESPALDAR -> ACTIVAR (Worker) -> PUBLICAR (OTA + Git + ADB)
# Se detiene inmediatamente ante cualquier error (set -euo pipefail).
set -euo pipefail
cd "$(dirname "$0")/.."

MODE="full"
INTERACTIVE=0
CANARY=0
while [ $# -gt 0 ]; do
  case "$1" in
    --worker-only) MODE="worker"; shift ;;
    --ota-only)    MODE="ota"; shift ;;
    --interactive) INTERACTIVE=1; shift ;;
    --canary) CANARY=1; INTERACTIVE=1; shift ;;
    -h|--help)
      echo "Uso:"
      echo "  ./scripts/publicar_todo.sh \"Mensaje\"                # Auto: Worker + APK + Commit + Tag + OTA + ADB"
      echo "  ./scripts/publicar_todo.sh --ota-only \"Mensaje\"     # Auto solo App: APK + Commit + Tag + OTA + ADB"
      echo "  ./scripts/publicar_todo.sh --worker-only \"Mensaje\"  # Auto solo Worker + Commit/Push"
      echo "  ./scripts/publicar_todo.sh --interactive \"Mensaje\"  # Con confirmaciones manuales"
      exit 0
      ;;
    *) break ;;
  esac
done

MSG="${1:-Actualización DashPilotAuto PRO}"
BRANCH="$(git rev-parse --abbrev-ref HEAD)"

get_ver() {
  python3 - <<'PY'
from pathlib import Path
import re
s = Path("app/build.gradle.kts").read_text(encoding="utf-8")
m = re.search(r'versionName\s*=\s*"([^"]+)"', s)
assert m, "No se encontró versionName en app/build.gradle.kts"
print(m.group(1))
PY
}

CUR_VER="$(get_ver)"
TARGET_VER="$CUR_VER"
if [ "$MODE" = "full" ] || [ "$MODE" = "ota" ]; then
  TARGET_VER=$(python3 - "$CUR_VER" <<'PYVER'
import sys
p=sys.argv[1].split("."); p[-1]=str(int(p[-1])+1); print("2.1.0" if sys.argv[1]=="2.0.99" else ".".join(p))
PYVER
)
  if git show-ref --verify --quiet "refs/tags/v$TARGET_VER"; then
    echo "Etiqueta local existente; no se publicará."; exit 1
  fi
  if [ -n "$(git ls-remote --tags origin "refs/tags/v$TARGET_VER")" ]; then
    echo "Etiqueta remota existente; no se publicará."; exit 1
  fi
fi
if [ "$CUR_VER" = "2.1.5" ] && [ "$MODE" != "full" ]; then
  echo "La edición v2.1.6 necesita el ciclo completo (Worker, migración y OTA)."; exit 1
fi
echo "=========================================="
echo " DashPilotAuto | Modo: ${MODE} | Base: v${CUR_VER} | Rama: ${BRANCH}"
echo " Mensaje: ${MSG}"
echo "=========================================="

# 1. Verificación previa (tests + compilación + wrangler dry-run)
if [ -f "scripts/verificar_2088.sh" ]; then
  bash scripts/verificar_2088.sh
fi

command -v gh >/dev/null || { echo "❌ Falta GitHub CLI (gh)."; exit 1; }
gh auth status

# 2. Cloudflare Worker (RESPALDAR -> ACTIVAR)
if [ "$MODE" = "full" ] || [ "$MODE" = "worker" ]; then
  if [ "$INTERACTIVE" -eq 1 ]; then
    printf 'Escribe RESPALDAR para exportar D1/KV, aplicar migraciones aditivas previstas y subir versión del Worker sin tráfico: '
    read -r answer
    [ "$answer" = "RESPALDAR" ] || { echo "Cancelado."; exit 1; }
  else
    echo "▶ [AUTO] Ejecutando RESPALDAR (D1/KV + upload Worker)..."
  fi

  python3 scripts/backup_cloudflare_pro.py --confirm

  umask 077
  mkdir -p "$HOME/DashPilotAuto_Backups"
  OUT=$(mktemp -d "$HOME/DashPilotAuto_Backups/publish_${CUR_VER}.XXXXXX")
  W=(npx --yes wrangler@4.177.0)
  CONFIG="stripe_backend/wrangler.jsonc"
  if [ "$TARGET_VER" = "2.1.3" ] && [ -f stripe_backend/migrations/0213_commercial.sql ]; then
    echo "Aplicando migración aditiva 0213, después del respaldo D1/KV."
    "${W[@]}" d1 execute dashpilot_db --remote --config "$CONFIG" --file stripe_backend/migrations/0213_commercial.sql
  fi

  if [ "$TARGET_VER" = "2.1.4" ] && [ -f stripe_backend/migrations/0214_safety_foundation.sql ]; then
    echo "Aplicando migración aditiva 0214 después del respaldo."
    "${W[@]}" d1 execute dashpilot_db --remote --config "$CONFIG" --file stripe_backend/migrations/0214_safety_foundation.sql
  fi
  if [ "$TARGET_VER" = "2.1.5" ] && [ -f stripe_backend/migrations/0215r2_driver_pulse.sql ]; then
    echo "Aplicando únicamente migración nueva 0215r2; 0215 ya aplicada."
    "${W[@]}" d1 execute dashpilot_db --remote --config "$CONFIG" --file stripe_backend/migrations/0215r2_driver_pulse.sql
  fi
  if [ "$TARGET_VER" = "2.1.6" ]; then
    test -f stripe_backend/migrations/0216_workspace.sql || { echo "Falta migración 0216."; exit 1; }
    echo "Aplicando solo migración aditiva 0216."
    "${W[@]}" d1 execute dashpilot_db --remote --config "$CONFIG" --file stripe_backend/migrations/0216_workspace.sql
  fi
  "${W[@]}" deployments status --name dashpilot-billing --json > "$OUT/previous-deployment.json"
  echo "Referencia de recuperación anterior: $OUT/previous-deployment.json"
  "${W[@]}" versions upload --config "$CONFIG" --keep-vars --tag "v${TARGET_VER}" --message "DashPilotAuto v${TARGET_VER}: ${MSG}" | tee "$OUT/upload.log"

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

  if [ "$CANARY" -eq 1 ]; then
    PREVIOUS=$(python3 - "$OUT/previous-deployment.json" <<'PYPREV'
import json,re,sys
d=json.load(open(sys.argv[1]))
if isinstance(d,list) and len(d)==1: d=d[0]
if isinstance(d,dict) and "deployment" in d: d=d["deployment"]
versions=d.get("versions",[]) if isinstance(d,dict) else []
assert len(versions)==1 and float(versions[0].get("percentage",0))==100, "Se requiere versión anterior única al 100%"
v=versions[0].get("version_id") or versions[0].get("id")
assert isinstance(v,str) and re.fullmatch(r"[a-fA-F0-9-]{36}",v), "No se verificó ID anterior"
print(v)
PYPREV
)
    echo "Anterior: $PREVIOUS; nueva: $VERSION"
    printf 'Escribe CANARY para asignar 10%% de tráfico real: '
    read -r answer
    [ "$answer" = "CANARY" ] || { echo "Worker subido sin tráfico."; exit 1; }
    "${W[@]}" versions deploy "$PREVIOUS@90%" "$VERSION@10%" --config "$CONFIG" --message "Canary $TARGET_VER" --yes
    echo "Revisa métricas y servicios manualmente. OTA aún no publicada."
    echo "Recuperación manual: npx --yes wrangler@4.177.0 versions deploy $PREVIOUS@100% --config stripe_backend/wrangler.jsonc --yes"
    printf 'Escribe PROMOVER si las comprobaciones fueron correctas; cualquier otra respuesta revierte el Worker: '
    read -r answer
    if [ "$answer" != "PROMOVER" ]; then
      "${W[@]}" versions deploy "$PREVIOUS@100%" --config "$CONFIG" --message "Canary cancelado" --yes
      exit 1
    fi
  fi
  if [ "$INTERACTIVE" -eq 1 ]; then
    echo "Worker subido: ${VERSION} (aún sin tráfico)"
    printf 'Escribe ACTIVAR para desplegar en producción (100%%): '
    read -r answer
    if [ "$answer" != "ACTIVAR" ]; then
      if [ "$CANARY" -eq 1 ]; then "${W[@]}" versions deploy "$PREVIOUS@100%" --config "$CONFIG" --message "Promoción cancelada" --yes; fi
      echo "Publicación cancelada."; exit 1
    fi
  else
    echo "▶ [AUTO] Ejecutando ACTIVAR (${VERSION}@100%)..."
  fi

  "${W[@]}" versions deploy "${VERSION}@100%" --config "$CONFIG" --message "DashPilotAuto v${TARGET_VER}: ${MSG}" --yes
  "${W[@]}" deployments status --name dashpilot-billing

  python3 - "$CUR_VER" <<'PY'
import json, sys, urllib.request, urllib.error
ver = sys.argv[1]
base = "https://dashpilot-billing.ofrankandrade.workers.dev"
for path, expected in [("/plans", 200), ("/app-config", 200), ("/admin/access", 401), ("/user/account-pro", 401), ("/community/overview", 401), ("/admin/community-212", 401), ("/status", 200), ("/admin/commercial-213", 401)]:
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
if ver in ("2.1.2","2.1.3","2.1.4","2.1.5"):
    req = urllib.request.Request(base + "/companion", headers={"User-Agent": "DashPilotAuto-Diagnostic/2.1.3", "Accept": "text/html"})
    with urllib.request.urlopen(req, timeout=20) as res:
        assert res.status == 200 and "DashPilot Web Companion" in res.read().decode("utf-8")
    print("/companion", 200)
if ver in ("2.1.3","2.1.4","2.1.5"):
    for path in ["/user/wallet-214","/user/privacy-214","/admin/pro-214/overview"]:
        req=urllib.request.Request(base+path,headers={"User-Agent":"DashPilotAuto-Diagnostic/2.1.4","Accept":"application/json"})
        try:
            with urllib.request.urlopen(req,timeout=20) as res:
                raise RuntimeError("Ruta protegida permitió acceso: "+path)
        except urllib.error.HTTPError as e:
            assert e.code==401 and isinstance(json.load(e),dict), "Ruta no disponible o sin protección: "+path
            print(path,e.code)
    req=urllib.request.Request(base+"/admin/pro-214",headers={"User-Agent":"DashPilotAuto-Diagnostic/2.1.4","Accept":"text/html"})
    with urllib.request.urlopen(req,timeout=20) as res:
        assert res.status==200 and "frame-ancestors 'none'" in res.headers.get("Content-Security-Policy","") and ("Centro de gobierno PRO" if ver in ("2.1.4","2.1.5") else "Seguridad e infraestructura") in res.read().decode("utf-8")
    print("/admin/pro-214",200)
if ver in ("2.1.4","2.1.5"):
    class NoRedirect(urllib.request.HTTPRedirectHandler):
        def redirect_request(self, req, fp, code, msg, headers, newurl):
            return None
    opener = urllib.request.build_opener(NoRedirect())
    import time
    old_paths=["/admin/pro-214/governance","/community/moderation-215","/user/moderation-215","/community/pulse-215r2","/user/moderation-215/"]
    new_paths=["/user/journal-sync-216","/community/filters-216","/community/challenge-216","/user/fleet-216","/user/entitlements-216","/user/journal-sync-216/","/admin/pro-214/workspace-216"] if ver=="2.1.5" else []
    for path in old_paths+new_paths:
        req=urllib.request.Request(base+path+"?dp_probe="+str(time.time_ns()),headers={"User-Agent":"DashPilotAuto-Diagnostic/2.1.6","Accept":"application/json","Cache-Control":"no-cache"})
        try:
            response=opener.open(req,timeout=20)
        except urllib.error.HTTPError as e:
            response=e
        with response as res:
            code=res.code
            content=res.headers.get("Content-Type","")
            marker=res.headers.get("X-DP-Route","")
            try:
                data=json.loads(res.read(65536))
            except (ValueError, UnicodeError):
                data=None
            print(path,"HTTP",code,"tipo",content,"marca",marker,"JSON",isinstance(data,dict),flush=True)
            assert code==401 and "application/json" in content and isinstance(data,dict) and isinstance(data.get("error"),str), "Protección no verificada: "+path
            if not path.startswith("/admin/"):
                assert marker==("216-protected" if path in new_paths else "215r2-protected"), "No se verificó el Worker esperado: "+path
    with urllib.request.urlopen(urllib.request.Request(base+"/status/incidents-215",headers={"User-Agent":"DashPilotAuto-Diagnostic/2.1.5","Accept":"application/json"}),timeout=20) as res:
        assert res.status==200 and isinstance(json.load(res).get("incidents"),list)
        print("/status/incidents-215",200)
print("✅ Smoke test de producción OK.")
PY
fi

# 3. Si es --worker-only, guardar cambios en Git y terminar
if [ "$MODE" = "worker" ]; then
  git add stripe_backend/worker.js scripts/publicar_todo.sh 2>/dev/null || true
  if ! git diff --cached --quiet; then
    git commit -m "chore(worker): ${MSG}"
    git push origin "$BRANCH"
  fi
  echo "✅ Worker desplegado y cambios respaldados en Git (${BRANCH})."
  exit 0
fi

# 4. Compilar, subir versión, firmar APK, commit + tag + OTA en GitHub + ADB
chmod +x scripts/release_ota.sh
if [ "$INTERACTIVE" -eq 1 ]; then
  bash scripts/release_ota.sh "$MSG"
else
  echo "▶ [AUTO] Ejecutando PUBLICAR (APK + Tag + OTA GitHub + ADB)..."
  printf 'PUBLICAR\n' | bash scripts/release_ota.sh "$MSG"
fi

# 5. Rama de respaldo fija backup/vX.Y.Z
NEW_VER="$(get_ver)"
if git show-ref --verify --quiet "refs/heads/backup/v${NEW_VER}"; then
  [ "$(git rev-parse "backup/v${NEW_VER}")" = "$(git rev-parse HEAD)" ] || {
    echo "Respaldo local existente con otro commit. No se sobrescribe."; exit 1; }
else
  git branch "backup/v${NEW_VER}" HEAD
fi
git push origin "backup/v${NEW_VER}"
echo "✅ Ciclo completo terminado: v${NEW_VER} publicada en OTA y respaldada en backup/v${NEW_VER} y backup/ultimo-estable."
