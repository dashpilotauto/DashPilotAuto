setopt NO_BANG_HIST
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Listo en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-42}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 43 ] && NEXT_CODE=43

NEW_VER="0.4.2"
TAG_NAME="v${NEW_VER}"
RELEASE_NOTES="DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE}): Mensaje emergente de actualizacion al frente dentro de la app, verificacion sin cache de version.json, descarga con progreso en tiempo real, instalacion automatica y limpieza del APK."

log_green "[1/5] Configurando versionName=${NEW_VER}, versionCode=${NEXT_CODE}, version.json y CHANGELOG.md..."
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\1${NEXT_CODE}/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\1${NEW_VER}\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${NEXT_CODE},
  "versionName": "${NEW_VER}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk",
  "releaseNotes": "${RELEASE_NOTES}"
}
JSONEOF

changelog_md="CHANGELOG.md"
entry="## ${TAG_NAME} (Build ${NEXT_CODE})\n- ${RELEASE_NOTES}\n\n"
if [ -f "$changelog_md" ]; then
  if ! grep -q "## ${TAG_NAME} (Build ${NEXT_CODE})" "$changelog_md"; then
    printf "%b%s" "$entry" "$(cat "$changelog_md")" > "$changelog_md"
  fi
else
  printf "# ChangeLog DashPilotAuto\n\n%b" "$entry" > "$changelog_md"
fi

log_green "[2/5] Actualizando AppUpdateManager.kt con mensaje emergente al frente..."
mkdir -p app/src/main/java/com/dashpilotauto/app/update
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt
package com.dashpilotauto.app.update

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class RemoteUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String
)

object AppUpdateManager {
    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
    private const val PREFS_NAME = "dashpilot_update_prefs_v042"
    private const val KEY_NOTIFIED_CODE = "notified_version_code"
    private const val KEY_ACTIVE_DOWNLOAD_ID = "active_ota_download_id"
    private const val KEY_PENDING_APK_PATH = "pending_ota_apk_path"
    private const val KEY_TARGET_VERSION_CODE = "pending_ota_version_code"
    private const val CHANNEL_ID = "dashpilot_updates_v042"
    private const val NOTIFICATION_ID = 9420

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorStarted = false

    private val _availableUpdate = MutableStateFlow<RemoteUpdateInfo?>(null)
    val availableUpdate: StateFlow<RemoteUpdateInfo?> = _availableUpdate

    private val _showPopupDialog = MutableStateFlow(false)
    val showPopupDialog: StateFlow<Boolean> = _showPopupDialog

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking

    private val _isDownloading = MutableStateFlow(false)
    val isDownloading: StateFlow<Boolean> = _isDownloading

    private val _downloadProgress = MutableStateFlow(0f)
    val downloadProgress: StateFlow<Float> = _downloadProgress

    private val _downloadDetail = MutableStateFlow("")
    val downloadDetail: StateFlow<String> = _downloadDetail

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    private val _pendingOpenUpdateTab = MutableStateFlow(false)
    val pendingOpenUpdateTab: StateFlow<Boolean> = _pendingOpenUpdateTab

    fun requestOpenUpdateTab() {
        _pendingOpenUpdateTab.value = true
    }

    fun consumeOpenUpdateTab() {
        _pendingOpenUpdateTab.value = false
    }

    fun dismissPopupDialog() {
        _showPopupDialog.value = false
    }

    fun startBackgroundMonitor(context: Context) {
        val appCtx = context.applicationContext
        cleanupDownloadedApks(appCtx)
        if (monitorStarted) return
        monitorStarted = true
        bgScope.launch {
            while (isActive) {
                checkForUpdates(appCtx, manualTrigger = false, showPopupIfFound = true)
                delay(4 * 60 * 1000L)
            }
        }
    }

