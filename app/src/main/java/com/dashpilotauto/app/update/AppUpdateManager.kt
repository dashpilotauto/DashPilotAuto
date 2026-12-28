package com.dashpilotauto.app.update
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState

import android.Manifest
import android.app.DownloadManager
import android.app.Notification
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
    private const val KEY_LAUNCHED_DOWNLOAD_ID = "launched_ota_download_id"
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
                val pollMs = if (com.dashpilotauto.app.ui.isBatteryOptimizationUnrestricted(appCtx)) 45_000L else 90_000L
                delay(pollMs)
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
                    .remove(KEY_LAUNCHED_DOWNLOAD_ID)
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
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        if (com.dashpilotauto.app.billing.CoreNotificationRouter.deliver(context, "updates", NOTIFICATION_ID, notif, urgent = true))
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
        val activeId = prefs.getLong(KEY_ACTIVE_DOWNLOAD_ID, -1L)
        val launchedId = prefs.getLong(KEY_LAUNCHED_DOWNLOAD_ID, -1L)
        if (completedId == launchedId || (activeId != -1L && activeId != completedId)) return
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
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val activeId = prefs.getLong(KEY_ACTIVE_DOWNLOAD_ID, -1L)
        val lastLaunched = prefs.getLong(KEY_LAUNCHED_DOWNLOAD_ID, -1L)
        if (activeId != -1L && activeId == lastLaunched) {
            return
        }
        if (activeId != -1L) {
            prefs.edit().putLong(KEY_LAUNCHED_DOWNLOAD_ID, activeId).remove(KEY_ACTIVE_DOWNLOAD_ID).apply()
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
                Text("Despues", color = Color(0xFF2563EB), fontWeight = FontWeight.Bold)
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
        shape = RoundedCornerShape(16.dp),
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

        val otaCtx = LocalContext.current
        val otaUi by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
        androidx.compose.runtime.LaunchedEffect(Unit) {
            com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.syncInstalledInfo(otaCtx)
        }
        androidx.compose.material3.Surface(
            color = androidx.compose.ui.graphics.Color(0xFF0F172A),
            border = BorderStroke(1.3.dp, androidx.compose.ui.graphics.Color(0xFF0284C7)),
            shape = RoundedCornerShape(14.dp),
            modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) {
            androidx.compose.foundation.layout.Column(
                modifier = androidx.compose.ui.Modifier.padding(14.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Text(
                    text = "🚀 GitHub Releases OTA (Oficial)",
                    color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                    fontSize = 14.5.sp
                )
                androidx.compose.material3.Text(
                    text = "Instalada: v${otaUi.installedVersionName} (${otaUi.installedVersionCode})" +
                        if (otaUi.remoteVersionCode > 0) "  •  Remota: v${otaUi.remoteVersionName} (${otaUi.remoteVersionCode})" else "",
                    color = androidx.compose.ui.graphics.Color(0xFFE2E8F0),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 12.sp
                )
                if (otaUi.isDownloading) {
                    LinearProgressIndicator(
                        progress = { otaUi.progress },
                        color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                        trackColor = androidx.compose.ui.graphics.Color(0xFF1E293B),
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                    )
                }
                if (otaUi.statusMessage.isNotBlank()) {
                    androidx.compose.material3.Text(
                        text = otaUi.statusMessage,
                        color = androidx.compose.ui.graphics.Color(0xFF7DD3FC),
                        fontSize = 11.5.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold
                    )
                }
                if (otaUi.errorMessage.isNotBlank()) {
                    androidx.compose.material3.Text(
                        text = otaUi.errorMessage,
                        color = androidx.compose.ui.graphics.Color(0xFFF87171),
                        fontSize = 11.5.sp,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                    )
                }
                if (otaUi.downloadCompleted) {
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.installDownloadedApk(otaCtx) },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = androidx.compose.ui.graphics.Color(0xFF16A34A)
                        ),
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Text(
                            text = "📲 Instalar nueva actualización",
                            color = androidx.compose.ui.graphics.Color.White,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                            fontSize = 13.sp
                        )
                    }
                } else if (otaUi.updateAvailable != null) {
                    androidx.compose.material3.Button(
                        enabled = !otaUi.isDownloading,
                        onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.downloadUpdate(otaCtx) },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = androidx.compose.ui.graphics.Color(0xFF0284C7)
                        ),
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                    ) {
                        androidx.compose.material3.Text(
                            text = if (otaUi.isDownloading) "Descargando ${(otaUi.progress * 100).toInt()}%..." else "⬇️ Descargar v${otaUi.updateAvailable!!.versionName}",
                            color = androidx.compose.ui.graphics.Color.White,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            fontSize = 12.5.sp
                        )
                    }
                }
                androidx.compose.material3.Button(
                    enabled = !otaUi.isChecking && !otaUi.isDownloading,
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkManually(otaCtx) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF1E293B)
                    ),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text(
                        text = if (otaUi.isChecking) "Buscando..." else "🔄 Buscar actualizaciones OTA",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }
            }
        }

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
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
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
                shape = RoundedCornerShape(16.dp),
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
                shape = RoundedCornerShape(16.dp),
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