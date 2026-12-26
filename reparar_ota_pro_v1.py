from pathlib import Path
import subprocess
import re

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

# 1. Detectar URL fija de GitHub Releases desde git origin
ota_url = "https://github.com/TU-USUARIO/DashPilotAuto/releases/latest/download/version.json"
try:
    remote = subprocess.check_output(["git", "remote", "get-url", "origin"], text=True).strip()
    m = re.search(r"(?:git@github\.com:|https://github\.com/)([^/]+/[^/.]+)", remote)
    if m:
        ota_url = f"https://github.com/{m.group(1)}/releases/latest/download/version.json"
except Exception:
    pass

print(f"🔗 URL fija OTA: {ota_url}")

# 2. Reescribir OtaAutoUpdaterEngine.kt con redirecciones GitHub, progreso real en MB y paso de instalación
ota_engine_code = f'''package com.dashpilotauto.app.engine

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

object OtaAutoUpdaterEngine {{
    const val VERSION_JSON_URL = "{ota_url}"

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
        syncInstalledInfo(context)
        if (checkedOnLaunch) return
        checkedOnLaunch = true
        performCheck(context.applicationContext, manual = false)
    }}

    fun checkManually(context: Context) {{
        syncInstalledInfo(context)
        performCheck(context.applicationContext, manual = true)
    }}

    private fun openWithRedirects(rawUrl: String, acceptHeader: String): HttpURLConnection {{
        var currentUrl = rawUrl
        repeat(6) {{
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {{
                connectTimeout = 12000
                readTimeout = 25000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "DashPilotAuto-OTA/1.0")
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
        error("Demasiadas redirecciones al conectar con GitHub Releases")
    }}

    private fun performCheck(appCtx: Context, manual: Boolean) {{
        if (_state.value.isChecking || _state.value.isDownloading) return
        _state.value = _state.value.copy(
            isChecking = true,
            errorMessage = "",
            statusMessage = if (manual) "Buscando actualizaciones en GitHub..." else _state.value.statusMessage
        )

        scope.launch {{
            val (curName, curCode) = getInstalledVersion(appCtx)
            runCatching {{
                val conn = openWithRedirects(VERSION_JSON_URL, "application/json")
                if (conn.responseCode != 200) {{
                    val code = conn.responseCode
                    conn.disconnect()
                    error("HTTP $code al consultar version.json")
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
                        statusMessage = "Nueva versión disponible: v$remoteName ($remoteCode)",
                        errorMessage = ""
                    )
                }} else {{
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
                    if (manual) {{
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
                    errorMessage = "No se pudo verificar OTA: $msg"
                )
                if (manual) {{
                    mainHandler.post {{
                        Toast.makeText(appCtx, "⚠️ Error OTA: $msg", Toast.LENGTH_SHORT).show()
                    }}
                }}
            }}
        }}
    }}

    fun dismissModal() {{
        val info = _state.value.updateAvailable
        if (info?.forceUpdate == true || _state.value.isDownloading) return
        _state.value = _state.value.copy(showModal = false)
    }}

    fun openUpdateModal() {{
        if (_state.value.updateAvailable != null) {{
            _state.value = _state.value.copy(showModal = true)
        }}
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
            statusMessage = "Conectando con GitHub Releases..."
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
                    error("HTTP $code al descargar el APK")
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

                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 120L || downloaded >= totalBytes) {{
                                lastEmit = now
                                val pct = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                val dlMb = downloaded / (1024f * 1024f)
                                _state.value = _state.value.copy(
                                    progress = pct,
                                    downloadedMb = dlMb,
                                    totalMb = totalMbVal,
                                    statusMessage = "Descargando v${{info.versionName}}: ${{(pct * 100).toInt()}}% (${{String.format(Locale.US, "%.1f", dlMb)}} / ${{String.format(Locale.US, "%.1f", totalMbVal)}} MB)"
                                )
                            }}
                        }}
                    }}
                }}
                conn.disconnect()

                if (info.sha256.isNotBlank()) {{
                    val actualSha = digest.digest().joinToString("") {{ "%02x".format(it) }}
                    if (!actualSha.equals(info.sha256, ignoreCase = true)) {{
                        outFile.delete()
                        error("Integridad SHA-256 inválida. Vuelve a intentar.")
                    }}
                }}

                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadCompleted = true,
                    downloadedApkPath = outFile.absolutePath,
                    progress = 1f,
                    statusMessage = "✅ Descarga completa. Lista para instalar v${{info.versionName}}.",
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
                    errorMessage = "No se pudo descargar: $msg"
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
                errorMessage = "El archivo APK ya no existe. Descárgalo de nuevo."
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
                statusMessage = "Activa 'Permitir desde esta fuente' y pulsa Instalar nueva actualización."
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
            val vName = pkgInfo.versionName ?: "1.0.0"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {{
                pkgInfo.longVersionCode.toInt()
            }} else {{
                @Suppress("DEPRECATION")
                pkgInfo.versionCode
            }}
            vName to vCode
        }}.getOrDefault("1.0.0" to 32511)
    }}
}}
'''
(base / "engine/OtaAutoUpdaterEngine.kt").write_text(ota_engine_code, encoding="utf-8")
print("✅ OtaAutoUpdaterEngine.kt actualizado con redirecciones, progreso real e instalador.")

