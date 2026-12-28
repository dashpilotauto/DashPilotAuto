package com.dashpilotauto.app.engine

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

data class OtaReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val apkUrl: String,
    val sha256: String,
    val forceUpdate: Boolean,
    val changelog: List<String>
)

data class OtaUiState(
    val installedVersionName: String = "2.0.0",
    val installedVersionCode: Int = 32600,
    val remoteVersionName: String = "",
    val remoteVersionCode: Int = 0,
    val updateAvailable: OtaReleaseInfo? = null,
    val showModal: Boolean = false,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadCompleted: Boolean = false,
    val downloadedApkPath: String? = null,
    val progress: Float = 0f,
    val downloadedMb: Float = 0f,
    val totalMb: Float = 0f,
    val statusMessage: String = "",
    val errorMessage: String = ""
)

object OtaAutoUpdaterEngine {
    const val VERSION_JSON_URL = "https://github.com/dashpilotauto/DashPilotAuto/releases/latest/download/version.json"
    private const val CHANNEL_ID = "dashpilot_ota_updates"
    private const val NOTIF_ID = 9042
    private const val ALARM_REQ_CODE = 9043

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(OtaUiState())
    val state: StateFlow<OtaUiState> = _state.asStateFlow()
    @Volatile private var checkedOnLaunch = false

    fun syncInstalledInfo(context: Context) {
        val (vName, vCode) = getInstalledVersion(context.applicationContext)
        _state.value = _state.value.copy(
            installedVersionName = vName,
            installedVersionCode = vCode
        )
    }

    fun checkForUpdatesOnLaunch(context: Context) {
        val appCtx = context.applicationContext
        syncInstalledInfo(appCtx)
        scheduleBackgroundChecks(appCtx)
        if (checkedOnLaunch) return
        checkedOnLaunch = true
        performCheck(appCtx, manual = false, fromBackground = false)
    }

    fun checkManually(context: Context) {
        val appCtx = context.applicationContext
        syncInstalledInfo(appCtx)
        performCheck(appCtx, manual = true, fromBackground = false)
    }

    fun checkInBackground(context: Context, onDone: (() -> Unit)? = null) {
        val appCtx = context.applicationContext
        syncInstalledInfo(appCtx)
        performCheck(appCtx, manual = false, fromBackground = true, onDone = onDone)
    }

