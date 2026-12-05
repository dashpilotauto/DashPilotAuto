#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Guardando respaldo de la versión actual v3.22.26..."
PREV_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.26-debug.apk"
if [ ! -f "$PREV_APK" ]; then
  PREV_APK="app/build/outputs/apk/debug/app-debug.apk"
fi
if [ -f "$PREV_APK" ]; then
  cp "$PREV_APK" "backups/DashPilotAuto-v3.22.26-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.26: Snapshot before v3.22.27 popup and latest-version state" || true
git tag -f backup-v3.22.26 HEAD

log_green "[2/4] Corrigiendo lectura de columnas en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
lines = adv_p.read_text(encoding="utf-8").splitlines()

for idx, line in enumerate(lines):
    indent = line[:len(line) - len(line.lstrip())]
    if "COLUMN_STATUS" in line and "statusIdx" in line:
        lines[idx] = f'{indent}val statusIdx = cursor.getColumnIndex("status")'
    elif "COLUMN_BYTES_SO_FAR" in line and "bytesIdx" in line:
        lines[idx] = f'{indent}val bytesIdx = cursor.getColumnIndex("bytes_so_far")'
    elif "COLUMN_TOTAL_SIZE_BYTES" in line and "totalIdx" in line:
        lines[idx] = f'{indent}val totalIdx = cursor.getColumnIndex("total_size")'

adv_p.write_text("\n".join(lines) + "\n", encoding="utf-8")
PYEOF

log_green "[3/4] Agregando ventana emergente (pop-up) de actualización y ocultando botones si ya está instalada la última versión..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = sp.read_text(encoding="utf-8")

if "import com.dashpilotauto.app.BuildConfig" not in stxt:
    stxt = stxt.replace(
        "import com.dashpilotauto.app.data.AppPrefs",
        "import com.dashpilotauto.app.BuildConfig\nimport com.dashpilotauto.app.data.AppPrefs",
        1
    )

m_start = re.search(r"@Composable\s+private\s+fun\s+UpdatesTabSection\s*\(", stxt)
if m_start:
    idx0 = m_start.start()
    brace_open = stxt.find("{", m_start.end())
    depth = 0
    end_idx = len(stxt)
    for pos in range(brace_open, len(stxt)):
        if stxt[pos] == "{":
            depth += 1
        elif stxt[pos] == "}":
            depth -= 1
            if depth == 0:
                end_idx = pos + 1
                break

    new_updates_fn = """@Composable
private fun UpdatesTabSection(
    theme: PilotUiTheme
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var manifestUrl by remember { mutableStateOf(DashPilotAdvancedStore.getUpdateManifestUrl(context)) }
    var releaseInfo by remember { mutableStateOf<com.dashpilotauto.app.util.ApkReleaseInfo?>(null) }
    var showUpdatePopup by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf("Ya tienes la última versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    }

    fun evaluateRelease(fetched: com.dashpilotauto.app.util.ApkReleaseInfo?) {
        if (fetched == null) {
            releaseInfo = null
            showUpdatePopup = false
            statusText = "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • No se pudo consultar version.json"
            return
        }
        if (fetched.latestVersionCode > BuildConfig.VERSION_CODE) {
            releaseInfo = fetched
            showUpdatePopup = true
            statusText = "Nueva actualización lista: v${fetched.latestVersionName} (${fetched.latestVersionCode}) • Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        } else {
            releaseInfo = null
            showUpdatePopup = false
            statusText = "Ya tienes la última versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        }
    }

    LaunchedEffect(Unit) {
        checking = true
        val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            DashPilotAdvancedStore.fetchLatestRelease(manifestUrl.trim())
        }
        checking = false
        evaluateRelease(fetched)
    }

    val pendingUpdate = releaseInfo
    if (showUpdatePopup && pendingUpdate != null && pendingUpdate.latestVersionCode > BuildConfig.VERSION_CODE) {
        AlertDialog(
            onDismissRequest = { showUpdatePopup = false },
            containerColor = theme.cardSurface,
            title = {
                Text(
                    text = "¡Nueva actualización disponible! v${pendingUpdate.latestVersionName}",
                    color = Color(0xFF22C55E),
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Versión instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        color = theme.secondaryText,
                        fontSize = 12.sp
                    )
                    Text(
                        text = "Nueva versión: v${pendingUpdate.latestVersionName} (${pendingUpdate.latestVersionCode})",
                        color = theme.primaryText,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = pendingUpdate.changelog,
                        color = theme.primaryText,
                        fontSize = 12.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUpdatePopup = false
                        statusText = "Descargando v${pendingUpdate.latestVersionName} y lanzando instalador automáticamente..."
                        com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(
                            context = context,
                            apkUrl = pendingUpdate.apkUrl,
                            versionName = pendingUpdate.latestVersionName,
                            onStatus = { msg -> statusText = msg }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showUpdatePopup = false },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Omitir", color = theme.primaryText)
                }
            }
        )
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Updates",
                    color = theme.primaryText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "DashPilotAuto • v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    color = theme.secondaryText,
                    fontSize = 12.sp
                )
            }
        }

        Surface(
            color = theme.cardSurface,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    text = "Actualizador APK en la App",
                    color = Color(0xFF22C55E),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = statusText,
                    color = theme.primaryText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = manifestUrl,
                    onValueChange = {
                        manifestUrl = it
                        DashPilotAdvancedStore.setUpdateManifestUrl(context, it)
                    },
                    singleLine = true,
                    label = { Text("URL de manifiesto version.json") },
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        scope.launch {
                            checking = true
                            statusText = "Buscando actualizaciones... Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                            val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                DashPilotAdvancedStore.fetchLatestRelease(manifestUrl.trim())
                            }
                            checking = false
                            evaluateRelease(fetched)
                        }
                    },
                    enabled = !checking,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (checking) "Buscando..." else "Buscar Actualización",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (pendingUpdate != null && pendingUpdate.latestVersionCode > BuildConfig.VERSION_CODE) {
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, theme.borderColor, RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(12.dp)
                        ) {
                            Text(
                                text = "Nueva versión disponible: v${pendingUpdate.latestVersionName} (${pendingUpdate.latestVersionCode}) • Instalada: v${BuildConfig.VERSION_NAME}",
                                color = Color(0xFF22C55E),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = pendingUpdate.changelog,
                                color = theme.primaryText,
                                fontSize = 12.sp
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        showUpdatePopup = false
                                        statusText = "Descargando v${pendingUpdate.latestVersionName} y lanzando instalador automáticamente..."
                                        com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(
                                            context = context,
                                            apkUrl = pendingUpdate.apkUrl,
                                            versionName = pendingUpdate.latestVersionName,
                                            onStatus = { msg -> statusText = msg }
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        showUpdatePopup = false
                                        releaseInfo = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Omitir", color = theme.primaryText)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}"""
    stxt = stxt[:idx0] + new_updates_fn + stxt[end_idx:]

sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando y subiendo v3.22.27 (32227) con % en verde y cartel Build succesfull..."
bash scripts/build_and_publish_release.sh "3.22.27" "32227" "Pop-up de nueva actualización con opciones Actualizar/Omitir y ocultamiento de botones cuando ya está instalada la última versión."
