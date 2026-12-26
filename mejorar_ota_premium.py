from pathlib import Path
import subprocess
import re

root = Path.cwd()
src_root = root / "app/src/main"
base = src_root / "java/com/dashpilotauto/app"
manifest_path = src_root / "AndroidManifest.xml"

# 1. Detectar URL fija de GitHub Releases
ota_url = "https://github.com/dashpilotauto/DashPilotAuto/releases/latest/download/version.json"
try:
    remote = subprocess.check_output(["git", "remote", "get-url", "origin"], text=True).strip()
    m = re.search(r"(?:git@github\.com:|https://github\.com/)([^/]+/[^/.]+)", remote)
    if m:
        ota_url = f"https://github.com/{m.group(1)}/releases/latest/download/version.json"
except Exception:
    pass

# 2. Actualizar OtaAutoUpdaterEngine.kt (descarga controlada, fsync, notificación push y AlarmManager)
ota_engine_code = f'''package com.dashpilotauto.app.engine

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

object OtaAutoUpdaterEngine {{
    const val VERSION_JSON_URL = "{ota_url}"
    private const val CHANNEL_ID = "dashpilot_ota_updates"
    private const val NOTIF_ID = 9042
    private const val ALARM_REQ_CODE = 9043

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(OtaUiState())
    val state: StateFlow<OtaUiState> = _state.asStateFlow()
    @Volatile private var checkedOnLaunch = false

    fun syncInstalledInfo(context: Context) {{
        val (vName, vCode) = getInstalledVersion(context.applicationContext)
        _state.value = _state.value.copy(
            installedVersionName = vName,
            installedVersionCode = vCode
        )
    }}

    fun checkForUpdatesOnLaunch(context: Context) {{
        val appCtx = context.applicationContext
        syncInstalledInfo(appCtx)
        scheduleBackgroundChecks(appCtx)
        if (checkedOnLaunch) return
        checkedOnLaunch = true
        performCheck(appCtx, manual = false, fromBackground = false)
    }}

    fun checkManually(context: Context) {{
        val appCtx = context.applicationContext
        syncInstalledInfo(appCtx)
        performCheck(appCtx, manual = true, fromBackground = false)
    }}

    fun checkInBackground(context: Context) {{
        val appCtx = context.applicationContext
        syncInstalledInfo(appCtx)
        performCheck(appCtx, manual = false, fromBackground = true)
    }}

    fun scheduleBackgroundChecks(context: Context) {{
        runCatching {{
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
        }}
    }}

    private fun openWithRedirects(rawUrl: String, acceptHeader: String): HttpURLConnection {{
        var currentUrl = rawUrl
        repeat(6) {{
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {{
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DashPilotAuto-OTA/2.0")
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Cache-Control", "no-cache")
            }}
            val code = conn.responseCode
            if (code in 300..399) {{
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                if (next.isNullOrBlank()) error("Redirección vacía (HTTP $code)")
                currentUrl = URL(URL(currentUrl), next).toString()
            }} else {{
                return conn
            }}
        }}
        error("Demasiadas redirecciones al conectar con el servidor")
    }}

    private fun performCheck(appCtx: Context, manual: Boolean, fromBackground: Boolean) {{
        if (_state.value.isChecking || _state.value.isDownloading) return
        _state.value = _state.value.copy(
            isChecking = true,
            errorMessage = "",
            statusMessage = if (manual) "Buscando actualizaciones..." else _state.value.statusMessage
        )

        scope.launch {{
            val (curName, curCode) = getInstalledVersion(appCtx)
            runCatching {{
                val conn = openWithRedirects(VERSION_JSON_URL, "application/json")
                if (conn.responseCode != 200) {{
                    val code = conn.responseCode
                    conn.disconnect()
                    error("Error del servidor (HTTP $code)")
                }}
                val raw = conn.inputStream.bufferedReader().use {{ it.readText() }}
                conn.disconnect()

                val json = JSONObject(raw)
                val remoteCode = json.optInt("versionCode", 0)
                val remoteName = json.optString("versionName", remoteCode.toString())
                val apkUrl = json.optString("apkUrl", "").trim()

                val notesArr = json.optJSONArray("changelog")
                val notes = mutableListOf<String>()
                if (notesArr != null) {{
                    for (i in 0 until notesArr.length()) {{
                        notes.add(notesArr.optString(i))
                    }}
                }}

                if (remoteCode > curCode && apkUrl.startsWith("http")) {{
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
                }} else {{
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
                    if (manual && !fromBackground) {{
                        mainHandler.post {{
                            Toast.makeText(appCtx, "✅ Ya tienes la última versión (v$curName).", Toast.LENGTH_SHORT).show()
                        }}
                    }}
                }}
            }}.onFailure {{ err ->
                val msg = err.localizedMessage ?: "sin conexión"
                _state.value = _state.value.copy(
                    isChecking = false,
                    statusMessage = "",
                    errorMessage = if (fromBackground) "" else "No se pudo comprobar: $msg"
                )
            }}
        }}
    }}

    private fun showUpdateNotification(context: Context, info: OtaReleaseInfo) {{
        runCatching {{
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {{
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Actualizaciones de DashPilotAuto",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {{
                    description = "Avisos cuando hay una nueva versión disponible"
                }}
                nm.createNotificationChannel(channel)
            }}

            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {{
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("open_ota_update", true)
            }} ?: return

            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIF_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("🚀 Nueva actualización v${{info.versionName}}")
                .setContentText("Toca aquí para abrir DashPilotAuto y actualizar ahora.")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            nm.notify(NOTIF_ID, notif)
        }}
    }}

    fun dismissModal() {{
        val info = _state.value.updateAvailable
        if (info?.forceUpdate == true || _state.value.isDownloading) return
        _state.value = _state.value.copy(showModal = false)
    }}

    fun downloadUpdate(context: Context) {{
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

        scope.launch {{
            runCatching {{
                val dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appCtx.cacheDir
                val outFile = File(dir, "DashPilotAuto-v${{info.versionName}}.apk")
                if (outFile.exists()) outFile.delete()

                val conn = openWithRedirects(info.apkUrl, "application/vnd.android.package-archive, application/octet-stream, */*")
                if (conn.responseCode !in 200..299) {{
                    val code = conn.responseCode
                    conn.disconnect()
                    error("Error HTTP $code al descargar")
                }}

                val totalBytes = conn.contentLengthLong.coerceAtLeast(1L)
                val totalMbVal = totalBytes / (1024f * 1024f)
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L
                var lastEmit = 0L

                conn.inputStream.use {{ input ->
                    FileOutputStream(outFile).use {{ output ->
                        val buf = ByteArray(16384)
                        while (true) {{
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read

                            // Ritmo controlado para escritura estable y progreso fluido
                            Thread.sleep(6)

                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 80L || downloaded >= totalBytes) {{
                                lastEmit = now
                                val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                val dlMb = downloaded / (1024f * 1024f)
                                _state.value = _state.value.copy(
                                    progress = pct,
                                    downloadedMb = dlMb,
                                    totalMb = totalMbVal,
                                    statusMessage = "Descargando v${{info.versionName}} • ${{String.format(Locale.US, "%.1f", dlMb)}} / ${{String.format(Locale.US, "%.1f", totalMbVal)}} MB"
                                )
                            }}
                        }}
                        output.flush()
                        output.fd.sync()
                    }}
                }}
                conn.disconnect()

                _state.value = _state.value.copy(statusMessage = "Verificando integridad del paquete...")
                if (info.sha256.isNotBlank()) {{
                    val actualSha = digest.digest().joinToString("") {{ "%02x".format(it) }}
                    if (!actualSha.equals(info.sha256, ignoreCase = true)) {{
                        outFile.delete()
                        error("El archivo descargado no coincide con la firma de seguridad.")
                    }}
                }}

                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadCompleted = true,
                    downloadedApkPath = outFile.absolutePath,
                    progress = 1f,
                    statusMessage = "✅ Descarga verificada. Lista para instalar.",
                    errorMessage = ""
                )

                mainHandler.post {{
                    installDownloadedApk(appCtx)
                }}
            }}.onFailure {{ err ->
                val msg = err.localizedMessage ?: "Error de red"
                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadCompleted = false,
                    statusMessage = "",
                    errorMessage = "No se pudo completar la descarga: $msg"
                )
            }}
        }}
    }}

    fun installDownloadedApk(context: Context) {{
        val appCtx = context.applicationContext
        val path = _state.value.downloadedApkPath ?: return
        val apkFile = File(path)
        if (!apkFile.exists()) {{
            _state.value = _state.value.copy(
                downloadCompleted = false,
                errorMessage = "El archivo ya no está disponible. Descárgalo de nuevo."
            )
            return
        }}

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appCtx.packageManager.canRequestPackageInstalls()) {{
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${{appCtx.packageName}}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appCtx.startActivity(intent)
            _state.value = _state.value.copy(
                statusMessage = "Activa 'Permitir desde esta fuente' y pulsa Instalar."
            )
            return
        }}

        val uri = FileProvider.getUriForFile(appCtx, "${{appCtx.packageName}}.ota.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {{
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }}
        appCtx.startActivity(intent)
    }}

    private fun getInstalledVersion(context: Context): Pair<String, Int> {{
        return runCatching {{
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pkgInfo.versionName ?: "2.0.0"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {{
                pkgInfo.longVersionCode.toInt()
            }} else {{
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }}
            vName to vCode
        }}.getOrDefault("2.0.0" to 32600)
    }}
}}
'''
(base / "engine/OtaAutoUpdaterEngine.kt").write_text(ota_engine_code, encoding="utf-8")
print("✅ OtaAutoUpdaterEngine.kt actualizado.")

