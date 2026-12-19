#!/usr/bin/env zsh
set -euo pipefail

VERSION="3.24.8"
TAG="v${VERSION}"
BRANCH="$(git rev-parse --abbrev-ref HEAD)"
BACKUP_DIR="../backups/DashPilotAuto_${TAG}_$(date +%Y%m%d_%H%M%S)"

echo "==> 1. Verificando estado limpio en ${BRANCH}"
if [[ -n "$(git status --porcelain)" ]]; then
  echo "Hay cambios sin commitear. Revisa antes de sellar o inclúyelos conscientemente."
  git status -s
fi

echo "==> 2. Backup local completo (excluyendo build/.gradle/release_out)"
mkdir -p "$BACKUP_DIR"
rsync -a --exclude='.git' --exclude='build' --exclude='.gradle' --exclude='release_out' --exclude='*.iml' ./ "$BACKUP_DIR/"
echo "Backup guardado en: $BACKUP_DIR"

echo "==> 3. Actualizando versionCode / versionName en app/build.gradle.kts"
if [[ -f "app/build.gradle.kts" ]]; then
  CURRENT_CODE=$(grep -oE 'versionCode\s*=\s*[0-9]+' app/build.gradle.kts | head -n1 | grep -oE '[0-9]+')
  NEXT_CODE=$((CURRENT_CODE + 1))
  perl -i -pe "s/versionCode\\s*=\\s*\\d+/versionCode = ${NEXT_CODE}/" app/build.gradle.kts
  perl -i -pe "s/versionName\\s*=\\s*\"[^\"]+\"/versionName = \"${VERSION}\"/" app/build.gradle.kts
  echo "Gradle actualizado: versionCode=${NEXT_CODE}, versionName=${VERSION}"
fi

echo "==> 4. Actualizando version.json limpio"
cat > version.json <<JSON
{
  "versionName": "${VERSION}",
  "tag": "${TAG}",
  "releasedAt": "$(date -u +%Y-%m-%dT%H:%M:%SZ)",
  "repo": "https://github.com/dashpilotauto/DashPilotAuto"
}
JSON

echo "==> 5. Compilando APK/AAB de release"
./gradlew clean assembleRelease bundleRelease

APK_PATH=$(find app/build/outputs/apk/release -name "*.apk" | head -n1 || true)
AAB_PATH=$(find app/build/outputs/bundle/release -name "*.aab" | head -n1 || true)

mkdir -p release_out
[[ -n "${APK_PATH:-}" ]] && cp "$APK_PATH" "release_out/DashPilotAuto-${TAG}.apk"
[[ -n "${AAB_PATH:-}" ]] && cp "$AAB_PATH" "release_out/DashPilotAuto-${TAG}.aab"

echo "==> 6. Commit, tag y push a GitHub"
git add -A
git commit -m "release: ${TAG}"
git tag -a "${TAG}" -m "Release ${TAG}"
git push origin "${BRANCH}" --tags

echo "==> 7. Publicando GitHub Release con binarios"
if command -v gh >/dev/null 2>&1; then
  ASSETS=()
  [[ -f "release_out/DashPilotAuto-${TAG}.apk" ]] && ASSETS+=("release_out/DashPilotAuto-${TAG}.apk")
  [[ -f "release_out/DashPilotAuto-${TAG}.aab" ]] && ASSETS+=("release_out/DashPilotAuto-${TAG}.aab")
  gh release create "${TAG}" "${ASSETS[@]}" --title "DashPilotAuto ${TAG}" --generate-notes
else
  echo "gh CLI no instalado: sube los archivos de release_out/ manualmente en GitHub Releases."
fi

echo "==> Listo: ${TAG} sellada, respaldada, compilada y subida."
