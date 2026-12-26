#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

log_green "[1/4] Respaldando estado actual v3.22.21..."
git add -A
git commit -m "BACKUP v3.22.21: Snapshot before v3.22.22 direct fix" || true
git tag -f backup-v3.22.21 HEAD

log_green "[2/4] Limpiando DashPilotAutoUpdaterHelper duplicados y constantes DownloadManager en DashPilotAdvancedSuite.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
txt = adv_p.read_text(encoding="utf-8")

# Elimina cualquier bloque existente de DashPilotAutoUpdaterHelper (desde su inicio hasta su cierre balanceado)
while True:
    m = re.search(r"(?m)^object DashPilotAutoUpdaterHelper\b", txt)
    if not m:
        break
    brace_start = txt.find("{", m.start())
    if brace_start == -1:
        txt = txt[:m.start()]
        break
    depth = 0
    end_pos = len(txt)
    for idx in range(brace_start, len(txt)):
        if txt[idx] == "{":
            depth += 1
        elif txt[idx] == "}":
            depth -= 1
            if depth == 0:
                end_pos = idx + 1
                break
    txt = (txt[:m.start()] + txt[end_pos:]).rstrip()

# Califica cualquier constante de DownloadManager sin prefijo
txt = re.sub(r"(?<!android\.app\.DownloadManager\.)\bCOLUMN_STATUS\b", "android.app.DownloadManager.COLUMN_STATUS", txt)
txt = re.sub(r"(?<!android\.app\.DownloadManager\.)\bCOLUMN_BYTES_SO_FAR\b", "android.app.DownloadManager.COLUMN_BYTES_SO_FAR", txt)
txt = re.sub(r"(?<!android\.app\.DownloadManager\.)\bCOLUMN_TOTAL_SIZE_BYTES\b", "android.app.DownloadManager.COLUMN_TOTAL_SIZE_BYTES", txt)

clean_helper = """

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

adv_p.write_text(txt + clean_helper + "\n", encoding="utf-8")
PYEOF

log_green "[3/4] Corrigiendo líneas de descarga y versión en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
lines = sp.read_text(encoding="utf-8").splitlines()

# Revisa alrededor de la línea 1248 para arreglar 'info' y 'ctx' si existen
for idx in range(max(0, 1235), min(len(lines), 1265)):
    line = lines[idx]
    if "ctx" in line:
        line = re.sub(r"\bctx\b", "LocalContext.current", line)
    if "info" in line and "releaseInfo" not in line and "currentRelease" not in line:
        line = re.sub(r"\binfo\b", "(releaseInfo ?: com.dashpilotauto.app.util.ApkReleaseInfo(versionName = \"3.22.22\", versionCode = 32222, apkUrl = \"https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v3.22.22.apk\", changelog = \"Actualización DashPilotAuto\"))", line)
    lines[idx] = line

txt = "\n".join(lines)

# Asegura import de BuildConfig
if "import com.dashpilotauto.app.BuildConfig" not in txt:
    txt = txt.replace(
        "import com.dashpilotauto.app.data.AppPrefs",
        "import com.dashpilotauto.app.BuildConfig\nimport com.dashpilotauto.app.data.AppPrefs",
        1
    )

# Actualiza textos de estado para mostrar versión instalada y nueva versión
txt = re.sub(
    r'"Descarga iniciada en notificaciones\. Pulsa el archivo al terminar para instalar\."',
    '"Descargando actualización y lanzando instalador automáticamente..."',
    txt
)

sp.write_text(txt + "\n", encoding="utf-8")
PYEOF

log_green "[4/4] Compilando y subiendo v3.22.22 (32222)..."
bash scripts/build_and_publish_release.sh "3.22.22" "32222" "Descarga directa con lanzamiento automático del instalador y lectura clara de versión instalada vs nueva."
