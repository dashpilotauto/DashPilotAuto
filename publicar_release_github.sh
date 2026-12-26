#!/bin/zsh
set -e

TAG="v1.0.0"
APK_FILE="release_builds/v1.0.0/DashPilotAuto-v1.0.0-release.apk"
JSON_FILE="release_builds/v1.0.0/version.json"

if ! command -v gh >/dev/null 2>&1; then
    echo "❌ Falta GitHub CLI (gh). Instálalo con: brew install gh && gh auth login"
    exit 1
fi

if [ ! -f "$APK_FILE" ] || [ ! -f "$JSON_FILE" ]; then
    echo "❌ No se encontraron $APK_FILE o $JSON_FILE."
    exit 1
fi

echo "🔍 1. Detectando repositorio en origin..."
REMOTE_URL=$(git remote get-url origin)
REPO_SLUG=$(echo "$REMOTE_URL" | sed -E 's#(git@github\.com:|https://github\.com/)##; s#\.git$##')
DIRECT_APK_URL="https://github.com/${REPO_SLUG}/releases/download/${TAG}/DashPilotAuto-v1.0.0-release.apk"
DIRECT_JSON_URL="https://github.com/${REPO_SLUG}/releases/latest/download/version.json"

echo "📝 2. Actualizando apkUrl en $JSON_FILE..."
python3 - "$JSON_FILE" "$DIRECT_APK_URL" << 'PYEOF'
import json, sys
from pathlib import Path

p = Path(sys.argv[1])
data = json.loads(p.read_text(encoding="utf-8"))
data["apkUrl"] = sys.argv[2]
p.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print(f"✅ apkUrl actualizado a: {data['apkUrl']}")
PYEOF

echo "🚀 3. Subiendo APK y version.json a GitHub Releases ($TAG)..."
if gh release view "$TAG" >/dev/null 2>&1; then
    gh release upload "$TAG" "$APK_FILE" "$JSON_FILE" --clobber
else
    gh release create "$TAG" "$APK_FILE" "$JSON_FILE" \
        --title "DashPilotAuto ${TAG}" \
        --notes "Base oficial limpia v1.0.0 con motores PRO de autoclick, inteligencia en ruta, temas HUD y panel Salud del Bot para Samsung."
fi

echo ""
echo "✅ ¡Release ${TAG} publicada en GitHub!"
echo "📦 Enlace directo del APK:          $DIRECT_APK_URL"
echo "🔄 Enlace fijo OTA (version.json):  $DIRECT_JSON_URL"
