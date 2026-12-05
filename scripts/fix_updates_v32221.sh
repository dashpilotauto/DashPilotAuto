#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando v3.22.20..."
git add -A
git commit -m "BACKUP v3.22.20: Snapshot before v3.22.21 clean restore and fix" || true
git tag -f backup-v3.22.20 HEAD

log_green "[2/4] Restaurando DashPilotScreen.kt y DashPilotAdvancedSuite.kt desde backup-v3.22.16..."
git checkout backup-v3.22.16 -- \
  app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt \
  app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt

log_green "[3/4] Agregando DashPilotAutoUpdaterHelper y actualizando lógica en UpdatesTabSection..."
python3 - <<'PYEOF'
import re
from pathlib import Path

# 1) DashPilotAdvancedSuite.kt
adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
atxt = adv_p.read_text(encoding="utf-8")

helper_code = """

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
adv_p.write_text(atxt.rstrip() + helper_code + "\n", encoding="utf-8")

# 2) DashPilotScreen.kt: edita de forma segura dentro del cuerpo de UpdatesTabSection sin cambiar su firma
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

    fn_slice = stxt[m_start.start():end_idx]

    # Evita smart cast en propiedad delegada capturando info local
    fn_slice = re.sub(
        r"if\s*\(\s*releaseInfo\s*!=\s*null\s*\)\s*\{",
        "val currentRelease = releaseInfo\n                if (currentRelease != null) {",
        fn_slice
    )
    fn_slice = re.sub(r"\breleaseInfo\.", "currentRelease.", fn_slice)

    # Muestra versión instalada y versión remota claramente
    fn_slice = re.sub(
        r'"Tienes la versión más reciente \(v\$\{[^}]+\}\)"',
        '"Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Servidor: v${fetched.latestVersionName} (${fetched.latestVersionCode})"',
        fn_slice
    )
    fn_slice = re.sub(
        r'Versión instalada:\s*v[0-9]+\.[0-9]+\.[0-9]+\s*\(\d+\)',
        'Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})',
        fn_slice
    )

    # Conecta el botón Actualizar para descargar y lanzar el instalador automáticamente
    fn_slice = fn_slice.replace(
        '"Descarga iniciada en notificaciones. Pulsa el archivo al terminar para instalar."',
        '"Descargando actualización y lanzando instalador automáticamente..."'
    )
    if "DashPilotAutoUpdaterHelper.downloadAndInstallApk" not in fn_slice:
        fn_slice = re.sub(
            r'(statusText\s*=\s*"Descargando[^"]*")',
            r'\1\n                                    com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(\n                                        context = context,\n                                        apkUrl = currentRelease.apkUrl,\n                                        versionName = currentRelease.latestVersionName,\n                                        onStatus = { msg -> statusText = msg }\n                                    )',
            fn_slice
        )

    stxt = stxt[:m_start.start()] + fn_slice + stxt[end_idx:]

sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando y subiendo v3.22.21 (32221)..."
bash scripts/build_and_publish_release.sh "3.22.21" "32221" "Instalación automática directa sin tocar notificaciones y visualización clara de versión instalada vs nueva."
