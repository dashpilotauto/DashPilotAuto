#!/usr/bin/env zsh
set -e

CHANGELOG="${1:-Actualización DashPilotAuto}"

# 1. Leer versión actual de app/build.gradle*
GRADLE_FILE=$(ls app/build.gradle* | head -n 1)
CUR_CODE=$(grep -E 'versionCode\s*=' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]//g')
CUR_NAME=$(grep -E 'versionName\s*=' "$GRADLE_FILE" | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/')

NEW_CODE=$((CUR_CODE + 1))
MAJOR=$(echo "$CUR_NAME" | cut -d. -f1)
MINOR=$(echo "$CUR_NAME" | cut -d. -f2)
PATCH=$(echo "$CUR_NAME" | cut -d. -f3)
NEW_NAME="${MAJOR}.${MINOR}.$((PATCH + 1))"

echo "🚀 Subiendo versión: v${CUR_NAME} (${CUR_CODE}) -> v${NEW_NAME} (${NEW_CODE})"

# 2. Actualizar Gradle y version.json (raíz, release_out y release_builds)
python3 - "$GRADLE_FILE" "$CUR_CODE" "$NEW_CODE" "$CUR_NAME" "$NEW_NAME" "$CHANGELOG" << 'PYEOF'
import sys, json, re
from pathlib import Path

gp = Path(sys.argv[1])
cur_code, new_code = int(sys.argv[2]), int(sys.argv[3])
cur_name, new_name, changelog = sys.argv[4], sys.argv[5], sys.argv[6]

gs = gp.read_text(encoding="utf-8")
gs = re.sub(rf'versionCode\s*=\s*{cur_code}', f'versionCode = {new_code}', gs, count=1)
gs = re.sub(rf'versionName\s*=\s*"{re.escape(cur_name)}"', f'versionName = "{new_name}"', gs, count=1)
gp.write_text(gs, encoding="utf-8")

src = Path("version.json")
if src.exists():
    data = json.loads(src.read_text(encoding="utf-8"))
    from datetime import datetime, timezone
    repo = data.get("repo", "https://github.com/dashpilotauto/DashPilotAuto")
    new_data = dict(data)
    new_data["versionName"] = new_name
    new_data["tag"] = f"v{new_name}"
    new_data["releasedAt"] = datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    new_data["repo"] = repo
    new_data["versionCode"] = new_code
    new_data["apkUrl"] = f"{repo}/releases/download/v{new_name}/DashPilotAuto-v{new_name}.apk"
    new_data["changelog"] = f"v{new_name}: {changelog}"
    out = json.dumps(new_data, indent=2, ensure_ascii=False) + "\n"
    for target in [Path("version.json"), Path("release_out/version.json"), Path(f"release_builds/v{new_name}/version.json")]:
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(out, encoding="utf-8")
PYEOF

# 3. Compilar APK Release firmado (compatible con OTA)
./gradlew assembleRelease
APK_SRC=$(find app/build/outputs/apk/release -name "*.apk" | head -n 1)
mkdir -p release_out "release_builds/v${NEW_NAME}"
cp "$APK_SRC" "release_out/DashPilotAuto-v${NEW_NAME}.apk"
cp "$APK_SRC" "release_builds/v${NEW_NAME}/DashPilotAuto-v${NEW_NAME}.apk"
echo "✅ APK OTA listo: release_out/DashPilotAuto-v${NEW_NAME}.apk"

# 4. Instalar en Samsung automáticamente si está conectado por ADB
if adb devices | grep -w "device" >/dev/null 2>&1; then
    echo "📱 Samsung detectado por ADB. Instalando v${NEW_NAME}..."
    adb install -r "$APK_SRC"
    echo "✅ Instalado en Samsung."
else
    echo "ℹ️ No se detectó Samsung conectado por ADB (se omite instalación)."
fi

# 5. Guardar Commit, Tag y respaldo
git add -A
git commit -m "release: v${NEW_NAME} (${NEW_CODE}) - ${CHANGELOG}" || true
git tag -f "v${NEW_NAME}"
git branch -f backup/ultimo-estable HEAD
git push origin HEAD || true
git push -f origin "v${NEW_NAME}" || true
git push -f origin backup/ultimo-estable || true

# 6. Publicar automáticamente en GitHub Releases (OTA) si gh está disponible
if command -v gh >/dev/null 2>&1; then
    echo "☁️ Publicando v${NEW_NAME} en GitHub Releases..."
    if gh release view "v${NEW_NAME}" >/dev/null 2>&1; then
        gh release upload "v${NEW_NAME}" \
            "release_out/DashPilotAuto-v${NEW_NAME}.apk" \
            "release_out/version.json" --clobber
    else
        gh release create "v${NEW_NAME}" \
            "release_out/DashPilotAuto-v${NEW_NAME}.apk" \
            "release_out/version.json" \
            --title "DashPilotAuto v${NEW_NAME}" \
            --notes "v${NEW_NAME} (${NEW_CODE}): ${CHANGELOG}"
    fi
    echo "✅ Release OTA publicado en GitHub: v${NEW_NAME}"
else
    echo "ℹ️ GitHub CLI (gh) no detectado; se omite publicación automática en Releases."
fi

echo "🎉 Listo: v${NEW_NAME} (${NEW_CODE}) compilada, respaldada y preparada para OTA."
