from pathlib import Path
import subprocess
import shutil
import re

root = Path.cwd()
src_root = root / "app/src/main"
base = src_root / "java/com/dashpilotauto/app"
manifest_path = src_root / "AndroidManifest.xml"
xml_dir = src_root / "res/xml"
xml_dir.mkdir(parents=True, exist_ok=True)

# 1. Detectar URL fija de GitHub Releases desde git origin
ota_url = "https://github.com/TU-USUARIO/DashPilotAuto/releases/latest/download/version.json"
try:
    remote = subprocess.check_output(["git", "remote", "get-url", "origin"], text=True).strip()
    m = re.search(r"(?:git@github\.com:|https://github\.com/)([^/]+/[^/.]+)", remote)
    if m:
        ota_url = f"https://github.com/{m.group(1)}/releases/latest/download/version.json"
except Exception:
    pass

print(f"🔗 URL fija OTA configurada: {ota_url}")

# 2. Crear res/xml/ota_file_paths.xml
(xml_dir / "ota_file_paths.xml").write_text('''<?xml version="1.0" encoding="utf-8"?>
<paths>
    <external-files-path name="ota_downloads" path="Download/" />
    <cache-path name="ota_cache" path="." />
</paths>
''', encoding="utf-8")

# 3. Crear engine/OtaAutoUpdaterEngine.kt
ota_engine_code = f'''package com.dashpilotauto.app.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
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
    val updateAvailable: OtaReleaseInfo? = null,
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val statusMessage: String = "",
    val dismissed: Boolean = false
)

object OtaAutoUpdaterEngine {{
    const val VERSION_JSON_URL = "{ota_url}"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(OtaUiState())
    val state: StateFlow<OtaUiState> = _state.asStateFlow()
    @Volatile private var checkedThisSession = false

    fun checkForUpdatesOnLaunch(context: Context, forceCheck: Boolean = false) {{
        if (checkedThisSession && !forceCheck) return
        checkedThisSession = true
        val appCtx = context.applicationContext

        scope.launch {{
            runCatching {{
                val currentCode = getInstalledVersionCode(appCtx)
                val conn = (URL(VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {{
                    connectTimeout = 8000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/json")
                }}
                if (conn.responseCode != 200) return@launch
                val raw = conn.inputStream.bufferedReader().use {{ it.readText() }}
                val json = JSONObject(raw)

                val remoteCode = json.optInt("versionCode", 0)
                val apkUrl = json.optString("apkUrl", "").trim()
                if (remoteCode > currentCode && apkUrl.startsWith("http")) {{
                    val notesArr = json.optJSONArray("changelog")
                    val notes = mutableListOf<String>()
                    if (notesArr != null) {{
                        for (i in 0 until notesArr.length()) {{
                            notes.add(notesArr.optString(i))
                        }}
                    }}
                    val info = OtaReleaseInfo(
                        versionCode = remoteCode,
                        versionName = json.optString("versionName", remoteCode.toString()),
                        title = json.optString("title", "Nueva actualización disponible"),
                        apkUrl = apkUrl,
                        sha256 = json.optString("sha256", "").trim().lowercase(),
                        forceUpdate = json.optBoolean("forceUpdate", false),
                        changelog = notes
                    )
                    _state.value = OtaUiState(updateAvailable = info)
                }}
            }}
        }}
    }}

    fun dismissUpdate() {{
        _state.value = _state.value.copy(dismissed = true)
    }}

    fun downloadAndInstall(context: Context) {{
        val info = _state.value.updateAvailable ?: return
        if (_state.value.isDownloading) return
        val appCtx = context.applicationContext

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !appCtx.packageManager.canRequestPackageInstalls()) {{
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${{appCtx.packageName}}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appCtx.startActivity(intent)
            _state.value = _state.value.copy(statusMessage = "Activa 'Permitir desde esta fuente' y vuelve a tocar Actualizar.")
            return
        }}

        _state.value = _state.value.copy(isDownloading = true, progress = 0f, statusMessage = "Descargando v${{info.versionName}}...")
        scope.launch {{
            runCatching {{
                val dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appCtx.cacheDir
                val outFile = File(dir, "DashPilotAuto-v${{info.versionName}}.apk")
                if (outFile.exists()) outFile.delete()

                val conn = (URL(info.apkUrl).openConnection() as HttpURLConnection).apply {{
                    connectTimeout = 12000
                    readTimeout = 20000
                    instanceFollowRedirects = true
                }}
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L

                conn.inputStream.use {{ input ->
                    FileOutputStream(outFile).use {{ output ->
                        val buf = ByteArray(16384)
                        while (true) {{
                            val read = input.read(buf)
                            if (read == -1) break
                            output.write(buf, 0, read)
                            digest.update(buf, 0, read)
                            downloaded += read
                            _state.value = _state.value.copy(
                                progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                            )
                        }}
                    }}
                }}

                if (info.sha256.isNotBlank()) {{
                    val actualSha = digest.digest().joinToString("") {{ "%02x".format(it) }}
                    if (!actualSha.equals(info.sha256, ignoreCase = true)) {{
                        outFile.delete()
                        _state.value = _state.value.copy(
                            isDownloading = false,
                            statusMessage = "Error de integridad (SHA-256 no coincide). Intenta de nuevo."
                        )
                        return@launch
                    }}
                }}

                _state.value = _state.value.copy(isDownloading = false, progress = 1f, statusMessage = "Abriendo instalador...")
                launchApkInstaller(appCtx, outFile)
            }}.onFailure {{ err ->
                _state.value = _state.value.copy(
                    isDownloading = false,
                    statusMessage = "Error al descargar: ${{err.localizedMessage ?: "sin conexión"}}"
                )
            }}
        }}
    }}

    private fun launchApkInstaller(context: Context, apkFile: File) {{
        val uri = FileProvider.getUriForFile(context, "${{context.packageName}}.ota.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {{
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }}
        context.startActivity(intent)
    }}

    private fun getInstalledVersionCode(context: Context): Int {{
        val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {{
            pkgInfo.longVersionCode.toInt()
        }} else {{
            @Suppress("DEPRECATION")
            pkgInfo.versionCode
        }}
    }}
}}
'''
(base / "engine/OtaAutoUpdaterEngine.kt").write_text(ota_engine_code, encoding="utf-8")
print("✅ OtaAutoUpdaterEngine.kt creado.")

