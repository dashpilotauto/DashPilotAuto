#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando estado actual v3.22.26..."
git add -A
git commit -m "BACKUP v3.22.26: Snapshot before v3.22.27 clean patch" || true
git tag -f backup-v3.22.26 HEAD

log_green "[2/4] Restaurando DashPilotScreen.kt y DashPilotAdvancedSuite.kt desde backup-v3.22.16..."
git checkout backup-v3.22.16 -- \
  app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt \
  app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt

log_green "[3/4] Corrigiendo lectura de cursor en DashPilotAdvancedSuite.kt y aplicando pop-up + versión instalada en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

# 1) DashPilotAdvancedSuite.kt: corrige línea 617 y equivalentes usando nombres de columna seguros
adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
adv_lines = adv_p.read_text(encoding="utf-8").splitlines()
for idx, line in enumerate(adv_lines):
    indent = line[:len(line) - len(line.lstrip())]
    if "COLUMN_STATUS" in line and "statusIdx" in line:
        adv_lines[idx] = f'{indent}val statusIdx = cursor.getColumnIndex("status")'
    elif "COLUMN_BYTES_SO_FAR" in line and "bytesIdx" in line:
        adv_lines[idx] = f'{indent}val bytesIdx = cursor.getColumnIndex("bytes_so_far")'
    elif "COLUMN_TOTAL_SIZE_BYTES" in line and "totalIdx" in line:
        adv_lines[idx] = f'{indent}val totalIdx = cursor.getColumnIndex("total_size")'
adv_p.write_text("\n".join(adv_lines) + "\n", encoding="utf-8")

# 2) DashPilotScreen.kt: parche puntual sin romper llaves de UpdatesTabSection
sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = sp.read_text(encoding="utf-8")

if "import com.dashpilotauto.app.BuildConfig" not in stxt:
    stxt = stxt.replace(
        "import com.dashpilotauto.app.data.AppPrefs",
        "import com.dashpilotauto.app.BuildConfig\nimport com.dashpilotauto.app.data.AppPrefs",
        1
    )

# Evita smart cast en propiedad delegada capturando info local si existe
stxt = re.sub(
    r"if\s*\(\s*releaseInfo\s*!=\s*null\s*\)\s*\{",
    "val currentInfo = releaseInfo\n                if (currentInfo != null) {",
    stxt
)
stxt = re.sub(r"\breleaseInfo\.", "currentInfo.", stxt)

# Muestra versión instalada y versión encontrada al buscar actualización
stxt = stxt.replace(
    "Descarga iniciada en notificaciones. Pulsa el archivo al terminar para instalar.",
    "Descargando actualización y lanzando el instalador automáticamente..."
)

# Añade pop-up AlertDialog cuando haya versión nueva disponible y oculta botones si ya está instalada la última versión
anchor = 'Text(\n                    text = "Actualizador APK en la App",'
popup_code = """var showUpdateDialog by remember { mutableStateOf(true) }
                val latestCode = releaseInfo?.latestVersionCode ?: 0
                val hasNewUpdate = latestCode > BuildConfig.VERSION_CODE
                val activeRelease = releaseInfo
                if (hasNewUpdate && activeRelease != null && showUpdateDialog) {
                    AlertDialog(
                        onDismissRequest = { showUpdateDialog = false },
                        title = {
                            Text(
                                text = "¡Nueva actualización lista! v${activeRelease.latestVersionName}",
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp
                            )
                        },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", fontSize = 12.sp)
                                Text("Nueva versión: v${activeRelease.latestVersionName} (${activeRelease.latestVersionCode})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(activeRelease.changelog, fontSize = 12.sp)
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = {
                                    showUpdateDialog = false
                                    statusText = "Descargando v${activeRelease.latestVersionName} y lanzando instalador automáticamente..."
                                    if (activeRelease.apkUrl.isNotBlank()) {
                                        DashPilotAdvancedStore.enqueueApkDownload(context, activeRelease.apkUrl, activeRelease.latestVersionName)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) {
                                Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        },
                        dismissButton = {
                            OutlinedButton(onClick = { showUpdateDialog = false }) {
                                Text("Omitir")
                            }
                        }
                    )
                }
                """

if anchor in stxt and "showUpdateDialog" not in stxt:
    stxt = stxt.replace(anchor, popup_code + anchor, 1)

# Si no hay actualización nueva, asegura mensaje claro de última versión instalada
stxt = stxt.replace(
    'statusText = "Tienes la versión más reciente (v${info.latestVersionName})"',
    'statusText = "Ya tienes la última versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"'
)

sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando y subiendo v3.22.27 (32227) con % en verde y cartel Build succesfull..."
bash scripts/build_and_publish_release.sh "3.22.27" "32227" "Pop-up de nueva actualización con opciones Actualizar/Omitir, descarga directa y estado de última versión instalada."