    fun cleanupDownloadedApks(context: Context) {
        try {
            val (installedCode, _) = getInstalledVersion(context)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val targetCode = prefs.getInt(KEY_TARGET_VERSION_CODE, -1)
            val pendingPath = prefs.getString(KEY_PENDING_APK_PATH, null)

            if (targetCode != -1 && installedCode >= targetCode) {
                if (!pendingPath.isNullOrBlank()) {
                    val f = File(pendingPath)
                    if (f.exists()) f.delete()
                }
                prefs.edit()
                    .remove(KEY_ACTIVE_DOWNLOAD_ID)
                    .remove(KEY_PENDING_APK_PATH)
                    .remove(KEY_TARGET_VERSION_CODE)
                    .apply()
            }

            val dlDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            dlDir?.listFiles()?.forEach { file ->
                if (file.name.startsWith("DashPilotAuto-v") && file.name.endsWith(".apk")) {
                    if (installedCode >= targetCode || targetCode == -1) {
                        file.delete()
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun getInstalledVersion(context: Context): Pair<Int, String> {
        return try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode
            }
            Pair(code, pInfo.versionName ?: BuildConfig.VERSION_NAME)
        } catch (_: Exception) {
            Pair(BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME)
        }
    }

    suspend fun checkForUpdates(
        context: Context,
        manualTrigger: Boolean = false,
        showPopupIfFound: Boolean = true
    ) {
        cleanupDownloadedApks(context)
        _isChecking.value = true
        if (manualTrigger) _statusMessage.value = "Consultando nueva version en GitHub..."
        try {
            val info = withContext(Dispatchers.IO) {
                val url = URL("$VERSION_JSON_URL?bust=${System.currentTimeMillis()}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    useCaches = false
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache, no-store, must-revalidate")
                    setRequestProperty("Pragma", "no-cache")
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    val code = json.optInt("versionCode", json.optInt("version_code", 0))
                    val ver = json.optString("versionName", json.optString("version_name", ""))
                    val dl = json.optString("downloadUrl", json.optString("download_url", ""))
                    val notes = json.optString("releaseNotes", json.optString("release_notes", ""))
                    if (code > 0 && dl.isNotBlank()) RemoteUpdateInfo(code, ver, dl, notes) else null
                } else {
                    null
                }
            }

            val (installedCode, installedName) = getInstalledVersion(context)
            if (info != null && info.versionCode > installedCode) {
                _availableUpdate.value = info
                if (showPopupIfFound) {
                    _showPopupDialog.value = true
                }
                _statusMessage.value = "Nueva version disponible: v${info.versionName} (Build ${info.versionCode})"
                showSystemNotification(context, info, forceNotify = true)
            } else {
                _availableUpdate.value = null
                _showPopupDialog.value = false
                if (manualTrigger) {
                    val remoteCode = info?.versionCode ?: -1
                    _statusMessage.value = "Ya esta actualizada (Instalada: v$installedName Build $installedCode | Remota: Build $remoteCode)"
                }
            }
        } catch (e: Exception) {
            if (manualTrigger) {
                _statusMessage.value = "Error al comprobar: ${e.localizedMessage ?: "sin conexion"}"
            }
        } finally {
            _isChecking.value = false
        }
    }

    fun showSystemNotification(context: Context, info: RemoteUpdateInfo, forceNotify: Boolean = true) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!forceNotify && prefs.getInt(KEY_NOTIFIED_CODE, -1) == info.versionCode) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Actualizaciones DashPilotAuto",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Avisos de nueva version disponible"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_update_tab", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Nueva actualizacion DashPilotAuto v${info.versionName}")
            .setContentText("Build ${info.versionCode} lista. Toca para actualizar.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Nueva version v${info.versionName} (Build ${info.versionCode}). Toca para abrir Actualizacion y descargar e instalar."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
        prefs.edit().putInt(KEY_NOTIFIED_CODE, info.versionCode).apply()
    }

    fun skipUpdate(context: Context, versionCode: Int) {
        _showPopupDialog.value = false
        _statusMessage.value = "Aviso pospuesto para Build $versionCode."
    }

    fun downloadAndInstall(context: Context, info: RemoteUpdateInfo) {
        if (info.downloadUrl.isBlank()) return
        _showPopupDialog.value = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _statusMessage.value = "Activa 'Instalar aplicaciones desconocidas' para DashPilotAuto y vuelve a tocar Actualizar."
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(permIntent)
            return
        }

        cleanupDownloadedApks(context)

        _isDownloading.value = true
        _downloadProgress.value = 0.04f
        _downloadDetail.value = "Descargando v${info.versionName}..."
        _statusMessage.value = "Descargando APK v${info.versionName} (Build ${info.versionCode})..."

        val fileName = "DashPilotAuto-v${info.versionName}-b${info.versionCode}.apk"
        val destFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (destFile.exists()) destFile.delete()

        val req = DownloadManager.Request(Uri.parse(info.downloadUrl))
            .setTitle("DashPilotAuto v${info.versionName}")
            .setDescription("Descargando actualizacion...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setMimeType("application/vnd.android.package-archive")

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(req)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ACTIVE_DOWNLOAD_ID, downloadId)
            .putString(KEY_PENDING_APK_PATH, destFile.absolutePath)
            .putInt(KEY_TARGET_VERSION_CODE, info.versionCode)
            .apply()

        bgScope.launch {
            while (_isDownloading.value) {
                dm.query(DownloadManager.Query().setFilterById(downloadId))?.use { c ->
                    if (c.moveToFirst()) {
                        val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val dl = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        if (total > 0L) {
                            val frac = (dl.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            val pct = (frac * 100f).toInt()
                            _downloadProgress.value = frac
                            _downloadDetail.value = String.format(
                                Locale.US, "%d%% (%.1f / %.1f MB)",
                                pct, dl / (1024.0 * 1024.0), total / (1024.0 * 1024.0)
                            )
                        } else if (dl > 0L) {
                            _downloadDetail.value = String.format(Locale.US, "Descargando... %.1f MB", dl / (1024.0 * 1024.0))
                        }

                        if (st == DownloadManager.STATUS_SUCCESSFUL) {
                            _downloadProgress.value = 1f
                            _downloadDetail.value = "100% • Abriendo instalador..."
                            _isDownloading.value = false
                            withContext(Dispatchers.Main) {
                                installApk(context.applicationContext, destFile)
                            }
                        } else if (st == DownloadManager.STATUS_FAILED) {
                            _isDownloading.value = false
                            _statusMessage.value = "Error al descargar el APK."
                        }
                    }
                }
                delay(200L)
            }
        }
    }

    fun onDownloadCompleted(context: Context, completedId: Long) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_ACTIVE_DOWNLOAD_ID, -1L) != completedId) return
        val path = prefs.getString(KEY_PENDING_APK_PATH, null) ?: return
        val file = File(path)
        _isDownloading.value = false
        _downloadProgress.value = 1f
        _downloadDetail.value = "100% • Instalando..."
        if (file.exists()) installApk(context, file)
    }

    private fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            _statusMessage.value = "No se encontro el APK descargado."
            return
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
}