# 4. Actualizar AndroidManifest.xml (permiso + FileProvider)
s_man = manifest_path.read_text(encoding="utf-8")
shutil.copy2(manifest_path, manifest_path.with_suffix(".xml.bak_ota"))

if "REQUEST_INSTALL_PACKAGES" not in s_man:
    s_man = s_man.replace(
        "<application",
        '    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />\n\n    <application',
        1
    )
if ".ota.fileprovider" not in s_man:
    provider_xml = '''
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.ota.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/ota_file_paths" />
        </provider>
'''
    s_man = s_man.replace("</application>", provider_xml + "\n    </application>", 1)

manifest_path.write_text(s_man, encoding="utf-8")
print("✅ AndroidManifest.xml actualizado con REQUEST_INSTALL_PACKAGES y FileProvider.")

# 5. Inyectar verificación al abrir y AlertDialog en DashPilotScreen.kt
p_ui = base / "ui/DashPilotScreen.kt"
s_ui = p_ui.read_text(encoding="utf-8")
shutil.copy2(p_ui, p_ui.with_suffix(".kt.bak_ota"))

if "OtaAutoUpdaterEngine.checkForUpdatesOnLaunch" not in s_ui:
    ota_dialog_block = '''
    val otaState by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkForUpdatesOnLaunch(context)
    }
    val pendingOta = otaState.updateAvailable
    if (pendingOta != null && !otaState.dismissed) {
        AlertDialog(
            onDismissRequest = {
                if (!pendingOta.forceUpdate && !otaState.isDownloading) {
                    com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.dismissUpdate()
                }
            },
            title = { Text(pendingOta.title, fontWeight = FontWeight.Black) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Versión disponible: v${pendingOta.versionName}", fontWeight = FontWeight.Bold)
                    pendingOta.changelog.take(5).forEach { line ->
                        Text("• $line", fontSize = 12.sp)
                    }
                    if (otaState.isDownloading) {
                        LinearProgressIndicator(
                            progress = { otaState.progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (otaState.statusMessage.isNotBlank()) {
                        Text(otaState.statusMessage, fontSize = 11.5.sp, color = Color(0xFF38BDF8))
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !otaState.isDownloading,
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.downloadAndInstall(context) }
                ) {
                    Text(if (otaState.isDownloading) "Descargando..." else "Actualizar ahora")
                }
            },
            dismissButton = {
                if (!pendingOta.forceUpdate && !otaState.isDownloading) {
                    TextButton(onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.dismissUpdate() }) {
                        Text("Omitir")
                    }
                }
            }
        )
    }
'''
    # Insertar justo después de la primera declaración de context en DashPilotScreen
    m_ctx = re.search(r"(val\s+context\s*=\s*LocalContext\.current[^\n]*\n)", s_ui)
    if not m_ctx:
        raise RuntimeError("No se encontró 'val context = LocalContext.current' en DashPilotScreen.kt")
    pos = m_ctx.end()
    s_ui = s_ui[:pos] + ota_dialog_block + s_ui[pos:]
    p_ui.write_text(s_ui, encoding="utf-8")
    print("✅ Diálogo OTA automático conectado en DashPilotScreen.kt.")

print("✅ Cliente OTA instalado por completo.")
