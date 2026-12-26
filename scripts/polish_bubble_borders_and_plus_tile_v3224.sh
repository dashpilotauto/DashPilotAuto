#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

log_green "[1/4] Respaldando v3.22.3 (APK + etiqueta Git backup-v3.22.3)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.3-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.3: Snapshot before v3.22.4 bubble borders and inert '+' tile" || true
git tag -f backup-v3.22.3 HEAD

log_green "[2/4] Actualizando versión a v3.22.4 (versionCode 32204)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32204", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.4{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[3/4] Añadiendo bordes definidos a controles de burbuja y cuadro '+' sin acción en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Enmarca los controles "Ajuste Burbuja", "Copiar Todo" y botones de la burbuja con borde y superficie clara
bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if bp.exists():
    btxt = bp.read_text(encoding="utf-8")
    old_hdr = """                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (inlineCfgOpen) "Ajuste Burbuja (Abierto)" else "Ajuste Burbuja",
                                color = theme.secondaryAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clickable { inlineCfgOpen = !inlineCfgOpen }
                            )
                            Text(
                                text = "Copiar Todo","""

    new_hdr = """                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = theme.elevatedSurface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .border(1.dp, theme.borderColor, RoundedCornerShape(8.dp))
                                    .clickable { inlineCfgOpen = !inlineCfgOpen }
                            ) {
                                Text(
                                    text = if (inlineCfgOpen) "Ajuste Burbuja (Abierto)" else "Ajuste Burbuja",
                                    color = theme.secondaryAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                            Surface(
                                color = theme.elevatedSurface,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .border(1.dp, Color(0xFF16A34A), RoundedCornerShape(8.dp))
                                    .clickable {
                                        val cust = AppPrefs.activeCustomerName.value.ifBlank { "Cliente" }
                                        val pin = DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx, state.address)
                                            .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx) }
                                        val bundleText = buildString {
                                            append("Cliente: $cust")
                                            if (pin.isNotBlank()) append(" | PIN: $pin")
                                            if (state.address.isNotBlank()) append(" | Dir: ${state.address}")
                                        }
                                        try {
                                            val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Entrega", bundleText))
                                        } catch (_: Exception) {}
                                        DashPilotVoiceCopilot.speak(bubbleCtx, "Cliente, código y dirección copiados")
                                    }
                            ) {
                                Text(
                                    text = "Copiar Todo","""

    if old_hdr in btxt:
        btxt = btxt.replace(old_hdr, new_hdr, 1)
        btxt = btxt.replace(
            """                                modifier = Modifier.clickable {
                                        val cust = AppPrefs.activeCustomerName.value.ifBlank { "Cliente" }
                                        val pin = DashPilotAdvancedStore.findGatePinForAddress(bubbleCtx, state.address)
                                            .ifBlank { DashPilotAdvancedStore.getLastDetectedPin(bubbleCtx) }
                                        val bundleText = buildString {
                                            append("Cliente: $cust")
                                            if (pin.isNotBlank()) append(" | PIN: $pin")
                                            if (state.address.isNotBlank()) append(" | Dir: ${state.address}")
                                        }
                                        try {
                                            val cm = bubbleCtx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            cm.setPrimaryClip(android.content.ClipData.newPlainText("Entrega", bundleText))
                                        } catch (_: Exception) {}
                                        DashPilotVoiceCopilot.speak(bubbleCtx, "Cliente, código y dirección copiados")
                                    }
                            )""",
            """                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }"""
        )
    bp.write_text(btxt, encoding="utf-8")

# 2. En DashPilotScreen.kt añade el cuadro con solo el ícono '+' (sin acción ni comando) al final del menú
sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = sp.read_text(encoding="utf-8")
stxt = stxt.replace("DashPilotAuto • v3.22.3", "DashPilotAuto • v3.22.4")
stxt = stxt.replace("Versión instalada: v3.22.3 (32203)", "Versión instalada: v3.22.4 (32204)")
stxt = stxt.replace("if (info.latestVersionCode > 32203)", "if (info.latestVersionCode > 32204)")

if "InertPlusOnlyCard" not in stxt and "rows.forEachIndexed" in stxt:
    plus_card_snippet = """
        // InertPlusOnlyCard: Cuadro con solo el ícono '+' sin ninguna acción ni comando
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = theme.textSecondary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
"""
    stxt = stxt.replace(
        '            rows.forEachIndexed { rowIdx, rowItems ->',
        plus_card_snippet + '\n            rows.forEachIndexed { rowIdx, rowItems ->',
        1
    )

sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.4 y guardando copia nombrada DashPilotAuto-v3.22.4-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.4-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.4-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.4: Add defined borders/surfaces to bubble controls and add inert '+' tile without action" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.4 COMPILADO"
log_green "Respaldo v3.22.3: backups/DashPilotAuto-v3.22.3-backup.apk (tag: backup-v3.22.3)"
log_green "APK v3.22.4: $NAMED_APK"
log_green "=========================================================="
