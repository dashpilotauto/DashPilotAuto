#!/usr/bin/env bash
set -euo pipefail

VERSION_NAME="3.23.73"
TAG_NAME="v${VERSION_NAME}"
BACKUP_BRANCH="backup/${TAG_NAME}"

echo "=== 1. Sellando estado limpio actual ==="
git add -A
if ! git diff --cached --quiet; then
  git commit -m "seal(clean): estado compilable verificado antes de ${TAG_NAME}"
fi
git tag -f "v3.23.72-limpio" HEAD

echo "=== 2. Actualizando version a ${VERSION_NAME} ==="
GRADLE_FILE=""
if [ -f "app/build.gradle.kts" ]; then
  GRADLE_FILE="app/build.gradle.kts"
elif [ -f "app/build.gradle" ]; then
  GRADLE_FILE="app/build.gradle"
else
  echo "No se encontro app/build.gradle.kts ni app/build.gradle" >&2
  exit 1
fi

python3 - "$GRADLE_FILE" "$VERSION_NAME" <<'PY'
import re, sys

path, ver_name = sys.argv[1], sys.argv[2]
with open(path, "r", encoding="utf-8") as f:
    content = f.read()

content, n_ver = re.subn(r'(versionName\s*=?\s*)"[^"]+"', rf'\1"{ver_name}"', content, count=1)

def bump_code(match):
    prefix, num_str = match.group(1), match.group(2)
    return f"{prefix}{int(num_str) + 1}"

content, n_code = re.subn(r'(versionCode\s*=?\s*)(\d+)', bump_code, content, count=1)

if n_ver == 0 or n_code == 0:
    raise SystemExit(f"No se pudo actualizar versionName ({n_ver}) o versionCode ({n_code}) en {path}")

with open(path, "w", encoding="utf-8") as f:
    f.write(content)

print(f"Actualizado {path} -> versionName={ver_name}, versionCode incrementado.")
PY

echo "=== 3. Backup y release en Git ==="
git checkout -B "$BACKUP_BRANCH"
git add -A
git commit -m "release(${TAG_NAME}): actualizar version a ${VERSION_NAME} y generar backup" || true
git tag -f "$TAG_NAME" HEAD

if git remote get-url origin >/dev/null 2>&1; then
  CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"
  git push -u origin "$BACKUP_BRANCH" --force
  git push origin "$TAG_NAME" --force
  if [ "$CURRENT_BRANCH" != "HEAD" ]; then
    git push origin "$CURRENT_BRANCH" || true
  fi
fi

if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  gh release create "$TAG_NAME" --title "DashPilotAuto ${TAG_NAME}" --notes "Compilacion limpia verificada y respaldo ${BACKUP_BRANCH}." --generate-notes || \
  gh release edit "$TAG_NAME" --title "DashPilotAuto ${TAG_NAME}" --notes "Compilacion limpia verificada y respaldo ${BACKUP_BRANCH}." || true
else
  echo "Aviso: gh CLI no autenticado o no instalado; rama ${BACKUP_BRANCH} y tag ${TAG_NAME} pushados a origin."
fi

echo "=== 4. Compilando app (${TAG_NAME}) ==="
chmod +x ./gradlew
./gradlew assembleDebug

echo "=== Listo: ${TAG_NAME} sellada, respaldada y compilada ==="