# 3. Crear OtaBackgroundCheckReceiver.kt
receiver_code = '''package com.dashpilotauto.app.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class OtaBackgroundCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        OtaAutoUpdaterEngine.checkInBackground(context.applicationContext)
    }
}
'''
(base / "engine/OtaBackgroundCheckReceiver.kt").write_text(receiver_code, encoding="utf-8")
print("✅ OtaBackgroundCheckReceiver.kt creado.")

# 4. Registrar receiver y permiso POST_NOTIFICATIONS en AndroidManifest.xml
s_man = manifest_path.read_text(encoding="utf-8")
if "POST_NOTIFICATIONS" not in s_man:
    s_man = s_man.replace(
        "<application",
        '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />\n\n    <application',
        1
    )
if "OtaBackgroundCheckReceiver" not in s_man:
    rec_xml = '''
        <receiver
            android:name=".engine.OtaBackgroundCheckReceiver"
            android:exported="false" />
'''
    s_man = s_man.replace("</application>", rec_xml + "\n    </application>", 1)
manifest_path.write_text(s_man, encoding="utf-8")
print("✅ AndroidManifest.xml actualizado.")

# 5. Rediseñar la pestaña de Actualizaciones (limpia, sin URLs técnicas, animada)
target_file = None
target_text = None
for kt in base.rglob("*.kt"):
    txt = kt.read_text(encoding="utf-8")
    if "Actualizador OTA Oficial (GitHub Releases)" in txt or "Actualizador APK en la App" in txt:
        target_file = kt
        target_text = txt
        break

