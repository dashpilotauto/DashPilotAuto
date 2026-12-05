#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando estado v3.22.18 antes de limpiar..."
git add -A
git commit -m "BACKUP v3.22.18: Snapshot before v3.22.19 clean UpdatesTabSection rebuild" || true
git tag -f backup-v3.22.18 HEAD

log_green "[2/4] Restaurando DashPilotScreen.kt y DashPilotAdvancedSuite.kt desde backup-v3.22.16..."
git checkout backup-v3.22.16 -- \
  app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt \
  app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt

log_green "[3/4] Añadiendo DashPilotAutoUpdaterHelper limpio y actualizando UpdatesTabSection..."
python3 - <<'PYEOF'
import re
from pathlib import Path

# 1) DashPilotAdvancedSuite.kt
adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
atxt = adv_p.read_text(encoding="utf-8")

for imp in [
    "import android.app.DownloadManager",
    "import android.content.Intent",
    "import android.net.Uri",
    "import android.os.Environment",
    "import android.os.Handler",
    "import android.os.Looper",
    "import androidx.core.content.FileProvider",
    "import java.io.File"
]:
    if imp not in atxt:
        atxt = atxt.replace("package com.dashpilotauto.app.util\n", f"package com.dashpilotauto.app.util\n\n{imp}\n", 1)

helper_code = """
object DashPilotAutoUpdaterHelper {
    fun installApkFile(context: android.content.Context, apkFile: File): Boolean {
        return try {
            if (!apkFile.exists() || apkFile.length() <= 0L) return false
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(settingsIntent)
                    return false
                }
            }
            val authority = "${context.packageName}.fileprovider"
            val uri: Uri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
            val targetFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            if (targetFile.exists() && targetFile.length() > 100_000L) {
                onStatus("Archivo listo (100%). Abriendo instalador de v$versionName...")
                if (installApkFile(context, targetFile)) return
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("DashPilotAuto v$versionName")
                .setDescription("Descargando actualización automática...")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(targetFile))
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            val downloadId = dm.enqueue(request)
            onStatus("Descargando v$versionName (0%)...")

            val handler = Handler(Looper.getMainLooper())
            val pollRunnable = object : Runnable {
                override fun run() {
                    val q = DownloadManager.Query().setFilterById(downloadId)
                    dm.query(q)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            val bytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_SO_FAR)
                            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                            val soFar = if (bytesIdx >= 0) cursor.getLong(bytesIdx) else 0L
                            val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L

                            when (status) {
                                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING -> {
                                    val pct = if (total > 0L) ((soFar * 100L) / total).toInt().coerceIn(0, 99) else 0
                                    onStatus("Descargando v$versionName ($pct%)...")
                                    handler.postDelayed(this, 450L)
                                }
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    onStatus("Descarga completada (100%). Lanzando instalador...")
                                    handler.postDelayed({
                                        installApkFile(context, targetFile)
                                    }, 250L)
                                }
                                DownloadManager.STATUS_FAILED -> {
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
atxt = atxt + "\n" + helper_code + "\n"
adv_p.write_text(atxt, encoding="utf-8")

# 2) DashPilotScreen.kt: reemplaza únicamente la función UpdatesTabSection completa de forma limpia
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
    theme: PilotUiTheme,
    onOpenHome: () -> Unit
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(14.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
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
                Button(
                    onClick = onOpenHome,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = "Casa", tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Casa", color = Color.White, fontWeight = FontWeight.Bold)
                }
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
                            statusText = "Consultando v${BuildConfig.VERSION_NAME} vs servidor..."
                            val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                DashPilotAdvancedStore.fetchLatestRelease(manifestUrl.trim())
                            }
                            checking = false
                            if (fetched != null) {
                                releaseInfo = fetched
                                statusText = if (fetched.latestVersionCode > BuildConfig.VERSION_CODE) {
                                    "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Nueva: v${fetched.latestVersionName} (${fetched.latestVersionCode})"
                                } else {
                                    "Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Remoto: v${fetched.latestVersionName} (${fetched.latestVersionCode})"
                                }
                            } else {
                                statusText = "No se pudo leer version.json desde GitHub."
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

                val info = releaseInfo
                if (info != null) {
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
                                text = "Release v${info.latestVersionName} (${info.latestVersionCode})",
                                color = Color(0xFF22C55E),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = info.changelog,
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
                                            apkUrl = info.apkUrl,
                                            versionName = info.latestVersionName,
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

log_green "[4/4] Compilando y publicando v3.22.19 (32219) con % en verde y cartel Build succesfull..."
bash scripts/build_and_publish_release.sh "3.22.19" "32219" "Descarga directa con lanzamiento automático del instalador y lectura real de versión instalada vs remota."
