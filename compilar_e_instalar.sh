#!/usr/bin/env zsh
set -e

echo "📱 Verificando dispositivo Samsung conectado..."
if ! adb get-state >/dev/null 2>&1; then
  echo "❌ No se detectó ningún dispositivo por ADB. Revisa el cable USB o la depuración USB."
  adb devices
  exit 1
fi

echo "🔨 Compilando DashPilotAuto (Debug)..."
./gradlew assembleDebug

APK="app/build/outputs/apk/debug/app-debug.apk"
if [[ ! -f "$APK" ]]; then
  echo "❌ No se encontró el APK en: $APK"
  exit 1
fi

echo "📲 Instalando en el Samsung..."
adb install -r -d "$APK"

echo "🚀 Abriendo DashPilotAuto..."
adb shell am start -n com.dashpilotauto.app/.MainActivity >/dev/null 2>&1 || true

echo "✅ Listo: compilado, instalado y abierto en tu Samsung."
