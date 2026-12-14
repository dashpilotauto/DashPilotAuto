#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
cd /Users/angelinacastro/AndroidStudioProjects/DashPilotAuto

echo "=== 1. VERSION EN BUILD.GRADLE.KTS Y VERSION.JSON ==="
grep -E "versionCode|versionName|\"version\"" app/build.gradle.kts version.json 2>/dev/null || true

echo "=== 2. DONDE SE LLAMA UnTimeCircleTenMinBubble EN FloatingOfferBubbleService.kt ==="
grep -rn "UnTimeCircleTenMinBubble" app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt || true

echo "=== 3. VER BLOQUE DE BURBUJA COLAPSADA EN CompactActionBubbleOverlay ==="
nl -ba app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt | sed -n '485,540p'

echo "=== 4. QUE SERVICIO DE BURBUJA ARRANCA MAINACTIVITY ==="
grep -rn -C 4 "BubbleService" app/src/main/java/com/dashpilotauto/app/MainActivity.kt || true

echo "=== 5. ESTADO DE ADB Y VERSION INSTALADA EN DISPOSITIVOS ==="
if command -v adb >/dev/null 2>&1; then
    adb devices -l
    for dev in $(adb devices | awk 'NR>1 && $2=="device" {print $1}'); do
        echo "--- Dispositivo: $dev ---"
        adb -s "$dev" shell dumpsys package com.dashpilotauto.app | grep -E "versionCode|versionName|firstInstallTime|lastUpdateTime" | head -n 10 || true
        adb -s "$dev" shell ps -A | grep -iE "dashpilot|bubble" || true
    done
fi
