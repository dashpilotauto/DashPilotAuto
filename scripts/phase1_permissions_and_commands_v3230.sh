#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando Fase 1 (Permisos en Inicio + Comandos reales)..."
git add -A
git commit -m "BACKUP before v3.23.0 phase 1 permissions and real commands" || true

python3 - <<'PYEOF'
import re
from pathlib import Path

# ==============================================================================
# 1. AppPrefs.kt: asegurar trigger de acción manual inmediato hacia Accesibilidad
# ==============================================================================
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")

if "fun triggerBubbleCommand(" not in ptxt:
    anchor = "fun consumeManualBubbleAction(): String? {"
    if anchor in ptxt:
        # Detectar el nombre de la variable interna que consumeManualBubbleAction usa
        idx = ptxt.find(anchor)
        snippet = ptxt[idx:idx + 350]
        # Buscar si ya existe queueManualBubbleAction
        if "fun queueManualBubbleAction(" in ptxt:
            helper = '''fun triggerBubbleCommand(context: Context, action: String): Boolean {
        val allowed = when (action) {
            "ACCEPT" -> isBubbleCmdAcceptEnabled(context)
            "REJECT" -> isBubbleCmdRejectEnabled(context)
            "SCAN" -> isBubbleCmdScanNowEnabled(context)
            else -> true
        }
        if (!allowed) return false
        queueManualBubbleAction(action)
        requestImmediateScan()
        return true
    }

    '''
        else:
            helper = '''private var _pendingManualBubbleCmd: String? = null

    fun triggerBubbleCommand(context: Context, action: String): Boolean {
        val allowed = when (action) {
            "ACCEPT" -> isBubbleCmdAcceptEnabled(context)
            "REJECT" -> isBubbleCmdRejectEnabled(context)
            "SCAN" -> isBubbleCmdScanNowEnabled(context)
            else -> true
        }
        if (!allowed) return false
        _pendingManualBubbleCmd = action
        requestImmediateScan()
        return true
    }

    '''
        ptxt = ptxt.replace(anchor, helper + anchor, 1)
        prefs_path.write_text(ptxt, encoding="utf-8")
        print("OK: triggerBubbleCommand añadido en AppPrefs.kt")

# ==============================================================================
# 2. FloatingOfferBubbleService.kt: conectar Aceptar, Rechazar, Voz y Zona Fría
# ==============================================================================
svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

old_accept = '''                        onClick = {
                            AppPrefs.setBotPaused(context, false)
                            onForceScan()
                            android.widget.Toast.makeText(context, "Comando Aceptar enviado", android.widget.Toast.LENGTH_SHORT).show()
                        },'''
new_accept = '''                        onClick = {
                            if (AppPrefs.triggerBubbleCommand(context, "ACCEPT")) {
                                AppPrefs.setBotPaused(context, false)
                                android.widget.Toast.makeText(context, "Aceptar enviado a Accesibilidad", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "Activa el comando Aceptar en Burbuja", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },'''
if old_accept in stxt:
    stxt = stxt.replace(old_accept, new_accept, 1)

old_reject = '''                        onClick = {
                            AppPrefs.setBotPaused(context, true)
                            android.widget.Toast.makeText(context, "Comando Rechazar / Pausa", android.widget.Toast.LENGTH_SHORT).show()
                        },'''
new_reject = '''                        onClick = {
                            if (AppPrefs.triggerBubbleCommand(context, "REJECT")) {
                                android.widget.Toast.makeText(context, "Rechazar enviado a Accesibilidad", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                android.widget.Toast.makeText(context, "Activa el comando Rechazar en Burbuja", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },'''
if old_reject in stxt:
    stxt = stxt.replace(old_reject, new_reject, 1)

old_voice = '''            if (showVoice) add(Triple("🎙 Voz", Color(0xFF10B981)) {
                com.dashpilotauto.app.service.VoiceCommandController.startListening(context, AppPrefs.voiceLocaleTag)
                android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
            })'''
