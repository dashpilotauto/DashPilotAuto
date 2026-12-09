#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y reordenando RequiredPermissionsSetupCard debajo del círculo de encendido (*)..."
git add -A
git commit -m "BACKUP before v3.23.29 move RequiredPermissionsSetupCard below power circle and validate real permissions" || true

python3 - <<'PYEOF'
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = screen_path.read_text(encoding="utf-8")

# 1. Mover RequiredPermissionsSetupCard debajo de CenteredMasterCircleSwitch en AppMenuTab.INICIO
old_inicio_order = """            AppMenuTab.INICIO -> {
                item { RequiredPermissionsSetupCard(theme) }
                item {
                    CenteredMasterCircleSwitch(
                        theme = theme,
                        isActive = masterActive,
                        onToggleMaster = { nextActive ->
                            AppPrefs.setMasterAppActive(context, nextActive)
                            if (!nextActive) {
                                onToggleBubbleService(false)
                            }
                        }
                    )
                }"""

new_inicio_order = """            AppMenuTab.INICIO -> {
                item {
                    CenteredMasterCircleSwitch(
                        theme = theme,
                        isActive = masterActive,
                        onToggleMaster = { nextActive ->
                            AppPrefs.setMasterAppActive(context, nextActive)
                            if (!nextActive) {
                                onToggleBubbleService(false)
                            }
                        }
                    )
                }
                item { RequiredPermissionsSetupCard(theme) }"""

assert old_inicio_order in txt, "No se encontró old_inicio_order en DashPilotScreen.kt"
txt = txt.replace(old_inicio_order, new_inicio_order, 1)

# 2. Reemplazar RequiredPermissionsSetupCard con validación real en ON_RESUME, estado detallado y ejecución confiable
start_marker = "@Composable\nprivate fun RequiredPermissionsSetupCard(theme: AppThemeStyle) {"
end_marker = "@Composable\nprivate fun ScrollableOrganizedMenu("

assert start_marker in txt, "No se encontró start_marker de RequiredPermissionsSetupCard"
assert end_marker in txt, "No se encontró end_marker de ScrollableOrganizedMenu"

s_idx = txt.index(start_marker)
e_idx = txt.index(end_marker)

new_perm_card = """@Composable
private fun RequiredPermissionsSetupCard(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                refreshTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val accessibilityOk = remember(refreshTick) {
        val enabledSecure = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        val secureMatch = enabledSecure.split(':').any {
            it.contains(context.packageName, ignoreCase = true)
        }
        val am = context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager
        val managerMatch = am?.getEnabledAccessibilityServiceList(android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            ?.any { it.resolveInfo?.serviceInfo?.packageName == context.packageName } == true
        secureMatch || managerMatch
    }
    val overlayOk = remember(refreshTick) { android.provider.Settings.canDrawOverlays(context) }
    val micOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val locOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val camOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(refreshTick) {
        val runtimeGranted = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
        runtimeGranted && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    val permStatusList = remember(accessibilityOk, overlayOk, micOk, locOk, camOk, notifOk) {
        listOf(
            "1. Accesibilidad (Auto-lectura y clics)" to accessibilityOk,
            "2. Superposición (Burbuja flotante)" to overlayOk,
            "3. Micrófono (Comandos de voz)" to micOk,
            "4. Ubicación GPS (Zonas y millas)" to locOk,
            "5. Cámara (Fotos de evidencia)" to camOk,
            "6. Notificaciones (Alertas en vivo)" to notifOk
        )
    }

    val totalGranted = permStatusList.count { it.second }
    val allReady = totalGranted == permStatusList.size

    fun openAppDetailsSettings() {
        try {
            val intent = android.content.Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${context.packageName}")
            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
    }

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
        border = androidx.compose.foundation.BorderStroke(
            1.4.dp,
            if (allReady) Color(0xFF22C55E) else Color(0xFFF59E0B)
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (allReady) "Permisos del Sistema: Completos" else "Permisos Obligatorios",
                            color = if (allReady) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = " *",
                            color = Color(0xFFEF4444),
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = "$totalGranted / ${permStatusList.size} activos • Desliza hacia abajo para revisar",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
                androidx.compose.material3.TextButton(onClick = { refreshTick++ }) {
                    Text("Verificar", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                permStatusList.forEach { (label, granted) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF111C2E), androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            softWrap = false
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (granted) "ACTIVO" else "FALTA",
                                color = if (granted) Color(0xFF4ADE80) else Color(0xFFFCA5A5),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (!granted) {
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            if (!allReady) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!accessibilityOk) {
                        androidx.compose.material3.Button(
                            onClick = {
                                try {
                                    context.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                    openAppDetailsSettings()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2563EB),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Activar Accesibilidad *", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                    if (!overlayOk) {
                        androidx.compose.material3.Button(
                            onClick = {
                                try {
                                    context.startActivity(
                                        android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:${context.packageName}")
                                        ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                } catch (_: Exception) {
                                    openAppDetailsSettings()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0EA5E9),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("Activar Burbuja *", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) }
                    }
                }

                if (!micOk || !locOk || !camOk || !notifOk) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.Button(
                            onClick = {
                                val req = buildList {
                                    if (!micOk) add(android.Manifest.permission.RECORD_AUDIO)
                                    if (!locOk) {
                                        add(android.Manifest.permission.ACCESS_FINE_LOCATION)
                                        add(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                                    }
                                    if (!camOk) add(android.Manifest.permission.CAMERA)
                                    if (!notifOk && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                        add(android.Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }.toTypedArray()
                                if (req.isNotEmpty()) {
                                    runtimePermLauncher.launch(req)
                                } else {
                                    openAppDetailsSettings()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF10B981),
                                contentColor = Color(0xFF0F172A)
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Text("Conceder Permisos *", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                        androidx.compose.material3.OutlinedButton(
                            onClick = { openAppDetailsSettings() },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Ajustes App *", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

"""

txt = txt[:s_idx] + new_perm_card + txt[e_idx:]
screen_path.write_text(txt, encoding="utf-8")
print("OK: RequiredPermissionsSetupCard movido debajo del círculo y actualizado con estado real en tiempo real.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32329_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.29 (32329)..."
bash scripts/build_and_publish_release.sh "3.23.29" "32329" "Cuadro de permisos obligatorios ubicado debajo del botón circular de encendido, con estado real (ACTIVO / FALTA *) y actualización automática al volver de Ajustes."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.29 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
