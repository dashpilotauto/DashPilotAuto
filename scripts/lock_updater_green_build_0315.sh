set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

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

printf "${G}1/4 Configurando versionCode=39 y versionName=0.3.15 + version.json...${R}\n"
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\139/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.15\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 39,
  "versionName": "0.3.15",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.15/app-debug.apk",
  "releaseNotes": "v0.3.15 (Build 39): Módulo de actualización blindado, notificación garantizada en barra superior, descarga en tiempo real, instalación automática y borrado automático del APK tras actualizar."
}
JSONEOF

printf "${G}2/4 Blindando AppUpdateManager.kt y UpdateDownloadReceiver.kt...${R}\n"
mkdir -p app/src/main/java/com/dashpilotauto/app/update

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/update/UpdateDownloadReceiver.kt
package com.dashpilotauto.app.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            DownloadManager.ACTION_DOWNLOAD_COMPLETE -> {
                val completedId = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (completedId != -1L) {
                    AppUpdateManager.onDownloadCompleted(context.applicationContext, completedId)
                }
            }
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED -> {
                AppUpdateManager.cleanupDownloadedApks(context.applicationContext)
                AppUpdateManager.startBackgroundMonitor(context.applicationContext)
            }
        }
    }
}
KTEOF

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
    private const val PREFS_NAME = "dashpilot_update_prefs_v4"
    private const val KEY_NOTIFIED_CODE = "notified_version_code"
    private const val KEY_ACTIVE_DOWNLOAD_ID = "active_ota_download_id"
    private const val KEY_PENDING_APK_PATH = "pending_ota_apk_path"
    private const val KEY_TARGET_VERSION_CODE = "pending_ota_version_code"
    private const val CHANNEL_ID = "dashpilot_updates_channel_v4"
    private const val NOTIFICATION_ID = 9050

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorStarted = false

    private val _availableUpdate = MutableStateFlow<RemoteUpdateInfo?>(null)
    val availableUpdate: StateFlow<RemoteUpdateInfo?> = _availableUpdate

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

    fun startBackgroundMonitor(context: Context) {
        val appCtx = context.applicationContext
        cleanupDownloadedApks(appCtx)
        if (monitorStarted) return
        monitorStarted = true
        bgScope.launch {
            while (isActive) {
                checkForUpdates(appCtx, manualTrigger = false)
                delay(5 * 60 * 1000L)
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
            Pair(code, pInfo.versionName ?: "0.0.0")
        } catch (_: Exception) {
            Pair(1, "0.0.0")
        }
    }

    suspend fun checkForUpdates(context: Context, manualTrigger: Boolean = false) {
        cleanupDownloadedApks(context)
        _isChecking.value = true
        if (manualTrigger) _statusMessage.value = "Consultando versión en GitHub..."
        try {
            val info = withContext(Dispatchers.IO) {
                val url = URL("$VERSION_JSON_URL?nocache=${System.currentTimeMillis()}")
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
                    val code = json.optInt("versionCode", 0)
                    val ver = json.optString("versionName", "")
                    val dl = json.optString("downloadUrl", "")
                    val notes = json.optString("releaseNotes", "")
                    if (code > 0 && dl.isNotBlank()) {
                        RemoteUpdateInfo(code, ver, dl, notes)
                    } else {
                        null
                    }
                } else {
                    null
                }
            }

            val (installedCode, installedName) = getInstalledVersion(context)
            if (info != null && info.versionCode > installedCode) {
                _availableUpdate.value = info
                _statusMessage.value = "Nueva versión disponible: v${info.versionName} (Build ${info.versionCode}) vs instalada Build $installedCode"
                showSystemNotification(context, info, forceNotify = true)
            } else {
                _availableUpdate.value = null
                if (manualTrigger) {
                    val remoteCode = info?.versionCode ?: -1
                    _statusMessage.value = "Ya está actualizada (Instalada: v$installedName Build $installedCode | Remota: Build $remoteCode)"
                }
            }
        } catch (e: Exception) {
            if (manualTrigger) {
                _statusMessage.value = "Error al comprobar: ${e.localizedMessage ?: "sin conexión"}"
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
                description = "Avisos de actualización de DashPilotAuto"
                enableVibration(true)
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            _statusMessage.value = "Falta permiso de Notificaciones. Pulsa 'Notificaciones' o acéptalo en pantalla."
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("open_update_tab", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Nueva actualización DashPilotAuto v${info.versionName}")
            .setContentText("Build ${info.versionCode} lista. Toca para abrir Actualización e instalar.")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "Nueva versión v${info.versionName} (Build ${info.versionCode}). Toca aquí para abrir la pestaña Actualización y descargar e instalar."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        prefs.edit().putInt(KEY_NOTIFIED_CODE, info.versionCode).apply()
    }

    fun skipUpdate(context: Context, versionCode: Int) {
        _availableUpdate.value = null
        _statusMessage.value = "Aviso ocultado temporalmente (Build $versionCode)."
    }

    fun downloadAndInstall(context: Context, info: RemoteUpdateInfo) {
        if (info.downloadUrl.isBlank()) return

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
        _downloadDetail.value = "Iniciando descarga de v${info.versionName}..."
        _statusMessage.value = "Descargando v${info.versionName} (Build ${info.versionCode})..."

        val fileName = "DashPilotAuto-v${info.versionName}-b${info.versionCode}.apk"
        val destFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (destFile.exists()) destFile.delete()

        val request = DownloadManager.Request(Uri.parse(info.downloadUrl))
            .setTitle("DashPilotAuto v${info.versionName}")
            .setDescription("Descargando actualización...")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            .setMimeType("application/vnd.android.package-archive")

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val downloadId = dm.enqueue(request)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_ACTIVE_DOWNLOAD_ID, downloadId)
            .putString(KEY_PENDING_APK_PATH, destFile.absolutePath)
            .putInt(KEY_TARGET_VERSION_CODE, info.versionCode)
            .apply()

        bgScope.launch {
            while (_isDownloading.value) {
                val q = DownloadManager.Query().setFilterById(downloadId)
                dm.query(q)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        if (total > 0L) {
                            val frac = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            val pct = (frac * 100f).toInt()
                            val dlMb = downloaded / (1024.0 * 1024.0)
                            val totMb = total / (1024.0 * 1024.0)
                            _downloadProgress.value = frac
                            _downloadDetail.value = String.format(Locale.US, "%d%% (%.1f / %.1f MB)", pct, dlMb, totMb)
                        } else if (downloaded > 0L) {
                            val dlMb = downloaded / (1024.0 * 1024.0)
                            _downloadDetail.value = String.format(Locale.US, "Descargando... %.1f MB", dlMb)
                        }

                        if (status == DownloadManager.STATUS_SUCCESSFUL) {
                            _downloadProgress.value = 1f
                            _downloadDetail.value = "100% • Abriendo instalador..."
                            _isDownloading.value = false
                            withContext(Dispatchers.Main) {
                                installApk(context.applicationContext, destFile)
                            }
                        } else if (status == DownloadManager.STATUS_FAILED) {
                            _isDownloading.value = false
                            _statusMessage.value = "Falló la descarga del APK."
                        }
                    }
                }
                delay(200L)
            }
        }
    }

    fun onDownloadCompleted(context: Context, completedId: Long) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expectedId = prefs.getLong(KEY_ACTIVE_DOWNLOAD_ID, -1L)
        if (expectedId != completedId) return

        val path = prefs.getString(KEY_PENDING_APK_PATH, null) ?: return
        val file = File(path)
        _isDownloading.value = false
        _downloadProgress.value = 1f
        _downloadDetail.value = "100% • Instalando..."
        if (file.exists()) {
            installApk(context, file)
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        if (!apkFile.exists()) {
            _statusMessage.value = "No se encontró el APK descargado."
            return
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }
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
            text = "NUEVA ACTUALIZACIÓN v${info.versionName}",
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
        if (granted) {
            scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true) }
        }
    }

    LaunchedEffect(Unit) {
        AppUpdateManager.cleanupDownloadedApks(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            AppUpdateManager.checkForUpdates(context, manualTrigger = false)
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
            text = "Versión instalada: v$installedName (Build $installedCode)",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = subColor
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true) } },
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
            Text(
                text = it,
                color = Color(0xFF34C759),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }

        if (downloading || progress > 0f) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Descarga de actualización en tiempo real",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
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
                        text = "Nueva versión v${info.versionName} (Build ${info.versionCode})",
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
                        OutlinedButton(
                            onClick = { AppUpdateManager.skipUpdate(context, info.versionCode) }
                        ) {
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

printf "${G}3/4 Compilando APK v0.3.15 (Build 39) con barra y progreso en verde...${R}\n"
LOG_FILE="/tmp/dashpilot_v0315_green.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Iniciando compilacion..."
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
  grep -E "^> Task |BUILD SUCCESSFUL" "$LOG_FILE" | awk -v g="$G" -v r="$R" '{print g $0 r}'
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n${G}Ultimas lineas del log:${R}\n"
  tail -n 35 "$LOG_FILE"
  exit 1
fi

printf "${G}4/4 Subiendo a GitHub, publicando Release v0.3.15 y verificando...${R}\n"
git add -A
git commit -m "Release v0.3.15 (Build 39): lock down AppUpdateManager & UpdateDownloadReceiver with green terminal build output" || true
git push origin main

if gh release view "v0.3.15" >/dev/null 2>&1; then
  gh release upload "v0.3.15" "app/build/outputs/apk/debug/app-debug.apk" --clobber
else
  gh release create "v0.3.15" "app/build/outputs/apk/debug/app-debug.apk" \
    --title "DashPilotAuto v0.3.15 (Build 39)" \
    --notes "v0.3.15 (Build 39): Módulo de actualización blindado, notificación garantizada en barra superior, descarga en tiempo real, instalación automática y borrado automático del APK tras actualizar."
fi

sleep 3
bash scripts/verify_release.sh "v0.3.15" | awk -v g="$G" -v r="$R" '{print g $0 r}'
