#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando estado actual v3.22.19..."
git add -A
git commit -m "BACKUP v3.22.19: Snapshot before v3.22.20 compile fix" || true
git tag -f backup-v3.22.19 HEAD

log_green "[2/4] Limpiando duplicados y constantes de DownloadManager en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
txt = adv_p.read_text(encoding="utf-8")

# Elimina todas las ocurrencias de object DashPilotAutoUpdaterHelper para dejar una sola limpia al final
matches = list(re.finditer(r"(?m)^object DashPilotAutoUpdaterHelper\b", txt))
if matches:
    first_start = matches[0].start()
    txt = txt[:first_start].rstrip()

# Califica constantes COLUMN_* de DownloadManager en todo el archivo
txt = re.sub(r"(?<!android\.app\.DownloadManager\.)\bCOLUMN_STATUS\b", "android.app.DownloadManager.COLUMN_STATUS", txt)
txt = re.sub(r"(?<!android\.app\.DownloadManager\.)\bCOLUMN_BYTES_SO_FAR\b", "android.app.DownloadManager.COLUMN_BYTES_SO_FAR", txt)
txt = re.sub(r"(?<!android\.app\.DownloadManager\.)\bCOLUMN_TOTAL_SIZE_BYTES\b", "android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES", txt)

single_helper = """

object DashPilotAutoUpdaterHelper {
    fun installApkFile(context: android.content.Context, apkFile: java.io.File): Boolean {
        return try {
            if (!apkFile.exists() || apkFile.length() <= 0L) return false
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:${context.packageName}")
                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(settingsIntent)
                    return false
                }
            }
            val authority = "${context.packageName}.fileprovider"
            val uri: android.net.Uri = androidx.core.content.FileProvider.getUriForFile(context, authority, apkFile)
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun downloadAndInstallApk(
        context: android.content.Context,
        apkUrl: String,
        versionName: String,
        onStatus: (String) -> Unit
    ) {
        try {
            val fileName = "DashPilotAuto-v${versionName}.apk"
            val targetFile = java.io.File(
                context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS),
                fileName
            )
            if (targetFile.exists() && targetFile.length() > 100_000L) {
                onStatus("Archivo listo (100%). Abriendo instalador de v$versionName...")
                if (installApkFile(context, targetFile)) return
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
            val request = android.app.DownloadManager.Request(android.net.Uri.parse(apkUrl))
                .setTitle("DashPilotAuto v$versionName")
                .setDescription("Descargando actualización automática...")
                .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(android.net.Uri.fromFile(targetFile))
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            val downloadId = dm.enqueue(request)
            onStatus("Descargando v$versionName (0%)...")

            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            val pollRunnable = object : Runnable {
                override fun run() {
                    val q = android.app.DownloadManager.Query().setFilterById(downloadId)
                    dm.query(q)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_STATUS)
                            val bytesIdx = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_BYTES_SO_FAR)
                            val totalIdx = cursor.getColumnIndex(android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                            val soFar = if (bytesIdx >= 0) cursor.getLong(bytesIdx) else 0L
                            val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L

                            when (status) {
                                android.app.DownloadManager.STATUS_RUNNING, android.app.DownloadManager.STATUS_PENDING -> {
                                    val pct = if (total > 0L) ((soFar * 100L) / total).toInt().coerceIn(0, 99) else 0
                                    onStatus("Descargando v$versionName ($pct%)...")
                                    handler.postDelayed(this, 450L)
                                }
                                android.app.DownloadManager.STATUS_SUCCESSFUL -> {
                                    onStatus("Descarga completada (100%). Lanzando instalador...")
                                    handler.postDelayed({
                                        installApkFile(context, targetFile)
                                    }, 250L)
                                }
                                android.app.DownloadManager.STATUS_FAILED -> {
                                    onStatus("Error al descargar el APK. Verifica la URL o conexión.")
                                }
                                else -> handler.postDelayed(this, 500L)
                            }
                        }
                    }
                }
            }
            handler.postDelayed(pollRunnable, 300L)
        } catch (e: Exception) {
            onStatus("Error en actualización: ${e.message ?: "fallo desconocido"}")
        }
    }
}
"""

adv_p.write_text(txt + single_helper + "\n", encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo llamada y alcance en UpdatesTabSection dentro de DashPilotScreen.kt..."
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

# Restaura llamada sin onOpenHome en línea ~474 si fue alterada
stxt = re.sub(
    r"UpdatesTabSection\s*\(\s*theme\s*=\s*theme,\s*onOpenHome\s*=\s*\{[^}]*\}\s*\)",
    "UpdatesTabSection(theme = theme)",
    stxt
)

# Reconstruye UpdatesTabSection manteniendo compatibilidad con su llamada original y evitando smart cast en delegado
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
    var checking by remember { mutableStateOf(false) }
    var statusText by remember {
        mutableStateOf("Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
    }

    LaunchedEffect(Unit) {
        checking = true
        val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            DashPilotAdvancedStore.fetchLatestRelease(manifestUrl.trim())
        }
        checking = false
        if (fetched != null) {
            releaseInfo = fetched
            statusText = if (fetched.latestVersionCode > BuildConfig.VERSION_CODE) {
                "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Nueva disponible: v${fetched.latestVersionName} (${fetched.latestVersionCode})"
            } else {
                "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Remoto: v${fetched.latestVersionName} (${fetched.latestVersionCode})"
            }
        }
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
                            statusText = "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Buscando..."
                            val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                DashPilotAdvancedStore.fetchLatestRelease(manifestUrl.trim())
                            }
                            checking = false
                            if (fetched != null) {
                                releaseInfo = fetched
                                statusText = if (fetched.latestVersionCode > BuildConfig.VERSION_CODE) {
                                    "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Nueva disponible: v${fetched.latestVersionName} (${fetched.latestVersionCode})"
                                } else {
                                    "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Remoto: v${fetched.latestVersionName} (${fetched.latestVersionCode})"
                                }
                            } else {
                                statusText = "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Sin respuesta de version.json"
                            }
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

                val currentInfo = releaseInfo
                if (currentInfo != null) {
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
                                text = "Release v${currentInfo.latestVersionName} (${currentInfo.latestVersionCode}) • Instalada: v${BuildConfig.VERSION_NAME}",
                                color = Color(0xFF22C55E),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = currentInfo.changelog,
                                color = theme.primaryText,
                                fontSize = 12.sp
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(
                                            context = context,
                                            apkUrl = currentInfo.apkUrl,
                                            versionName = currentInfo.latestVersionName,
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
                                    onClick = { releaseInfo = null },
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

log_green "[4/4] Compilando y subiendo v3.22.20 (32220)..."
bash scripts/build_and_publish_release.sh "3.22.20" "32220" "Instalación automática directa sin notificaciones y comparación clara de versión instalada vs nueva."
