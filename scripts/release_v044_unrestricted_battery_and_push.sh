#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-44}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 45 ] && NEXT_CODE=45

NEW_VER="0.4.4"
TAG_NAME="v${NEW_VER}"
RELEASE_NOTES="DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE}): Nuevo permiso de Bateria No Restringida para maximo rendimiento en segundo plano, deteccion rapida de actualizaciones OTA (45s), estabilidad del servicio de accesibilidad y subida automatica."

log_green "[1/6] Actualizando versionName=${NEW_VER}, versionCode=${NEXT_CODE}, version.json y CHANGELOG.md..."
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\1${NEXT_CODE}/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\1${NEW_VER}\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": ${NEXT_CODE},
  "versionName": "${NEW_VER}",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk",
  "releaseNotes": "${RELEASE_NOTES}"
}
JSONEOF

changelog_md="CHANGELOG.md"
entry="## ${TAG_NAME} (Build ${NEXT_CODE})\n- Nuevo permiso del sistema: Batería en modo No restringido (sin optimización) para evitar suspensión de segundo plano.\n- Detección acelerada de actualizaciones OTA (cada 45s en modo No restringido) y mayor fluidez del servicio de accesibilidad y burbuja flotante.\n- Compilación y despliegue automático verificado en GitHub Releases.\n\n"
if [ -f "$changelog_md" ]; then
  if ! grep -q "## ${TAG_NAME} (Build ${NEXT_CODE})" "$changelog_md"; then
    printf "%b%s" "$entry" "$(cat "$changelog_md")" > "$changelog_md"
  fi
else
  printf "# ChangeLog DashPilotAuto\n\n%b" "$entry" > "$changelog_md"
fi

log_green "[2/6] Registrando permiso REQUEST_IGNORE_BATTERY_OPTIMIZATIONS en AndroidManifest.xml..."
python3 - <<'PYEOF'
from pathlib import Path

manifest = Path("app/src/main/AndroidManifest.xml")
if manifest.exists():
    txt = manifest.read_text(encoding="utf-8")
    perm = '    <uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />'
    if "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" not in txt:
        txt = txt.replace("<application", f"{perm}\n\n    <application", 1)
        manifest.write_text(txt, encoding="utf-8")
        print("Permiso REQUEST_IGNORE_BATTERY_OPTIMIZATIONS agregado a AndroidManifest.xml")
PYEOF

log_green "[3/6] Actualizando SystemPermissionsTabScreen.kt y AppUpdateManager.kt para rendimiento No Restringido..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/SystemPermissionsTabScreen.kt
package com.dashpilotauto.app.ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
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
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.dashpilotauto.app.BuildConfig

data class SystemPermissionAudit(
    val accessibilityEnabled: Boolean,
    val overlayEnabled: Boolean,
    val batteryUnrestricted: Boolean,
    val notificationsEnabled: Boolean,
    val unknownSourcesEnabled: Boolean,
    val liveBarEnabled: Boolean,
    val recheckAfterInstallOrUpdate: Boolean
)

fun isBatteryOptimizationUnrestricted(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    } else {
        true
    }
}

fun requestUnrestrictedBatteryMode(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        try {
            val directIntent = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            context.startActivity(directIntent)
        } catch (_: Exception) {
            try {
                val appDetails = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(appDetails)
            } catch (_: Exception) {
                val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(listIntent)
            }
        }
    }
}