# 3. Actualizar la ventana emergente (AlertDialog) en DashPilotScreen.kt
p_ui = base / "ui/DashPilotScreen.kt"
s_ui = p_ui.read_text(encoding="utf-8")

old_dialog_re = re.compile(
    r"val otaState by com\.dashpilotauto\.app\.engine\.OtaAutoUpdaterEngine\.state\.collectAsState\(\).*?"
    r"Text\(\"Omitir\"\)\s*\}\s*\}\s*\}\s*\)\s*\}",
    re.DOTALL
)

new_dialog_block = '''val otaState by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkForUpdatesOnLaunch(context)
    }
    val pendingOta = otaState.updateAvailable
    if (pendingOta != null && otaState.showModal) {
        AlertDialog(
            onDismissRequest = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.dismissModal() },
            containerColor = Color(0xFF0F172A),
            titleContentColor = Color.White,
            textContentColor = Color(0xFFE2E8F0),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("🚀 Nueva actualización disponible", fontWeight = FontWeight.Black, fontSize = 17.sp, color = Color(0xFF38BDF8))
                    Text(
                        "v${otaState.installedVersionName}  →  v${pendingOta.versionName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Color(0xFF4ADE80)
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pendingOta.changelog.take(5).forEach { line ->
                        Text("• $line", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    }
                    if (otaState.isDownloading) {
                        LinearProgressIndicator(
                            progress = { otaState.progress },
                            color = Color(0xFF38BDF8),
                            trackColor = Color(0xFF1E293B),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (otaState.statusMessage.isNotBlank()) {
                        Text(otaState.statusMessage, fontSize = 11.5.sp, color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold)
                    }
                    if (otaState.errorMessage.isNotBlank()) {
                        Text(otaState.errorMessage, fontSize = 11.5.sp, color = Color(0xFFF87171), fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                if (otaState.downloadCompleted) {
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.installDownloadedApk(context) }
                    ) {
                        Text("📲 Instalar actualización", color = Color.White, fontWeight = FontWeight.Black)
                    }
                } else {
                    Button(
                        enabled = !otaState.isDownloading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                        onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.downloadUpdate(context) }
                    ) {
                        Text(if (otaState.isDownloading) "Descargando ${(otaState.progress * 100).toInt()}%" else "⬇️ Actualizar ahora", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (!pendingOta.forceUpdate && !otaState.isDownloading) {
                    TextButton(onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.dismissModal() }) {
                        Text("Más tarde", color = Color(0xFF94A3B8))
                    }
                }
            }
        )
    }'''

if old_dialog_re.search(s_ui):
    s_ui = old_dialog_re.sub(new_dialog_block, s_ui, count=1)
    p_ui.write_text(s_ui, encoding="utf-8")
    print("✅ Ventana emergente OTA mejorada en DashPilotScreen.kt.")
else:
    print("⚠️ No se encontró el bloque AlertDialog anterior en DashPilotScreen.kt.")

# 4. Actualizar la tarjeta OTA en AppUpdateManager.kt para mostrar versión real, progreso y botón Instalar
p_upd = base / "update/AppUpdateManager.kt"
s_upd = p_upd.read_text(encoding="utf-8")

old_card_re = re.compile(
    r"val otaCtx = LocalContext\.current\s*"
    r"val otaUi by com\.dashpilotauto\.app\.engine\.OtaAutoUpdaterEngine\.state\.collectAsState\(\).*?"
    r"text = \"🔄 Buscar actualizaciones OTA \(GitHub\)\".*?\}\s*\}\s*\}\s*\}",
    re.DOTALL
)

new_card_block = '''val otaCtx = LocalContext.current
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
        }'''

if old_card_re.search(s_upd):
    s_upd = old_card_re.sub(new_card_block, s_upd, count=1)
    # Limpiar posibles referencias viejas a v3.24.7 en AppUpdateManager.kt
    s_upd = s_upd.replace("v3.24.7", "v1.0.0").replace("3.24.7", "1.0.0")
    p_upd.write_text(s_upd, encoding="utf-8")
    print("✅ Tarjeta OTA en AppUpdateManager.kt actualizada y versión base limpiada.")
else:
    print("⚠️ No se encontró la tarjeta OTA previa en AppUpdateManager.kt.")
