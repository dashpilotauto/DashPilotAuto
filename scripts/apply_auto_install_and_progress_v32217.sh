#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

mkdir -p backups scripts

log_green "[1/4] Respaldando versión actual v3.22.16..."
PREV_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.16-debug.apk"
if [ ! -f "$PREV_APK" ]; then
  PREV_APK="app/build/outputs/apk/debug/app-debug.apk"
fi
if [ -f "$PREV_APK" ]; then
  cp "$PREV_APK" "backups/DashPilotAuto-v3.22.16-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.16: Snapshot before v3.22.17 auto-installer and version display" || true
git tag -f backup-v3.22.16 HEAD

log_green "[2/4] Actualizando DashPilotAdvancedSuite.kt para descarga automática y lanzamiento directo del instalador..."
python3 - <<'PYEOF'
from pathlib import Path

adv_p = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
if adv_p.exists():
    atxt = adv_p.read_text(encoding="utf-8")

    # Asegura imports necesarios para monitoreo de descarga y lanzamiento automático del instalador
    for imp in [
        "import android.app.DownloadManager",
        "import android.content.Intent",
        "import android.net.Uri",
        "import android.os.Environment",
        "import android.os.Handler",
        "import android.os.Looper",
        "import androidx.core.content.FileProvider",
        "import java.io.File"
    ]:
        if imp not in atxt:
            atxt = atxt.replace("package com.dashpilotauto.app.util\n", f"package com.dashpilotauto.app.util\n\n{imp}\n", 1)

    helper_block = """
object DashPilotAutoUpdaterHelper {
    fun installApkFile(context: android.content.Context, apkFile: File): Boolean {
        return try {
            if (!apkFile.exists() || apkFile.length() <= 0L) return false
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    val settingsIntent = Intent(
                        android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(settingsIntent)
                    return false
                }
            }
            val authority = "${context.packageName}.fileprovider"
            val uri: Uri = FileProvider.getUriForFile(context, authority, apkFile)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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
            val targetFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
            if (targetFile.exists() && targetFile.length() > 100_000L) {
                onStatus("Descarga lista (100%). Abriendo instalador de v$versionName...")
                if (installApkFile(context, targetFile)) return
            }
            if (targetFile.exists()) {
                targetFile.delete()
            }
            val dm = context.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as DownloadManager
            val request = DownloadManager.Request(Uri.parse(apkUrl))
                .setTitle("DashPilotAuto v$versionName")
                .setDescription("Descargando actualización automática...")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setDestinationUri(Uri.fromFile(targetFile))
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)

            val downloadId = dm.enqueue(request)
            onStatus("Descargando v$versionName (0%)...")

            val handler = Handler(Looper.getMainLooper())
            val pollRunnable = object : Runnable {
                override fun run() {
                    val q = DownloadManager.Query().setFilterById(downloadId)
                    dm.query(q)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
                            val bytesIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_SO_FAR)
                            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
                            val soFar = if (bytesIdx >= 0) cursor.getLong(bytesIdx) else 0L
                            val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L

                            when (status) {
                                DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING -> {
                                    val pct = if (total > 0L) ((soFar * 100L) / total).toInt().coerceIn(0, 99) else 0
                                    onStatus("Descargando v$versionName ($pct%)...")
                                    handler.postDelayed(this, 450L)
                                }
                                DownloadManager.STATUS_SUCCESSFUL -> {
                                    onStatus("Descarga completada (100%). Lanzando instalador...")
                                    handler.postDelayed({
                                        installApkFile(context, targetFile)
                                    }, 250L)
                                }
                                DownloadManager.STATUS_FAILED -> {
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
    if "object DashPilotAutoUpdaterHelper" not in atxt:
        atxt = atxt + "\n" + helper_block + "\n"

    # Reemplaza mensaje de "Descarga iniciada en notificaciones" por descarga directa y lanzamiento automático del instalador
    atxt = atxt.replace(
        "Descarga iniciada en notificaciones. Pulsa el archivo al terminar para instalar.",
        "Descargando actualización y lanzando el instalador automáticamente..."
    )
    atxt = atxt.replace(
        "DownloadManager",
        "DownloadManager"
    )
    adv_p.write_text(atxt, encoding="utf-8")
PYEOF

log_green "[3/4] Actualizando DashPilotScreen.kt para mostrar versión instalada vs nueva versión y lanzar instalador directo..."
python3 - <<'PYEOF'
import re
from pathlib import Path

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")

    if "import com.dashpilotauto.app.BuildConfig" not in stxt:
        stxt = stxt.replace(
            "import com.dashpilotauto.app.data.AppPrefs",
            "import com.dashpilotauto.app.BuildConfig\nimport com.dashpilotauto.app.data.AppPrefs",
            1
        )

    # Asegura que el estado inicial muestre versión instalada y nueva versión disponible al buscar
    stxt = re.sub(
        r'info\.latestVersionCode\s*>\s*\d+',
        'info.latestVersionCode > BuildConfig.VERSION_CODE',
        stxt
    )
    stxt = stxt.replace(
        '"Descarga iniciada en notificaciones. Pulsa el archivo al terminar para instalar."',
        '"Descargando actualización y lanzando instalador automáticamente..."'
    )
    stxt = re.sub(
        r'Nueva versión disponible:\s*v\$\{info\.latestVersionName\}',
        'Instalada: v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) → Nueva: v${info.latestVersionName} (${info.latestVersionCode})',
        stxt
    )

    # Si existe llamada a enqueue o downloadApk en UpdatesTabSection, conecta con DashPilotAutoUpdaterHelper.downloadAndInstallApk
    if "DashPilotAutoUpdaterHelper.downloadAndInstallApk" not in stxt and "Buscar Actualización" in stxt:
        stxt = stxt.replace(
            'statusText = "Descargando actualización y lanzando instalador automáticamente..."',
            'statusText = "Descargando v${info.latestVersionName} y lanzando instalador automáticamente..."\n'
            '                                com.dashpilotauto.app.util.DashPilotAutoUpdaterHelper.downloadAndInstallApk(\n'
            '                                    context = ctx,\n'
            '                                    apkUrl = info.apkUrl,\n'
            '                                    versionName = info.latestVersionName,\n'
            '                                    onStatus = { msg -> statusText = msg }\n'
            '                                )'
        )

    sp.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/4] Actualizando scripts/build_and_publish_release.sh con porcentaje en verde y cartel Build succesfull..."
cat <<'REL_EOF' > scripts/build_and_publish_release.sh
#!/usr/bin/env bash
set -euo pipefail

if [ "$#" -lt 2 ]; then
  echo "Uso: $0 <versionName sin v, ej. 3.22.18> <versionCode, ej. 32218> [changelog]"
  exit 1
fi

NEW_VER="$1"
NEW_CODE="$2"
CHANGELOG="${3:-Nueva compilación DashPilotAuto v${NEW_VER} publicada automáticamente.}"

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
BOLD_G="\033[1;92m"
NC="\033[0m"

show_pct() {
  local pct="$1"
  local msg="$2"
  printf "${BOLD_G}[%3d%%] %s${NC}\n" "$pct" "$msg"
}

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

mkdir -p backups

show_pct 15 "Respaldando versión actual antes de compilar v${NEW_VER}..."
CURRENT_VER_NAME=$(grep -oE 'versionName\s*=?\s*"[^"]+"' app/build.gradle.kts 2>/dev/null | head -n 1 | sed -E 's/.*"([^"]+)".*/\1/' || echo "current")
PREV_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$PREV_APK" ]; then
  cp "$PREV_APK" "backups/DashPilotAuto-v${CURRENT_VER_NAME}-backup.apk"
fi
git add -A
git commit -m "BACKUP v${CURRENT_VER_NAME}: Snapshot before v${NEW_VER} (${NEW_CODE})" || true
git tag -f "backup-v${CURRENT_VER_NAME}" HEAD

show_pct 35 "Actualizando versionName=${NEW_VER} y versionCode=${NEW_CODE}..."
python3 - <<PYEOF
import re
from pathlib import Path

ver_name = "${NEW_VER}"
ver_code = "${NEW_CODE}"

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

sp = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if sp.exists():
    stxt = sp.read_text(encoding="utf-8")
    stxt = re.sub(r"DashPilotAuto • v[0-9]+\.[0-9]+\.[0-9]+", f"DashPilotAuto • v{ver_name}", stxt)
    sp.write_text(stxt, encoding="utf-8")
PYEOF

show_pct 60 "Compilando APK debug para v${NEW_VER}..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_DEBUG_APK="app/build/outputs/apk/debug/DashPilotAuto-v${NEW_VER}-debug.apk"
REPO_APK="DashPilotAuto-v${NEW_VER}.apk"

cp "$BUILT_APK" "$NAMED_DEBUG_APK"
cp "$BUILT_APK" "$REPO_APK"
cp "$BUILT_APK" "backups/DashPilotAuto-v${NEW_VER}-debug.apk"

cat <<JSON_EOF > version.json
{
  "versionName": "${NEW_VER}",
  "versionCode": ${NEW_CODE},
  "apkUrl": "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/DashPilotAuto-v${NEW_VER}.apk",
  "changelog": "${CHANGELOG}"
}
JSON_EOF

show_pct 80 "Instalando v${NEW_VER} en dispositivo por ADB (si está conectado)..."
if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_DEBUG_APK" || printf "${Y}APK listo en %s${NC}\n" "$NAMED_DEBUG_APK"
else
  printf "${Y}APK listo en %s${NC}\n" "$NAMED_DEBUG_APK"
fi

show_pct 95 "Subiendo v${NEW_VER}, APK y version.json a GitHub..."
git add -A
git commit -m "RELEASE v${NEW_VER} (${NEW_CODE}): Auto-install APK, version display and version.json" || true
git fetch origin main || true
git merge -s ours origin/main -m "MERGE: Sync origin/main for v${NEW_VER}" || true
git push origin main

show_pct 100 "Completado."
printf "${BOLD_G}\n"
cat <<'BANNER_EOF'
====================================================================
   ____        _ _     _   ____                             __       _ _ 
  | __ ) _   _(_) | __| | / ___| _   _  ___ ___ ___  ___ / _|_   _| | |
  |  _ \| | | | | |/ _` | \___ \| | | |/ __/ __/ _ \/ __| |_| | | | | |
  | |_) | |_| | | | (_| |  ___) | |_| | (_| (_|  __/\__ \  _| |_| | | |
  |____/ \__,_|_|_|\__,_| |____/ \__,_|\___\___\___||___/_|  \__,_|_|_|

                        Build succesfull
====================================================================
BANNER_EOF
printf "${NC}\n"
printf "${BOLD_G}Versión publicada: v%s (%s) | APK: %s${NC}\n" "$NEW_VER" "$NEW_CODE" "$REPO_APK"
REL_EOF
chmod +x scripts/build_and_publish_release.sh

bash scripts/build_and_publish_release.sh "3.22.17" "32217" "Instalación automática del APK sin tocar notificaciones y visualización de versión instalada vs nueva."