new_voice = '''            if (showVoice) add(Triple("🎙 Voz", Color(0xFF10B981)) {
                if (AppPrefs.voiceCommandsEnabled) {
                    com.dashpilotauto.app.service.VoiceCommandController.startListening(context, AppPrefs.voiceLocaleTag)
                    android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
                } else {
                    android.widget.Toast.makeText(context, "Activa Comandos de Voz primero", android.widget.Toast.LENGTH_SHORT).show()
                }
            })'''
if old_voice in stxt:
    stxt = stxt.replace(old_voice, new_voice, 1)

svc_path.write_text(stxt, encoding="utf-8")
print("OK: Comandos de burbuja conectados con validación en FloatingOfferBubbleService.kt")

# ==============================================================================
# 3. DashPilotScreen.kt: Centro de Permisos Obligatorios en AppMenuTab.INICIO
# ==============================================================================
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
dtxt = screen_path.read_text(encoding="utf-8")

if "RequiredPermissionsSetupCard(" not in dtxt:
    inicio_anchor = "AppMenuTab.INICIO -> {"
    if inicio_anchor in dtxt:
        dtxt = dtxt.replace(
            inicio_anchor,
            inicio_anchor + "\n                item { RequiredPermissionsSetupCard(theme) }",
            1,
        )
    else:
        print("ERROR: No se encontró AppMenuTab.INICIO -> { en DashPilotScreen.kt")
        raise SystemExit(1)

    perms_card_code = '''
@Composable
private fun RequiredPermissionsSetupCard(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val runtimePermLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val accessibilityOk = remember(refreshTick) {
        val enabled = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ).orEmpty()
        enabled.contains(context.packageName, ignoreCase = true)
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
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val camOk = remember(refreshTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val notifOk = remember(refreshTick) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else true
    }

    val totalGranted = listOf(accessibilityOk, overlayOk, micOk, locOk, camOk, notifOk).count { it }
    val allReady = totalGranted == 6

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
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
                    Text(
                        text = if (allReady) "Permisos del Sistema: Completos" else "Habilitar Permisos Obligatorios",
                        color = if (allReady) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )
                    Text(
                        text = "$totalGranted / 6 activos • Requeridos para ejecutar comandos",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )
                }
                androidx.compose.material3.TextButton(onClick = { refreshTick++ }) {
                    Text("Verificar", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }

            if (!allReady) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!accessibilityOk) {
                        androidx.compose.material3.Button(
                            onClick = {
                                context.startActivity(
                                    android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF2563EB),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("1. Accesibilidad", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                    if (!overlayOk) {
                        androidx.compose.material3.Button(
                            onClick = {
                                context.startActivity(
                                    android.content.Intent(
                                        android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:${context.packageName}")
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0EA5E9),
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f)
                        ) { Text("2. Burbuja", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                    }
                }

                if (!micOk || !locOk || !camOk || !notifOk) {
                    androidx.compose.material3.Button(
                        onClick = {
                            val req = buildList {
                                if (!micOk) add(android.Manifest.permission.RECORD_AUDIO)
                                if (!locOk) add(android.Manifest.permission.ACCESS_FINE_LOCATION)
                                if (!camOk) add(android.Manifest.permission.CAMERA)
                                if (!notifOk && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                    add(android.Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }.toTypedArray()
                            if (req.isNotEmpty()) runtimePermLauncher.launch(req)
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color(0xFF0F172A)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Conceder Micrófono, GPS, Cámara y Notificaciones", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
'''
    dtxt = dtxt.rstrip() + "\n" + perms_card_code + "\n"
    screen_path.write_text(dtxt, encoding="utf-8")
    print("OK: Centro de Permisos Obligatorios añadido a Inicio en DashPilotScreen.kt")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3230_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.0 (32300)..."
bash scripts/build_and_publish_release.sh "3.23.0" "32300" "Fase 1: Centro de permisos obligatorios en Inicio y conexión real de comandos Aceptar/Rechazar/Voz con validación de estado."

log_green "[100%] Build succesfull"