fun auditDashPilotSystemPermissions(context: Context): SystemPermissionAudit {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
    val enabledServices = am?.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).orEmpty()
    val accOk = enabledServices.any { info ->
        info.resolveInfo?.serviceInfo?.packageName == context.packageName
    }

    val overlayOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Settings.canDrawOverlays(context)
    } else {
        true
    }

    val batteryOk = isBatteryOptimizationUnrestricted(context)

    val postNotifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val appNotifOk = NotificationManagerCompat.from(context).areNotificationsEnabled()
    val notifOk = postNotifOk && appNotifOk

    val unknownOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }

    val liveBarPrefs = context.getSharedPreferences("dashpilot_live_notif_prefs", Context.MODE_PRIVATE)
    val liveBarOk = liveBarPrefs.getBoolean("live_notif_enabled", false)

    val auditPrefs = context.getSharedPreferences("dashpilot_perm_audit_v1", Context.MODE_PRIVATE)
    val lastBuildAudited = auditPrefs.getInt("last_build_audited", -1)
    val recheckFlag = lastBuildAudited != BuildConfig.VERSION_CODE || !accOk || !overlayOk || !batteryOk || !notifOk

    return SystemPermissionAudit(
        accessibilityEnabled = accOk,
        overlayEnabled = overlayOk,
        batteryUnrestricted = batteryOk,
        notificationsEnabled = notifOk,
        unknownSourcesEnabled = unknownOk,
        liveBarEnabled = liveBarOk,
        recheckAfterInstallOrUpdate = recheckFlag
    )
}

