package com.dashpilotauto.app.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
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
    val installedVersionName: String = "1.0.0",
    val installedVersionCode: Int = 32511,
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
        syncInstalledInfo(context)
        if (checkedOnLaunch) return
        checkedOnLaunch = true
        performCheck(context.applicationContext, manual = false)
    }

    fun checkManually(context: Context) {
        syncInstalledInfo(context)
        performCheck(context.applicationContext, manual = true)
    }

    private fun openWithRedirects(rawUrl: String, acceptHeader: String): HttpURLConnection {
        var currentUrl = rawUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12000
                readTimeout = 25000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DashPilotAuto-OTA/1.0")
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
        error("Demasiadas redirecciones al conectar con GitHub Releases")
    }

    private fun performCheck(appCtx: Context, manual: Boolean) {
        if (_state.value.isChecking || _state.value.isDownloading) return
        _state.value = _state.value.copy(
            isChecking = true,
            errorMessage = "",
            statusMessage = if (manual) "Buscando actualizaciones en GitHub..." else _state.value.statusMessage
        )

        scope.launch {
            val (curName, curCode) = getInstalledVersion(appCtx)
            runCatching {
                val conn = openWithRedirects(VERSION_JSON_URL, "application/json")
                if (conn.responseCode != 200) {
                    val code = conn.responseCode
                    conn.disconnect()
                    error("HTTP $code al consultar version.json")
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
                        statusMessage = "Nueva versión disponible: v$remoteName ($remoteCode)",
                        errorMessage = ""
                    )
                } else {
                    _state.value = _state.value.copy(
                        installedVersionName = curName,
                        installedVersionCode = curCode,
                        remoteVersionName = remoteName,
                        remoteVersionCode = remoteCode,
                        updateAvailable = null,
                        showModal = false,
                        isChecking = false,
                        statusMessage = "✅ Estás actualizado en v$curName ($curCode)",
                        errorMessage = ""
                    )
                    if (manual) {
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
                    errorMessage = "No se pudo verificar OTA: $msg"
                )
                if (manual) {
                    mainHandler.post {
                        Toast.makeText(appCtx, "⚠️ Error OTA: $msg", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    fun dismissModal() {
        val info = _state.value.updateAvailable
        if (info?.forceUpdate == true || _state.value.isDownloading) return
        _state.value = _state.value.copy(showModal = false)
    }

    fun openUpdateModal() {
        if (_state.value.updateAvailable != null) {
            _state.value = _state.value.copy(showModal = true)
        }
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
            statusMessage = "Conectando con GitHub Releases..."
        )

        scope.launch {
            runCatching {
                val dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appCtx.cacheDir
                val outFile = File(dir, "DashPilotAuto-v${info.versionName}.apk")
                if (outFile.exists()) outFile.delete()

                val conn = openWithRedirects(info.apkUrl, "application/vnd.android.package-archive, application/octet-stream, */*")
                if (conn.responseCode !in 200..299) {
                    val code = conn.responseCode
                    conn.disconnect()
                    error("HTTP $code al descargar el APK")
                }

                val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
                val totalMbVal = totalBytes / (1024f * 1024f)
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

                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || downloaded >= totalBytes) {
                                lastEmit = now
                                val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                val dlMb = downloaded / (1024f * 1024f)
                                _state.value = _state.value.copy(
                                    progress = pct,
                                    downloadedMb = dlMb,
                                    totalMb = totalMbVal,
                                    statusMessage = "Descargando v${info.versionName}: ${(pct * 100).toInt()}% (${String.format(Locale.US, "%.1f", dlMb)} / ${String.format(Locale.US, "%.1f", totalMbVal)} MB)"
                                )
                            }
                        }
                    }
                }
                conn.disconnect()

                if (info.sha256.isNotBlank()) {
                    val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!actualSha.equals(info.sha256, ignoreCase = true)) {
                        outFile.delete()
                        error("Integridad SHA-256 inválida. Vuelve a intentar.")
                    }
                }

                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadCompleted = true,
                    downloadedApkPath = outFile.absolutePath,
                    progress = 1f,
                    statusMessage = "✅ Descarga completa. Lista para instalar v${info.versionName}.",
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
                    errorMessage = "No se pudo descargar: $msg"
                )
            }
        }
    }

    fun installDownloadedApk(context: Context) {
        val appCtx = context.applicationContext
        val path = _state.value.downloadedApkPath ?: return
        val apkFile = File(path)
        if (!apkFile.exists()) {
            _state.value = _state.value.copy(
                downloadCompleted = false,
                errorMessage = "El archivo APK ya no existe. Descárgalo de nuevo."
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appCtx.packageManager.canRequestPackageInstalls()) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${appCtx.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appCtx.startActivity(intent)
            _state.value = _state.value.copy(
                statusMessage = "Activa 'Permitir desde esta fuente' y pulsa Instalar nueva actualización."
            )
            return
        }

        val uri = FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.ota.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        appCtx.startActivity(intent)
    }

    private fun getInstalledVersion(context: Context): Pair<String, Int> {
        return runCatching {
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pkgInfo.versionName ?: "1.0.0"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkgInfo.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }
            vName to vCode
        }.getOrDefault("1.0.0" to 32511)
    }
}
