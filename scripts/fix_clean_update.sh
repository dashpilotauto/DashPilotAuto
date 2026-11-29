set -euo pipefail

export PATH="$HOME/.local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

GREEN="\033[1;32m"
CYAN="\033[1;36m"
RED="\033[1;31m"
RESET="\033[0m"

draw_bar() {
  local pct="$1"
  local label="$2"
  local width=28
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  for ((i=0; i<filled; i++)); do done_str="${done_str}#"; done
  for ((i=0; i<empty; i++)); do todo_str="${todo_str}-"; done
  printf "\r${GREEN}[%s${RESET}\033[0;90m%s${RESET}${GREEN}] %3d%%${RESET} %s" "$done_str" "$todo_str" "$pct" "$label"
}

echo -e "${CYAN}1/4 Restaurando archivos modificados y creando paquete com.dashpilotauto.app.update...${RESET}"
git checkout -- app/src/main/java/ 2>/dev/null || true

mkdir -p app/src/main/java/com/dashpilotauto/app/update
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt
package com.dashpilotauto.app.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class RemoteUpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String
)

object AppUpdateManager {
    private const val VERSION_JSON_URL =
        "https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
    private const val PREFS_NAME = "dashpilot_update_prefs"
    private const val KEY_SKIPPED_CODE = "skipped_version_code"

