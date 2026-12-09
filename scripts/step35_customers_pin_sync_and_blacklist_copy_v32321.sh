#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 5 (Sincronización PINs Clientes -> Portones y Copia Lista Negra *)..."
git add -A
git commit -m "BACKUP before v3.23.21 customer access code sync to gates and blacklist copy" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: marcar USUARIOS con '*' rojo en el menú principal
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
for old_list in [
    'val tabsWithNewFeatures = mutableStateListOf("EVIDENCIA", "ZONA_FRIA", "DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")',
    'val tabsWithNewFeatures = mutableStateListOf("ZONA_FRIA", "DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")'
]:
    if old_list in ptxt:
        ptxt = ptxt.replace(old_list, 'val tabsWithNewFeatures = mutableStateListOf("USUARIOS", "EVIDENCIA", "ZONA_FRIA", "DIAGNOSTICO", "MENSAJES", "BURBUJA", "PORTONES", "VOZ")', 1)
prefs_path.write_text(ptxt, encoding="utf-8")

# 2. CustomersTabSection.kt: botones 'Enviar PINs a Portones *' y 'Copiar Lista Negra *'
cust_path = Path("app/src/main/java/com/dashpilotauto/app/ui/CustomersTabSection.kt")
ctxt = cust_path.read_text(encoding="utf-8")

anchor_cust = '''                  Row(
                      modifier = Modifier.fillMaxWidth(),
                      horizontalArrangement = Arrangement.SpaceBetween,
                      verticalAlignment = Alignment.CenterVertically
                  ) {
                      Text("Rechazar si está en Lista Negra", color = Color(0xFFD1D5DB), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                      Switch(
                          checked = rejectBlacklistedOn,
                          onCheckedChange = {
                              rejectBlacklistedOn = it
                              AppPrefs.setAutoRejectBlacklistEnabled(context, it)
                          },
                          colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFDC2626))
                      )
                  }'''

extra_cust = anchor_cust + '''

                  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                      OutlinedButton(
                          onClick = {
                              var synced = 0
                              customers.forEach { p ->
                                  if (p.customerAddress.isNotBlank() && p.accessCode.isNotBlank()) {
                                      com.dashpilotauto.app.util.DashPilotAdvancedStore.saveGatePinForAddress(
                                          context,
                                          p.customerAddress,
                                          p.accessCode
                                      )
                                      synced++
                                  }
                              }
                              android.widget.Toast.makeText(
                                  context,
                                  "$synced códigos sincronizados con Portones",
                                  android.widget.Toast.LENGTH_SHORT
                              ).show()
                          },
                          modifier = Modifier.weight(1f)
                      ) {
                          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                              Text("Enviar PINs a Portones", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                              Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp)
                          }
                      }

                      OutlinedButton(
                          onClick = {
                              val bl = customers.filter { it.blacklisted }
                              if (bl.isEmpty()) {
                                  android.widget.Toast.makeText(context, "No hay clientes en Lista Negra", android.widget.Toast.LENGTH_SHORT).show()
                              } else {
                                  val summary = bl.joinToString("\\n") { "${it.customerName} • ${it.customerAddress}" }
                                  copyToClipboard(context, "Lista Negra DashPilot", summary)
                                  android.widget.Toast.makeText(context, "${bl.size} registros de Lista Negra copiados", android.widget.Toast.LENGTH_SHORT).show()
                              }
                          },
                          modifier = Modifier.weight(1f)
                      ) {
                          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                              Text("Copiar Lista Negra", color = Color(0xFFF87171), fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                              Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 12.sp)
                          }
                      }
                  }'''

if "Enviar PINs a Portones" not in ctxt and anchor_cust in ctxt:
    ctxt = ctxt.replace(anchor_cust, extra_cust, 1)
    cust_path.write_text(ctxt, encoding="utf-8")
    print("OK: Controles con '*' rojo añadidos en CustomersTabSection.kt.")
else:
    print("AVISO: Bloque de CustomersTabSection.kt ya existente o no coincidente.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32321_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.21 (32321)..."
bash scripts/build_and_publish_release.sh "3.23.21" "32321" "Fase 5: Sincronización de códigos de acceso de Usuarios hacia Portones y copia rápida de Lista Negra (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.21 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
