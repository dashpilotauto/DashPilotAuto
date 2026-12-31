#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
CHANGELOG="${1:-Actualización DashPilotAuto}"
GRADLE_FILE=app/build.gradle.kts
command -v gh >/dev/null || { echo "Falta GitHub CLI (gh)"; exit 1; }
gh auth status
BRANCH=$(git symbolic-ref --short HEAD)
read -r CUR_NAME CUR_CODE NEW_NAME NEW_CODE < <(python3 - "$GRADLE_FILE" <<'PY'
import os,re,sys
from pathlib import Path
s=Path(sys.argv[1]).read_text()
n=re.search(r'versionName\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+)"',s)
c=re.search(r'versionCode\s*=\s*(\d+)',s)
assert n and c, "Versiones Gradle incompatibles"
v=n.group(1); parts=v.split(".");parts[-1]=str(int(parts[-1])+1)
if v == "2.0.99": parts = ["2","1","0"]
target=os.environ.get("DP_RELEASE_TARGET","")
if target:
    assert target=="2.1.26" and (v,int(c.group(1))) in [("2.1.24",32640),("2.1.25",32641)], "Base incompatible con edición integral"
    print(v,c.group(1),target,32642)
else:
    print(v,c.group(1),".".join(parts),int(c.group(1))+1)
PY
)
TAG="v$NEW_NAME"
if git show-ref --verify --quiet "refs/tags/$TAG"; then echo "Etiqueta local existente: $TAG"; exit 1; fi
REMOTE_TAG=$(git ls-remote --tags origin "refs/tags/$TAG")
if [ -n "$REMOTE_TAG" ]; then echo "Etiqueta remota existente: $TAG"; exit 1; fi
echo "Versión: $CUR_NAME ($CUR_CODE) -> $NEW_NAME ($NEW_CODE)"
git status --short
echo "Revisa los cambios. Escribe PUBLICAR para construir y publicar $TAG:"
read -r answer
[ "$(printf '%s' "$answer" | tr '[:lower:]' '[:upper:]')" = PUBLICAR ] || { echo "Cancelado."; exit 1; }
# Keep existing version files intact if build/tests fail before commit.
BACKUP=$(mktemp -d)
cp "$GRADLE_FILE" "$BACKUP/build.gradle.kts"
cp version.json "$BACKUP/version.json"
phase=build
cleanup() {
  rc=$?
  if [ "$rc" -ne 0 ] && [ "$phase" = build ]; then
    cp "$BACKUP/build.gradle.kts" "$GRADLE_FILE"
    cp "$BACKUP/version.json" version.json
    echo "Compilación/preparación fallida; versión local restaurada. No publiques el APK parcial."
  elif [ "$rc" -ne 0 ]; then
    echo "Publicación incompleta. Revisa git status, etiquetas y gh release antes de reintentar; no vuelvas a incrementar a ciegas."
  fi
  rm -rf "$BACKUP"
}
trap cleanup EXIT
python3 - "$GRADLE_FILE" "$NEW_NAME" "$NEW_CODE" <<'PY'
from pathlib import Path
import re,sys
p=Path(sys.argv[1]);s=p.read_text()
s,n=re.subn(r'(versionCode\s*=\s*)\d+',lambda m:m[1]+sys.argv[3],s,count=1);assert n==1
s,n=re.subn(r'(versionName\s*=\s*")[^"]+(")',lambda m:m[1]+sys.argv[2]+m[2],s,count=1);assert n==1
p.write_text(s)
PY
command -v node >/dev/null || { echo "Falta Node.js para validar el servidor"; exit 1; }
for test in stripe_backend/tests/*_test.mjs; do node "$test"; done
./gradlew :app:assembleRelease :app:testDebugUnitTest
APK_SRC=$(python3 - "$NEW_NAME" "$NEW_CODE" <<'PY'
from pathlib import Path
import json,sys
d=Path("app/build/outputs/apk/release")
m=json.loads((d/"output-metadata.json").read_text())
assert m["applicationId"]=="com.dashpilotauto.app"
matches=[e for e in m["elements"] if e["versionName"]==sys.argv[1] and e["versionCode"]==int(sys.argv[2]) and not e.get("filters")]
assert len(matches)==1, "No existe APK universal inequívoco"
p=d/matches[0]["outputFile"]
assert p.is_file() and p.stat().st_size>0 and "unsigned" not in p.name
print(p)
PY
)
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
SIGNER=$(find "$SDK/build-tools" -type f -name apksigner 2>/dev/null | sort | tail -n 1)
[ -n "$SIGNER" ] || { echo "No se encontró apksigner"; exit 1; }
"$SIGNER" verify "$APK_SRC"
mkdir -p release_out "release_builds/$TAG"
DEST="release_out/DashPilotAuto-$TAG.apk"
cp "$APK_SRC" "$DEST"
cp "$DEST" "release_builds/$TAG/"
python3 - "$DEST" "$NEW_NAME" "$NEW_CODE" "$CHANGELOG" <<'PY'
from pathlib import Path
from datetime import datetime,timezone
import hashlib,json,sys
p=Path("version.json");d=json.loads(p.read_text())
v=sys.argv[2];tag="v"+v;repo=d["repo"].rstrip("/")
d.update(versionName=v,versionCode=int(sys.argv[3]),tag=tag,
    releasedAt=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    apkUrl=f"{repo}/releases/download/{tag}/DashPilotAuto-{tag}.apk",
    changelog=f"{tag}: {sys.argv[4]}",sha256=hashlib.sha256(Path(sys.argv[1]).read_bytes()).hexdigest())
for target in [p,Path("release_out/version.json"),Path(f"release_builds/{tag}/version.json")]:
    target.write_text(json.dumps(d,ensure_ascii=False,indent=2)+"\n")
PY
# Only known source paths and release metadata, not arbitrary files or local secrets.
git add -- app/src app/build.gradle.kts scripts stripe_backend version.json
if git ls-files --error-unmatch release_out/version.json >/dev/null 2>&1; then
    git add -u -- release_out/version.json
fi
# SQL backups remain forbidden. Only the exact reviewed schema migration may be committed.
python3 - <<'PYCHECK'
import hashlib, re, subprocess, sys
paths = subprocess.check_output(["git","diff","--cached","--name-only","-z"]).decode().split("\0")
private = re.compile(r"(^|/)(\.env([.]|$)|secrets?[^/]*\.json$|[^/]*\.(pem|p12|jks|keystore|sql)$)", re.I)
approved = {"stripe_backend/migrations/0213_commercial.sql": "6adda7daefd17332ee773c555791f720b9e10a194679a334014924c47ee737e6", "stripe_backend/migrations/0214_safety_foundation.sql": "58521e20cfa561a91a55db86e1bac921b05cc85e4c24679fb1b1b1df4fe6de55", "stripe_backend/migrations/0215_governance.sql": "d04a20f485a43fcb070fd70f069d15d94f23d5fa5206095bfc238a799a47b2e7", "stripe_backend/migrations/0215r2_driver_pulse.sql": "192c9a759dd4fb7b7429d031e6557d17a73a6ae9f57190e98b98aeecea9545c6", "stripe_backend/migrations/0216_workspace.sql": "fda7a7db32af74adfc57a106b8972fd21599b3715a3ae59774a3a63ab5e7d733", "stripe_backend/migrations/0218_super_suite.sql": "73e5954c6943596e734e6ee9229124d949a565a3a3b6ac9657ad475b9c3d0c75", "stripe_backend/migrations/0220_wallet_store_ux.sql": "129a93091be27d56b2435c02a971b2b1a15ddf410c3adad17923b79e5167ab1d", "stripe_backend/migrations/0224_sales_center.sql": "e28eee672b390f3c22d2da2b0cddcab6a121d72cc9cbfee1702f587be9ffb366"} 
blocked = []
for path in filter(None, paths):
    if not private.search(path): continue
    if path in approved:
        staged = subprocess.run(["git","show",":"+path],capture_output=True)
        if staged.returncode == 0 and hashlib.sha256(staged.stdout).hexdigest() == approved[path]:
            print("Migración SQL revisada:", path)
            continue
    blocked.append(path)
if blocked:
    for path in blocked: print("Archivo privado o no aprobado:",path,file=sys.stderr)
    sys.exit(1)
PYCHECK
phase=publish
git commit -m "release: $TAG ($NEW_CODE) - $CHANGELOG"
git tag -a "$TAG" -m "Release $TAG"
git push origin "$BRANCH"
git push origin "refs/tags/$TAG"
gh release create "$TAG" "$DEST" release_out/version.json --verify-tag --title "DashPilotAuto $TAG" --notes "$TAG ($NEW_CODE): $CHANGELOG"
# Verify actual remote assets before declaring the release stable.
mkdir -p "$BACKUP/remote"
gh release download "$TAG" --pattern "DashPilotAuto-$TAG.apk" --pattern "version.json" --dir "$BACKUP/remote"
python3 - "$DEST" "$BACKUP/remote" "$NEW_NAME" "$NEW_CODE" <<'PYVERIFY'
import hashlib,json,sys
from pathlib import Path
local=Path(sys.argv[1]);remote=Path(sys.argv[2])
def digest(p):
 h=hashlib.sha256()
 with p.open("rb") as f:
  for block in iter(lambda:f.read(1024*1024),b""):h.update(block)
 return h.hexdigest()
m=json.loads((remote/"version.json").read_text())
assert m["versionName"]==sys.argv[3] and m["versionCode"]==int(sys.argv[4]),"Versión remota incorrecta"
assert digest(local)==digest(remote/local.name)==m["sha256"],"APK remoto no coincide"
print("APK remoto y metadatos verificados.")
PYVERIFY
# Never force push an existing tag or backup branch.
git push origin "HEAD:refs/heads/backup/$TAG"
git branch "backup/$TAG" HEAD
git push origin HEAD:refs/heads/backup/ultimo-estable
git branch -f backup/ultimo-estable HEAD
echo "OTA publicado: $TAG ($NEW_CODE)"
ADB=$(command -v adb || true)
[ -n "$ADB" ] || ADB="$SDK/platform-tools/adb"
if [ -x "$ADB" ]; then
  if ! "$ADB" devices | grep -qE "[[:space:]]device$"; then echo "ADB: sin dispositivo conectado; instalación aplazada."; fi
  "$ADB" devices | awk 'NR>1 && $2=="device" {print $1}' | while IFS= read -r serial; do
    manufacturer=$("$ADB" -s "$serial" shell getprop ro.product.manufacturer | tr -d '\r' | tr '[:upper:]' '[:lower:]')
    if [ "$manufacturer" = samsung ]; then
      "$ADB" -s "$serial" install -r "$DEST"
      installed=$("$ADB" -s "$serial" shell dumpsys package com.dashpilotauto.app | tr -d '\r')
      printf '%s\n' "$installed" | grep -E "versionName=$NEW_NAME$"
      printf '%s\n' "$installed" | grep -E "versionCode=$NEW_CODE([[:space:]]|$)"
    fi
  done
fi
echo "Listo: $TAG ($NEW_CODE), commit, tag y OTA."