if target_file:
    marker = "Actualizador OTA Oficial (GitHub Releases)" if "Actualizador OTA Oficial (GitHub Releases)" in target_text else "Actualizador APK en la App"
    idx = target_text.index(marker)
    fun_matches = list(re.finditer(r"fun\s+[A-Za-z0-9_]+\s*\([^)]*\)\s*\{", target_text[:idx]))
    fun_match = fun_matches[-1]
    body_start = fun_match.end()
    depth, pos = 1, body_start
    while pos < len(target_text) and depth > 0:
        if target_text[pos] == "{": depth += 1
        elif target_text[pos] == "}": depth -= 1
        pos += 1
    body_end = pos - 1

    premium_ui_body = '''
    val otaCtx = androidx.compose.ui.platform.LocalContext.current
    val otaUi by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = otaUi.progress,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
        label = "otaProgress"
    )
    val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "otaPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            animation = androidx.compose.animation.core.tween(900),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.syncInstalledInfo(otaCtx)
    }

    val pending = otaUi.updateAvailable
    val accentColor = when {
        otaUi.downloadCompleted -> androidx.compose.ui.graphics.Color(0xFF22C55E)
        otaUi.isDownloading -> androidx.compose.ui.graphics.Color(0xFF38BDF8)
        pending != null -> androidx.compose.ui.graphics.Color(0xFF38BDF8)
        else -> androidx.compose.ui.graphics.Color(0xFF10B981)
    }

    androidx.compose.material3.Surface(
        color = androidx.compose.ui.graphics.Color(0xFF0A101F),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.4.dp,
            color = accentColor.copy(alpha = if (otaUi.isDownloading || otaUi.isChecking) pulseAlpha else 0.7f)
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = androidx.compose.ui.Modifier.padding(18.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp)
        ) {
            androidx.compose.foundation.layout.Row(
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = "Centro de Actualizaciones",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                        fontSize = 17.sp
                    )
                    androidx.compose.material3.Text(
                        text = "Versión actual: v${otaUi.installedVersionName}",
                        color = androidx.compose.ui.graphics.Color(0xFF94A3B8),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        fontSize = 12.5.sp
                    )
                }
                androidx.compose.material3.Surface(
                    color = accentColor.copy(alpha = 0.16f),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    border = androidx.compose.foundation.BorderStroke(1.dp, accentColor.copy(alpha = 0.6f))
                ) {
                    androidx.compose.material3.Text(
                        text = when {
                            otaUi.downloadCompleted -> "LISTA"
                            otaUi.isDownloading -> "${(animatedProgress * 100).toInt()}%"
                            pending != null -> "v${pending.versionName}"
                            else -> "AL DÍA"
                        },
                        color = accentColor,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                        fontSize = 11.5.sp,
                        modifier = androidx.compose.ui.Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            if (otaUi.isDownloading) {
                androidx.compose.foundation.layout.Column(
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                ) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { animatedProgress },
                        color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                        trackColor = androidx.compose.ui.graphics.Color(0xFF1E293B),
                        modifier = androidx.compose.ui.Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                    )
                    androidx.compose.material3.Text(
                        text = otaUi.statusMessage,
                        color = androidx.compose.ui.graphics.Color(0xFF7DD3FC),
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            } else if (otaUi.statusMessage.isNotBlank()) {
                androidx.compose.material3.Text(
                    text = otaUi.statusMessage,
                    color = accentColor,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    fontSize = 12.5.sp
                )
            }

            if (otaUi.errorMessage.isNotBlank()) {
                androidx.compose.material3.Text(
                    text = otaUi.errorMessage,
                    color = androidx.compose.ui.graphics.Color(0xFFF87171),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            if (pending != null) {
                androidx.compose.material3.Surface(
                    color = androidx.compose.ui.graphics.Color(0xFF111B30),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = androidx.compose.ui.Modifier.padding(14.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = "Novedades en v${pending.versionName}",
                            color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                        pending.changelog.take(5).forEach { line ->
                            androidx.compose.material3.Text(
                                text = "• $line",
                                color = androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (otaUi.downloadCompleted) {
                androidx.compose.material3.Button(
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.installDownloadedApk(otaCtx) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF16A34A)
                    ),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(48.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = "📲 Instalar nueva actualización",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                        fontSize = 14.sp
                    )
                }
            } else if (pending != null) {
                androidx.compose.material3.Button(
                    enabled = !otaUi.isDownloading,
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.downloadUpdate(otaCtx) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF0284C7)
                    ),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(48.dp)
                ) {
                    androidx.compose.material3.Text(
                        text = if (otaUi.isDownloading) "Descargando ${(animatedProgress * 100).toInt()}%..." else "⬇️ Actualizar a v${pending.versionName}",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            androidx.compose.material3.Button(
                enabled = !otaUi.isChecking && !otaUi.isDownloading,
                onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkManually(otaCtx) },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color(0xFF1E293B)
                ),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(44.dp)
            ) {
                androidx.compose.material3.Text(
                    text = if (otaUi.isChecking) "Buscando..." else "🔄 Buscar actualizaciones",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        }
    }
'''
    updated = target_text[:body_start] + premium_ui_body + target_text[body_end:]
    for imp in [
        "import androidx.compose.runtime.collectAsState",
        "import androidx.compose.runtime.getValue",
        "import androidx.compose.animation.core.animateFloat",
        "import androidx.compose.foundation.layout.height",
    ]:
        if imp not in updated:
            updated = re.sub(r"(package\s+[^\n]+\n)", rf"\1{imp}\n", updated, count=1)
    target_file.write_text(updated, encoding="utf-8")
    print(f"✅ Diseño premium aplicado en {target_file}.")