@Composable
fun UpdateAvailablePopupDialog() {
    val context = LocalContext.current
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val showPopup by AppUpdateManager.showPopupDialog.collectAsState()
    val info = update ?: return
    if (!showPopup) return

    AlertDialog(
        onDismissRequest = { AppUpdateManager.dismissPopupDialog() },
        confirmButton = {
            Button(
                onClick = { AppUpdateManager.downloadAndInstall(context, info) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759))
            ) {
                Text("Actualizar ahora", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = { AppUpdateManager.dismissPopupDialog() }) {
                Text("Despues", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
            }
        },
        title = {
            Text(
                text = "Nueva actualizacion disponible: v${info.versionName} (Build ${info.versionCode})",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Text(
                text = info.releaseNotes.ifBlank {
                    "Hay una nueva version lista para descargar e instalar automaticamente."
                },
                fontSize = 14.sp
            )
        }
    )
}

@Composable
fun NewUpdateAlertTag(onNavigateToUpdateTab: () -> Unit) {
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val info = update ?: return
    Surface(
        color = Color(0xFF34C759),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable { onNavigateToUpdateTab() }
    ) {
        Text(
            text = "NUEVA ACTUALIZACION v${info.versionName}",
            color = Color.Black,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun UpdateTabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val checking by AppUpdateManager.isChecking.collectAsState()
    val downloading by AppUpdateManager.isDownloading.collectAsState()
    val progress by AppUpdateManager.downloadProgress.collectAsState()
    val detail by AppUpdateManager.downloadDetail.collectAsState()
    val status by AppUpdateManager.statusMessage.collectAsState()
    val (installedCode, installedName) = remember { AppUpdateManager.getInstalledVersion(context) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true, showPopupIfFound = true) }
    }

    LaunchedEffect(Unit) {
        AppUpdateManager.cleanupDownloadedApks(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            AppUpdateManager.checkForUpdates(context, manualTrigger = false, showPopupIfFound = true)
        }
    }

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Actualizaciones de DashPilotAuto",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Version instalada: v$installedName (Build $installedCode)",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = subColor
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true, showPopupIfFound = true) } },
                enabled = !checking && !downloading,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF))
            ) {
                Text(
                    text = if (checking) "Buscando..." else "Buscar actualizaciones",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                }
            ) {
                Text("Notificaciones", color = titleColor, fontSize = 12.sp)
            }
        }

        status?.let {
            Text(text = it, color = Color(0xFF34C759), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }

        if (downloading || progress > 0f) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Descarga de actualizacion en tiempo real", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(10.dp),
                        color = Color(0xFF34C759)
                    )
                    Text(
                        text = detail.ifBlank { "${(progress * 100).toInt()}%" },
                        color = Color(0xFF34C759),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        update?.let { info ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nueva version v${info.versionName} (Build ${info.versionCode})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF34C759)
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(text = info.releaseNotes, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { AppUpdateManager.downloadAndInstall(context, info) },
                            enabled = !downloading,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759))
                        ) {
                            Text(
                                text = if (downloading) "Descargando..." else "Actualizar",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(onClick = { AppUpdateManager.skipUpdate(context, info.versionCode) }) {
                            Text("Omitir", color = Color.White)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
KTEOF

log_green "[3/5] Conectando UpdateAvailablePopupDialog en DashPilotScreen.kt y compilando ${TAG_NAME} (Build ${NEXT_CODE})..."
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")
    if "UpdateAvailablePopupDialog()" not in txt:
        anchor = "Ios27LeftSidebarDrawer("
        if anchor in txt:
            txt = txt.replace(anchor, "UpdateAvailablePopupDialog()\n\n    " + anchor, 1)
    screen.write_text(txt, encoding="utf-8")
PYEOF

LOG_FILE="/tmp/dashpilot_v042.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TAG_NAME}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 25 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontro app-debug.apk."
  exit 1
fi

log_green "[4/5] Subiendo cambios, CHANGELOG.md y version.json a GitHub (main)..."
git add -A
git commit -m "Release ${TAG_NAME} (Build ${NEXT_CODE}): in-app popup dialog for new updates, no-cache version check, and GitHub APK release" || true
git push origin main

log_green "[5/5] Publicando Release ${TAG_NAME} en GitHub y verificando SHA-256..."
if gh release view "$TAG_NAME" >/dev/null 2>&1; then
  gh release upload "$TAG_NAME" "$APK_PATH" --clobber
  gh release edit "$TAG_NAME" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
else
  gh release create "$TAG_NAME" "$APK_PATH" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk"
TMP_APK="/tmp/verify_${TAG_NAME}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_${TAG_NAME}_version.json -w "%{http_code}" "${JSON_URL}?t=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "version.json remoto: $(cat /tmp/verify_${TAG_NAME}_version.json)"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO: ${TAG_NAME} (Build ${NEXT_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o codigo HTTP."
  exit 1
fi
