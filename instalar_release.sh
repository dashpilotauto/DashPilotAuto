#!/bin/zsh
set -e

PKG="com.dashpilotauto.app"

echo "📱 1. Verificando dispositivo Samsung por ADB..."
if ! adb get-state >/dev/null 2>&1; then
    echo "❌ No se detecta el Samsung. Conecta el cable USB y acepta la depuración."
    exit 1
fi

echo "🔨 2. Compilando APK Release firmado..."
./gradlew assembleRelease

APK_PATH=$(find app/build/outputs/apk/release -name "*.apk" | head -n 1)
if [ -z "$APK_PATH" ]; then
    echo "❌ No se encontró el APK Release compilado."
    exit 1
fi
echo "📦 APK encontrado: $APK_PATH"

echo "📲 3. Intentando actualizar conservando tus datos..."
if adb install -r -d "$APK_PATH"; then
    echo "✅ Actualizado correctamente sin perder datos."
else
    echo "⚠️ Android bloqueó la actualización (probable diferencia de firma Debug/Release)."
    echo "🧹 Desinstalando versión anterior para instalar limpio..."
    adb uninstall "$PKG" 2>/dev/null || true
    adb install "$APK_PATH"
    echo "✅ Instalación limpia completada."
fi

echo "🚀 4. Abriendo DashPilotAuto en tu Samsung..."
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
echo "✅ Listo."
