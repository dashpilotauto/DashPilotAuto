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

echo -e "${CYAN}1/5 Actualizando AppUpdateManager con notificación en barra de estado y contraste adaptativo...${RESET}"
mkdir -p app/src/main/java/com/dashpilotauto/app/update
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt
package com.dashpilotauto.app.update

import android.Manifest
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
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
    private const val KEY_NOTIFIED_CODE = "notified_version_code"
    private const val CHANNEL_ID = "dashpilot_updates_channel"
    private const val NOTIFICATION_ID = 9039

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorStarted = false

    private val _availableUpdate = MutableStateFlow<RemoteUpdateInfo?>(null)
    val availableUpdate: StateFlow<RemoteUpdateInfo?> = _availableUpdate

    private val _isChecking = MutableStateFlow(false)
    val isChecking: StateFlow<Boolean> = _isChecking

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    fun startBackgroundMonitor(context: Context) {
        if (monitorStarted) return
        monitorStarted = true
        val appCtx = context.applicationContext
        bgScope.launch {
            while (isActive) {
                checkForUpdates(appCtx, manualTrigger = false)
                delay(15 * 60 * 1000L) // Comprueba cada 15 minutos en segundo plano
            }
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
                    showSystemNotification(context, info)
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

    private fun showSystemNotification(context: Context, info: RemoteUpdateInfo) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_NOTIFIED_CODE, -1) == info.versionCode) return

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Actualizaciones de DashPilotAuto",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifica cuando hay una nueva versión disponible en GitHub"
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_update_tab", true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            info.versionCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Nueva actualización DashPilotAuto v${info.versionName}")
            .setContentText("Build ${info.versionCode} listo. Toca para descargar e instalar automáticamente.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                "Nueva versión v${info.versionName} (Build ${info.versionCode}). ${info.releaseNotes}"
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        prefs.edit().putInt(KEY_NOTIFIED_CODE, info.versionCode).apply()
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _statusMessage.value = "Activa 'Instalar aplicaciones desconocidas' para DashPilotAuto y vuelve a pulsar Actualizar."
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(permIntent)
            return
        }

        _statusMessage.value = "Descargando v${info.versionName} en segundo plano..."
        val fileName = "DashPilotAuto-v${info.versionName}.apk"
        val destFile = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName)
        if (destFile.exists()) destFile.delete()

        val request = DownloadManager.Request(Uri.parse(info.downloadUrl))
            .setTitle("DashPilotAuto v${info.versionName}")
            .setDescription("Descargando actualización automática...")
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
                    _statusMessage.value = "Descarga completa. Abriendo instalador..."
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
    Surface(
        color = Color(0xFF00E676),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.clickable { onNavigateToUpdateTab() }
    ) {
        Text(
            text = "NUEVA ACTUALIZACIÓN v${info.versionName}",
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
    val status by AppUpdateManager.statusMessage.collectAsState()
    val (installedCode, installedName) = remember { AppUpdateManager.getInstalledVersion(context) }

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1A222D) else Color.White

    // Herramientas rápidas del diario del driver integradas en la misma pantalla
    var shiftMiles by remember { mutableStateOf("") }
    var shiftEarnings by remember { mutableStateOf("") }
    var gasPrice by remember { mutableStateOf("2.89") }
    var mpg by remember { mutableStateOf("32") }
    var shiftNote by remember { mutableStateOf("") }

    val milesVal = shiftMiles.toDoubleOrNull() ?: 0.0
    val earnVal = shiftEarnings.toDoubleOrNull() ?: 0.0
    val gasVal = gasPrice.toDoubleOrNull() ?: 2.89
    val mpgVal = (mpg.toDoubleOrNull() ?: 32.0).coerceAtLeast(1.0)
    val fuelCost = (milesVal / mpgVal) * gasVal
    val taxDeduction = milesVal * 0.70 // Deducción estándar IRS por milla
    val netProfit = earnVal - fuelCost
    val dollarPerMile = if (milesVal > 0.0) earnVal / milesVal else 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Actualizaciones y Centro de Control",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Versión instalada: v$installedName (Build $installedCode)",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = subColor
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { scope.launch { AppUpdateManager.checkForUpdates(context, manualTrigger = true) } },
                enabled = !checking,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
            ) {
                Text(
                    text = if (checking) "Comprobando..." else "Buscar actualizaciones",
                    color = Color.Black,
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
            Text(
                text = it,
                color = Color(0xFF00A859),
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }

        update?.let { info ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF14241B)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Nueva versión disponible: v${info.versionName} (Build ${info.versionCode})",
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
                            Text("Descargar e Instalar", color = Color.Black, fontWeight = FontWeight.Bold)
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

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // Diario rápido del Driver: Ganancia Neta, Gasolina, Millas IRS y Bitácora
        Text(
            text = "Diario del Driver (Turno, Gasolina y Deducción IRS)",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shiftEarnings,
                        onValueChange = { shiftEarnings = it },
                        label = { Text("Ganado ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = shiftMiles,
                        onValueChange = { shiftMiles = it },
                        label = { Text("Millas") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = gasPrice,
                        onValueChange = { gasPrice = it },
                        label = { Text("Galón ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mpg,
                        onValueChange = { mpg = it },
                        label = { Text("MPG Auto") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = shiftNote,
                    onValueChange = { shiftNote = it },
                    label = { Text("Nota de turno (zona, tráfico, espera, incidente)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = String.format(
                        "Ratio: $%.2f/mi • Gasolina: -$%.2f • Neto real: $%.2f • Deducción IRS: $%.2f",
                        dollarPerMile, fuelCost, netProfit, taxDeduction
                    ),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color(0xFF00A859)
                )
            }
        }

        Spacer(modifier = Modifier.height(80.dp).navigationBarsPadding())
    }
}
KTEOF

echo -e "${CYAN}2/5 Corrigiendo cabecera (Build 15 -> BuildConfig.VERSION_CODE) y activando monitor en segundo plano...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

# Asegurar permiso POST_NOTIFICATIONS en AndroidManifest.xml
manifest = Path("app/src/main/AndroidManifest.xml")
if manifest.exists():
    mtxt = manifest.read_text(encoding="utf-8")
    if "android.permission.POST_NOTIFICATIONS" not in mtxt:
        mtxt = mtxt.replace(
            "<application",
            '    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />\n\n    <application',
            1
        )
        manifest.write_text(mtxt, encoding="utf-8")

# Corregir cualquier rastro de Build 15 o v0.2.4 en DashPilotScreen.kt y habilitar monitor BG
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    stxt = re.sub(r'\(Build\s*15\)', '(Build ${BuildConfig.VERSION_CODE})', stxt)
    stxt = stxt.replace('Build 15', 'Build ${BuildConfig.VERSION_CODE}')
    stxt = stxt.replace(
        'AppUpdateManager.checkForUpdates(updateCtx, manualTrigger = false)',
        'AppUpdateManager.startBackgroundMonitor(updateCtx)\n        AppUpdateManager.checkForUpdates(updateCtx, manualTrigger = false)'
    )
    screen.write_text(stxt, encoding="utf-8")

# Iniciar monitor también desde DashPilotAccessibilityService o MainActivity si existe
for rel in [
    "app/src/main/java/com/dashpilotauto/app/MainActivity.kt",
    "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt",
]:
    p = Path(rel)
    if p.exists():
        ptxt = p.read_text(encoding="utf-8")
        if "AppUpdateManager.startBackgroundMonitor" not in ptxt and "onCreate(" in ptxt:
            if "import com.dashpilotauto.app.update.AppUpdateManager" not in ptxt:
                ptxt = ptxt.replace("\nimport ", "\nimport com.dashpilotauto.app.update.AppUpdateManager\nimport ", 1)
            ptxt = re.sub(
                r'(super\.onCreate\([^\)]*\))',
                r'\1\n        AppUpdateManager.startBackgroundMonitor(this)',
                ptxt,
                count=1
            )
            p.write_text(ptxt, encoding="utf-8")
PYEOF

echo -e "${CYAN}3/5 Subiendo versión a v0.3.9 (Build 33) para disparar prueba real de actualización...${RESET}"
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\133/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.9\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 33,
  "versionName": "0.3.9",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.9/app-debug.apk",
  "releaseNotes": "v0.3.9 (Build 33): Corrige Build en cabecera, mejora contraste en Actualización, añade notificaciones en barra de estado y Diario del Driver (millas IRS, gasolina y ganancia neta)."
}
JSONEOF

echo -e "${CYAN}4/5 Compilando APK v0.3.9 con barra de progreso verde...${RESET}"
LOG_FILE="/tmp/dashpilot_v039.log"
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

echo -e "${CYAN}5/5 Publicando Release v0.3.9 en GitHub y verificando...${RESET}"
git add -A
git commit -m "Release v0.3.9 (Build 33): fix header build, adaptive contrast, system update notifications, and Driver Journal" || true
git push origin main

gh release create "v0.3.9" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.9 (Build 33)" \
  --notes "Corrige Build en cabecera, mejora contraste en pestaña Actualización, añade notificación en barra de estado y Diario del Driver."

sleep 3
bash scripts/verify_release.sh "v0.3.9"