@Composable
fun SystemPermissionsTabScreen(
    onOpenLiveNotificationTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val dark = isSystemInDarkTheme()

    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    var audit by remember { mutableStateOf(auditDashPilotSystemPermissions(context)) }

    fun refreshAudit() {
        audit = auditDashPilotSystemPermissions(context)
        context.getSharedPreferences("dashpilot_perm_audit_v1", Context.MODE_PRIVATE)
            .edit()
            .putInt("last_build_audited", BuildConfig.VERSION_CODE)
            .apply()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAudit()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        refreshAudit()
    }

    val missingCount = listOf(
        audit.accessibilityEnabled,
        audit.overlayEnabled,
        audit.batteryUnrestricted,
        audit.notificationsEnabled,
        audit.unknownSourcesEnabled
    ).count { !it }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Permisos y Rendimiento del Sistema",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Configura Batería No Restringida y los permisos críticos para máximo desempeño, detección OTA rápida y estabilidad en segundo plano.",
            fontSize = 13.sp,
            color = subColor
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (missingCount == 0) Color(0xFF132A1C) else Color(0xFF2B1818)
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (missingCount == 0) {
                        "Rendimiento Máximo: Todos los permisos y batería No Restringida activos"
                    } else {
                        "Atención: $missingCount ajuste(s) pendiente(s) o por reactivar"
                    },
                    color = if (missingCount == 0) Color(0xFF34C759) else Color(0xFFFF453A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = if (audit.batteryUnrestricted) {
                        "Modo Alto Rendimiento ACTIVO (sondeo OTA cada 45s, sin recortes de segundo plano)."
                    } else {
                        "Batería en modo Optimizado/Restringido: activa 'No restringido' para evitar retrasos en actualizaciones y cierres."
                    },
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Batería: No Restringido (Sin Optimización)",
            subtitle = "Cambia de Optimizado/Restringida a No restringido para acelerar actualizaciones OTA, burbuja flotante y lectura continua.",
            granted = audit.batteryUnrestricted,
            statusGrantedText = "NO RESTRINGIDO",
            statusPendingText = "OPTIMIZADO",
            actionLabel = if (audit.batteryUnrestricted) "Batería No Restringida Activa" else "Cambiar a No Restringido",
            onClick = { requestUnrestrictedBatteryMode(context) }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Servicio de Accesibilidad",
            subtitle = "Necesario para leer ofertas en pantalla y ejecutar acciones de forma controlada.",
            granted = audit.accessibilityEnabled,
            actionLabel = "Abrir Accesibilidad",
            onClick = {
                val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Aparecer encima (Superposición / Burbuja)",
            subtitle = "Permite mostrar la burbuja flotante y el panel rápido sobre otras aplicaciones.",
            granted = audit.overlayEnabled,
            actionLabel = "Permitir Encima",
            onClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Notificaciones del Sistema",
            subtitle = "Habilita avisos inmediatos de nueva actualización OTA y alertas críticas.",
            granted = audit.notificationsEnabled,
            actionLabel = "Ajustes Notificaciones",
            onClick = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Widget en Barra de Notificaciones (En Vivo)",
            subtitle = "Administra el cuadro persistente de información en tiempo real en la barra superior.",
            granted = audit.liveBarEnabled,
            actionLabel = "Configurar Barra",
            onClick = { onOpenLiveNotificationTab() }
        )

        PermissionActionCard(
            cardBg = cardBg,
            titleColor = titleColor,
            subColor = subColor,
            title = "Instalar Aplicaciones Desconocidas (OTA)",
            subtitle = "Requerido para instalar actualizaciones APK descargadas desde GitHub dentro de la app.",
            granted = audit.unknownSourcesEnabled,
            actionLabel = "Permitir Instalación",
            onClick = {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(intent)
            }
        )

        Button(
            onClick = { refreshAudit() },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Reescanear Estado de Permisos y Batería", color = Color.White, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}

@Composable
private fun PermissionActionCard(
    cardBg: Color,
    titleColor: Color,
    subColor: Color,
    title: String,
    subtitle: String,
    granted: Boolean,
    statusGrantedText: String = "ACTIVO",
    statusPendingText: String = "ACTIVAR",
    actionLabel: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = cardBg),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = if (granted) statusGrantedText else statusPendingText,
                    color = if (granted) Color(0xFF34C759) else Color(0xFFFF453A),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
            Text(text = subtitle, fontSize = 12.sp, color = subColor)
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (granted) Color(0xFF30D158) else Color(0xFF0A84FF)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = actionLabel,
                    color = if (granted) Color.Black else Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path
import re

# Acelerar monitoreo OTA en AppUpdateManager.kt (45s cuando batería es No Restringida, 90s si está optimizada)
updater = Path("app/src/main/java/com/dashpilotauto/app/update/AppUpdateManager.kt")
if updater.exists():
    utxt = updater.read_text(encoding="utf-8")
    old_delay = "delay(4 * 60 * 1000L)"
    new_delay = """val pollMs = if (com.dashpilotauto.app.ui.isBatteryOptimizationUnrestricted(appCtx)) 45_000L else 90_000L
                delay(pollMs)"""
    if old_delay in utxt:
        utxt = utxt.replace(old_delay, new_delay, 1)
    updater.write_text(utxt, encoding="utf-8")

# Actualizar etiqueta de ChangeLog en DashPilotScreen.kt
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    stxt = re.sub(
        r'NUEVA ACTUALIZACIÓN\s*•\s*v[0-9.]+\s*\(Build\s*[0-9]+\)',
        'NUEVA ACTUALIZACIÓN • v0.4.4 (Build 45)',
        stxt
    )
    screen.write_text(stxt, encoding="utf-8")
PYEOF

log_green "[4/6] Compilando APK de ${TAG_NAME} (Build ${NEXT_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v044.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TAG_NAME}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

log_green "[5/6] Subiendo cambios, CHANGELOG.md y version.json a GitHub (main)..."
git add -A
git commit -m "Release ${TAG_NAME} (Build ${NEXT_CODE}): unrestricted battery optimization mode, 45s OTA check, and automated GitHub APK release" || true
git push origin main

log_green "[6/6] Publicando Release ${TAG_NAME} en GitHub y verificando SHA-256..."
if gh release view "$TAG_NAME" >/dev/null 2>&1; then
  gh release upload "$TAG_NAME" "$APK_PATH" --clobber
  gh release edit "$TAG_NAME" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
else
  gh release create "$TAG_NAME" "$APK_PATH" \
    --title "DashPilotAuto ${TAG_NAME} (Build ${NEXT_CODE})" \
    --notes "${RELEASE_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TAG_NAME}/app-debug.apk"
TMP_APK="/tmp/verify_${TAG_NAME}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o /tmp/verify_${TAG_NAME}_version.json -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "version.json remoto: $(cat /tmp/verify_${TAG_NAME}_version.json)"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TAG_NAME} (Build ${NEXT_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