    fun scheduleBackgroundChecks(context: Context) {
        runCatching {
            val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, OtaBackgroundCheckReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                ALARM_REQ_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val intervalMs = 4L * 60L * 60L * 1000L // cada 4 horas
            am.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + intervalMs,
                intervalMs,
                pi
            )
        }
    }

    private fun openWithRedirects(rawUrl: String, acceptHeader: String): HttpURLConnection {
        var currentUrl = rawUrl
        repeat(6) {
            require(URL(currentUrl).protocol == "https") { "OTA requiere HTTPS" }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DashPilotAuto-OTA/2.0")
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Cache-Control", "no-cache")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) error("Redirección vacía (HTTP $code)")
                currentUrl = URL(URL(currentUrl), next).toString()
            } else {
                return conn
            }
        }
        error("Demasiadas redirecciones al conectar con el servidor")
    }

    private fun performCheck(appCtx: Context, manual: Boolean, fromBackground: Boolean, onDone: (() -> Unit)? = null) {
        if (_state.value.isChecking || _state.value.isDownloading) { onDone?.invoke(); return }
        _state.value = _state.value.copy(
            isChecking = true,
            errorMessage = "",
            statusMessage = if (manual) "Buscando actualizaciones..." else _state.value.statusMessage
        )

        scope.launch {
            val (curName, curCode) = getInstalledVersion(appCtx)
            runCatching {
                val conn = openWithRedirects(VERSION_JSON_URL, "application/json")
                if (conn.responseCode != 200) {
                    val code = conn.responseCode
                    conn.disconnect()
                    error("Error del servidor (HTTP $code)")
                }
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()

                val json = JSONObject(raw)
                val remoteCode = json.optInt("versionCode", 0)
                val remoteName = json.optString("versionName", remoteCode.toString())
                val apkUrl = json.optString("apkUrl", "").trim()

                val notesArr = json.optJSONArray("changelog")
                val notes = mutableListOf<String>()
                if (notesArr != null) {
                    for (i in 0 until notesArr.length()) {
                        notes.add(notesArr.optString(i))
                    }
                }

                if (remoteCode > curCode && apkUrl.startsWith("http")) {
                    val info = OtaReleaseInfo(
                        versionCode = remoteCode,
                        versionName = remoteName,
                        title = json.optString("title", "Nueva actualización v$remoteName"),
                        apkUrl = apkUrl,
                        sha256 = json.optString("sha256", "").trim().lowercase(Locale.US),
                        forceUpdate = json.optBoolean("forceUpdate", false),
                        changelog = notes
                    )
                    _state.value = _state.value.copy(
                        installedVersionName = curName,
                        installedVersionCode = curCode,
                        remoteVersionName = remoteName,
                        remoteVersionCode = remoteCode,
                        updateAvailable = info,
                        showModal = true,
                        isChecking = false,
                        downloadCompleted = false,
                        downloadedApkPath = null,
                        progress = 0f,
                        statusMessage = "Versión v$remoteName lista para descargar",
                        errorMessage = ""
                    )
                    showUpdateNotification(appCtx, info)
                } else {
                    _state.value = _state.value.copy(
                        installedVersionName = curName,
                        installedVersionCode = curCode,
                        remoteVersionName = remoteName,
                        remoteVersionCode = remoteCode,
                        updateAvailable = null,
                        showModal = false,
                        isChecking = false,
                        statusMessage = "Tu aplicación está al día",
                        errorMessage = ""
                    )
                    if (manual && !fromBackground) {
                        mainHandler.post {
                            Toast.makeText(appCtx, "✅ Ya tienes la última versión (v$curName).", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "sin conexión"
                _state.value = _state.value.copy(
                    isChecking = false,
                    statusMessage = "",
                    errorMessage = if (fromBackground) "" else "No se pudo comprobar: $msg"
                )
            }
            onDone?.invoke()
            onDone?.invoke()
        }
    }

    private fun showUpdateNotification(context: Context, info: OtaReleaseInfo) {
        runCatching {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Actualizaciones de DashPilotAuto",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Avisos cuando hay una nueva versión disponible"
                }
                nm.createNotificationChannel(channel)
            }

            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("open_ota_update", true)
            } ?: return

            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIF_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("🚀 Nueva actualización v${info.versionName}")
                .setContentText("Toca aquí para abrir DashPilotAuto y actualizar ahora.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            com.dashpilotauto.app.billing.CoreNotificationRouter.deliver(context, "updates", NOTIF_ID, notif, urgent = true)
        }
    }

    fun dismissModal() {
        val info = _state.value.updateAvailable
        if (info?.forceUpdate == true || _state.value.isDownloading) return
        _state.value = _state.value.copy(showModal = false)
    }

    fun downloadUpdate(context: Context) {
        val info = _state.value.updateAvailable ?: return
        if (_state.value.isDownloading) return
        val appCtx = context.applicationContext

        _state.value = _state.value.copy(
            isDownloading = true,
            downloadCompleted = false,
            downloadedApkPath = null,
            progress = 0f,
            downloadedMb = 0f,
            totalMb = 0f,
            errorMessage = "",
            statusMessage = "Preparando descarga segura..."
        )

        scope.launch {
            runCatching {
                val dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appCtx.cacheDir
                require(info.versionName.matches(Regex("[0-9]+(\\.[0-9]+){2}"))) { "Versión OTA inválida" }
                val outFile = File(dir, "DashPilotAuto-v${info.versionName}.apk")
                if (outFile.exists()) outFile.delete()

                val conn = openWithRedirects(info.apkUrl, "application/vnd.android.package-archive, application/octet-stream, */*")
                if (conn.responseCode !in 200..299) {
                    val code = conn.responseCode
                    conn.disconnect()
                    error("Error HTTP $code al descargar")
                }

                val totalBytes = conn.contentLengthLong
                val totalMbVal = totalBytes.coerceAtLeast(0L) / (1024f * 1024f)
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastEmit = 0L

                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buf = ByteArray(16384)
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read

                            require(downloaded <= 250L * 1024L * 1024L) { "APK demasiado grande" }

                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 180L || (totalBytes > 0 && downloaded >= totalBytes)) {
                                lastEmit = now
                                val pct = if (totalBytes > 0) (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
                                val dlMb = downloaded / (1024f * 1024f)
                                _state.value = _state.value.copy(
                                    progress = pct,
                                    downloadedMb = dlMb,
                                    totalMb = totalMbVal,
                                    statusMessage = "Descargando v${info.versionName} • ${String.format(Locale.US, "%.1f", dlMb)} / ${String.format(Locale.US, "%.1f", totalMbVal)} MB"
                                )
                            }
                        }
                        output.flush()
                        output.fd.sync()
                    }
                }
                conn.disconnect()

                require(totalBytes <= 0 || totalBytes == downloaded) { "Descarga incompleta" }
                _state.value = _state.value.copy(statusMessage = "Verificando integridad del paquete...")
                if (info.sha256.isNotBlank()) {
                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualSha.equals(info.sha256, ignoreCase = true)) {
                        outFile.delete()
                        error("El archivo descargado no coincide con la firma de seguridad.")
                    }
                }

                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadCompleted = true,
                    downloadedApkPath = outFile.absolutePath,
                    progress = 1f,
                    statusMessage = "✅ Descarga verificada. Lista para instalar.",
                    errorMessage = ""
                )

                mainHandler.post {
                    installDownloadedApk(appCtx)
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Error de red"
                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadCompleted = false,
                    statusMessage = "",
                    errorMessage = "No se pudo completar la descarga: $msg"
                )
            }
        }
    }

    fun onInstallResult(success: Boolean, message: String) {
        if (success) {
            _state.value = _state.value.copy(statusMessage = message, errorMessage = "")
        } else {
            _state.value = _state.value.copy(statusMessage = "", errorMessage = message)
        }
    }

    fun installDownloadedApk(context: Context) {
        val appCtx = context.applicationContext
        val path = _state.value.downloadedApkPath
        if (path.isNullOrBlank()) {
            _state.value = _state.value.copy(
                downloadCompleted = false,
                errorMessage = "No hay ningún APK descargado. Pulsa Actualizar primero."
            )
            return
        }

        val apkFile = File(path)
        if (!apkFile.exists() || apkFile.length() == 0L) {
            _state.value = _state.value.copy(
                downloadCompleted = false,
                errorMessage = "El archivo APK no se encontró o está vacío. Descárgalo de nuevo."
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appCtx.packageManager.canRequestPackageInstalls()) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${appCtx.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            _state.value = _state.value.copy(
                statusMessage = "Activa 'Permitir desde esta fuente' y vuelve a tocar Instalar."
            )
            mainHandler.post {
                Toast.makeText(appCtx, "Activa 'Permitir desde esta fuente' para instalar.", Toast.LENGTH_LONG).show()
            }
            return
        }

        _state.value = _state.value.copy(
            statusMessage = "Preparando instalador del sistema...",
            errorMessage = ""
        )

        scope.launch {
            runCatching {
                val expected = _state.value.updateAvailable ?: error("Actualización no seleccionada")
                val archive = appCtx.packageManager.getPackageArchiveInfo(apkFile.absolutePath, 0)
                    ?: error("APK inválido")
                @Suppress("DEPRECATION")
                val archiveCode = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
                require(archive.packageName == appCtx.packageName &&
                    archiveCode == expected.versionCode.toLong() &&
                    archiveCode > getInstalledVersion(appCtx).second.toLong()) { "Paquete o versión OTA incorrecta" }
                if (expected.sha256.isNotBlank()) {
                    val digest = MessageDigest.getInstance("SHA-256")
                    apkFile.inputStream().use { input ->
                        val buffer = ByteArray(32768)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                        }
                    }
                    require(digest.digest().joinToString("") { "%02x".format(it) }.equals(expected.sha256, true)) {
                        "Integridad OTA incorrecta"
                    }
                }
                val packageInstaller = appCtx.packageManager.packageInstaller
                val params = android.content.pm.PackageInstaller.SessionParams(
                    android.content.pm.PackageInstaller.SessionParams.MODE_FULL_INSTALL
                )
                val sessionId = packageInstaller.createSession(params)
                val session = packageInstaller.openSession(sessionId)

                apkFile.inputStream().use { input ->
                    session.openWrite("dashpilot_ota_update.apk", 0, apkFile.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }

                val callbackIntent = Intent(appCtx, OtaInstallResultReceiver::class.java).apply {
                    action = "com.dashpilotauto.app.OTA_INSTALL_STATUS"
                }
                val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getBroadcast(appCtx, sessionId, callbackIntent, piFlags)
                session.commit(pendingIntent.intentSender)
                session.close()

                _state.value = _state.value.copy(
                    statusMessage = "Confirma la actualización en la ventana de Android...",
                    errorMessage = ""
                )
            }.onFailure { err ->
                val msg = err.localizedMessage ?: err.javaClass.simpleName
                _state.value = _state.value.copy(
                    statusMessage = "",
                    errorMessage = "Error al iniciar PackageInstaller: $msg"
                )
            }
        }
    }

    private fun getInstalledVersion(context: Context): Pair<String, Int> {
        return runCatching {
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pkgInfo.versionName ?: "2.0.0"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }
            vName to vCode
        }.getOrDefault("2.0.0" to 32600)
    }
}
