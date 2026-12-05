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

log_green "[1/4] Respaldando v3.22.4 (APK + etiqueta Git backup-v3.22.4)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.4-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.4: Snapshot before v3.22.5 FloatingOfferBubbleService brace fix" || true
git tag -f backup-v3.22.4 HEAD

log_green "[2/4] Actualizando versión a v3.22.5 (versionCode 32205)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32205", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.5{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = stxt.replace("DashPilotAuto • v3.22.4", "DashPilotAuto • v3.22.5")
    stxt = stxt.replace("Versión instalada: v3.22.4 (32204)", "Versión instalada: v3.22.5 (32205)")
    stxt = stxt.replace("if (info.latestVersionCode > 32204)", "if (info.latestVersionCode > 32205)")
    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[3/4] Reparando llaves y cierre de bloque en FloatingOfferBubbleService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

bp = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = bp.read_text(encoding="utf-8")

# Reconstruye limpiamente cualquier bloque truncado de "Copiar Todo" y balancea llaves al final del archivo
idx_copy = txt.find('text = "Copiar Todo"')
if idx_copy != -1:
    # Busca el inicio del Surface de "Copiar Todo" hacia atrás
    surf_start = txt.rfind("Surface(", 0, idx_copy)
    # Busca dónde retoma el flujo normal o la siguiente sección
    after_copy = txt[idx_copy:]
    marker_next = "// Interruptor compacto de Autoclick"
    pos_next = after_copy.find(marker_next)
    if surf_start != -1 and pos_next != -1:
        clean_copy_surface = """Surface(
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
                                    text = "Copiar Todo",
                                    color = Color(0xFF4ADE80),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }
"""
        txt = txt[:surf_start] + clean_copy_surface + after_copy[pos_next:]

# Asegura balance exacto de llaves '{}' en todo el archivo
opens = txt.count("{")
closes = txt.count("}")
if opens > closes:
    txt = txt.rstrip() + ("\n}" * (opens - closes)) + "\n"
elif closes > opens:
    excess = closes - opens
    for _ in range(excess):
        last_b = txt.rfind("}")
        if last_b != -1:
            txt = txt[:last_b] + txt[last_b + 1:]

bp.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.5 y guardando copia nombrada DashPilotAuto-v3.22.5-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.5-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.5-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FIX v3.22.5: Fix brace balance and Copy-All block in FloatingOfferBubbleService" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.5 COMPILADO"
log_green "Respaldo v3.22.4: backups/DashPilotAuto-v3.22.4-backup.apk (tag: backup-v3.22.4)"
log_green "APK v3.22.5: $NAMED_APK"
log_green "=========================================================="