    private val _availableUpdate = MutableStateFlow<RemoteUpdateInfo?>(null)
    val availableUpdate: StateFlow<RemoteUpdateInfo?> = _availableUpdate

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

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
        _isChecking.value = true
        if (manualTrigger) _statusMessage.value = "Comprobando actualizaciones en GitHub..."
        try {
            val info = withContext(Dispatchers.IO) {
                val url = URL("$VERSION_JSON_URL?t=${System.currentTimeMillis()}")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    requestMethod = "GET"
                }
                if (conn.responseCode == 200) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)
                    RemoteUpdateInfo(
                        versionCode = json.optInt("versionCode", 0),
                        versionName = json.optString("versionName", ""),
                        downloadUrl = json.optString("downloadUrl", ""),
                        releaseNotes = json.optString("releaseNotes", "")
                    )
                } else {
                    null
                }
            }

            val (installedCode, installedName) = getInstalledVersion(context)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val skippedCode = prefs.getInt(KEY_SKIPPED_CODE, -1)

            if (info != null && info.versionCode > installedCode) {
                if (manualTrigger || info.versionCode != skippedCode) {
                    _availableUpdate.value = info
                    _statusMessage.value = "Nueva versión disponible: v${info.versionName} (Build ${info.versionCode})"
                } else {
                    _availableUpdate.value = null
                }
            } else {
                _availableUpdate.value = null
                if (manualTrigger) {
                    _statusMessage.value = "Ya está actualizada (v$installedName - Build $installedCode)"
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

    fun skipUpdate(context: Context, versionCode: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SKIPPED_CODE, versionCode)
            .apply()
        _availableUpdate.value = null
        _statusMessage.value = "Actualización omitida."
    }

    fun downloadAndInstall(context: Context, info: RemoteUpdateInfo) {
        if (info.downloadUrl.isBlank()) return
        _statusMessage.value = "Descargando v${info.versionName}..."
        val fileName = "DashPilotAuto-v${info.versionName}.apk"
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

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id == downloadId) {
                    try { ctx.unregisterReceiver(this) } catch (_: Exception) {}
                    installApk(ctx, destFile)
                }
            }
        }
        ContextCompat.registerReceiver(
            context.applicationContext,
            receiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED
        )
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
    Box(
        modifier = Modifier
            .background(Color(0xFF00E676), RoundedCornerShape(8.dp))
            .clickable { onNavigateToUpdateTab() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = "NUEVA ACTUALIZACIÓN v${info.versionName}",
            color = Color.Black,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun UpdateTabScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val update by AppUpdateManager.availableUpdate.collectAsState()
    val checking by AppUpdateManager.isChecking.collectAsState()
    val status by AppUpdateManager.statusMessage.collectAsState()
    val (installedCode, installedName) = remember { AppUpdateManager.getInstalledVersion(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Actualizaciones de DashPilotAuto",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Versión instalada: v$installedName (Build $installedCode)",
            fontSize = 14.sp,
            color = Color(0xFFB0BEC5)
        )

        Button(
            onClick = { scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true) } },
            enabled = !checking,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
        ) {
            Text(
                text = if (checking) "Comprobando..." else "Buscar actualizaciones ahora",
                color = Color.Black,
                fontWeight = FontWeight.Bold
            )
        }

        status?.let {
            Text(text = it, color = Color(0xFF00E676), fontSize = 13.sp)
        }

        update?.let { info ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1A222D)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nueva versión v${info.versionName} (Build ${info.versionCode})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = Color(0xFF00E676)
                    )
                    if (info.releaseNotes.isNotBlank()) {
                        Text(text = info.releaseNotes, color = Color.White, fontSize = 13.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { AppUpdateManager.downloadAndInstall(context, info) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                        ) {
                            Text("Actualizar", color = Color.Black, fontWeight = FontWeight.Bold)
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
        Spacer(modifier = Modifier.height(72.dp).navigationBarsPadding())
    }
}
KTEOF

echo -e "${CYAN}2/4 Conectando versión real, tag y pestaña Actualización en UI...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. Actualizar DashPilotStateHolder.kt y DashPilotStorage.kt sin usar @Composable
for rel in [
    "app/src/main/java/com/dashpilotauto/app/data/DashPilotStateHolder.kt",
    "app/src/main/java/com/dashpilotauto/app/data/DashPilotStorage.kt",
]:
    p = Path(rel)
    if p.exists():
        txt = p.read_text(encoding="utf-8")
        if "import com.dashpilotauto.app.BuildConfig" not in txt:
            txt = txt.replace("package com.dashpilotauto.app.data", "package com.dashpilotauto.app.data\n\nimport com.dashpilotauto.app.BuildConfig", 1)
        txt = txt.replace('"v0.2.4"', '"v${BuildConfig.VERSION_NAME}"')
        txt = txt.replace('Build 15', 'Build ${BuildConfig.VERSION_CODE}')
        p.write_text(txt, encoding="utf-8")

# 2. Actualizar DashPilotScreen.kt (pestaña Actualización, versión en cabecera, tag y padding inferior)
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")
    imports = [
        "import androidx.compose.runtime.LaunchedEffect",
        "import androidx.compose.ui.platform.LocalContext",
        "import com.dashpilotauto.app.BuildConfig",
        "import com.dashpilotauto.app.update.AppUpdateManager",
        "import com.dashpilotauto.app.update.NewUpdateAlertTag",
        "import com.dashpilotauto.app.update.UpdateTabScreen",
    ]
    for imp in imports:
        if imp not in txt:
            txt = txt.replace("package com.dashpilotauto.app.ui", f"package com.dashpilotauto.app.ui\n{imp}", 1)

    txt = txt.replace('"v0.2.4"', '"v${BuildConfig.VERSION_NAME}"')
    txt = txt.replace('v0.2.4 (Build 15)', 'v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})')
    txt = txt.replace('Build 15', 'Build ${BuildConfig.VERSION_CODE}')

    if '"ChangeLog"' in txt and '"Actualización"' not in txt:
        txt = txt.replace('"ChangeLog"', '"ChangeLog",\n        "Actualización"', 1)

    if '8 -> ChangeLogTab(' in txt and '9 -> UpdateTabScreen()' not in txt:
        txt = re.sub(
            r'(8\s*->\s*ChangeLogTab\([^\)]*\))',
            r'\1\n            9 -> UpdateTabScreen()',
            txt,
            count=1
        )

    if "AppUpdateManager.checkForUpdates" not in txt:
        txt = re.sub(
            r'(@Composable\s+fun\s+DashPilotScreen\s*\([^\)]*\)\s*\{)',
            r'\1\n    val updateCtx = LocalContext.current\n    LaunchedEffect(Unit) { AppUpdateManager.checkForUpdates(updateCtx, manualTrigger = false) }',
            txt,
            count=1
        )

    if "NewUpdateAlertTag(" not in txt and "Samsung One UI 9" in txt:
        txt = txt.replace(
            'Samsung One UI 9"',
            'Samsung One UI 9"\n                    NewUpdateAlertTag(onNavigateToUpdateTab = { selectedTab = 9 })',
            1
        )

    screen.write_text(txt, encoding="utf-8")
PYEOF

echo -e "${CYAN}3/4 Compilando APK con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_clean_fix.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_bar "$pct" "Iniciando compilación..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_bar 100 "BUILD SUCCESSFUL"
  echo ""
else
  draw_bar "$pct" "BUILD FAILED"
  echo -e "\n${RED}Error de compilación:${RESET}"
  tail -n 30 "$LOG_FILE"
  exit 1
fi

echo -e "${CYAN}4/4 Subiendo cambios a GitHub...${RESET}"
git add -A
git commit -m "Implement com.dashpilotauto.app.update, dynamic BuildConfig version, and Actualización tab" || true
git push origin main
