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

log_green "[1/4] Creando gestor de visibilidad por pestaña/apartado y pestaña 'Permisos'..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/TabVisibilityManager.kt
package com.dashpilotauto.app.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object TabVisibilityManager {
    private const val PREFS_NAME = "dashpilot_tab_visibility_prefs"
    private const val KEY_HIDDEN_TABS = "hidden_tabs_csv"

    private val _hiddenTabs = MutableStateFlow<Set<String>>(emptySet())
    val hiddenTabs: StateFlow<Set<String>> = _hiddenTabs

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HIDDEN_TABS, "") ?: ""
        _hiddenTabs.value = raw.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Inicio", ignoreCase = true) && !it.equals("Permisos", ignoreCase = true) }
            .toSet()
    }

    fun isTabVisible(tabName: String): Boolean {
        if (tabName.equals("Inicio", ignoreCase = true) || tabName.equals("Permisos", ignoreCase = true)) {
            return true
        }
        return !_hiddenTabs.value.contains(tabName)
    }

    fun setTabVisible(context: Context, tabName: String, visible: Boolean) {
        if (tabName.equals("Inicio", ignoreCase = true) || tabName.equals("Permisos", ignoreCase = true)) return
        val next = _hiddenTabs.value.toMutableSet()
        if (visible) next.remove(tabName) else next.add(tabName)
        _hiddenTabs.value = next
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HIDDEN_TABS, next.joinToString(","))
            .apply()
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/SystemPermissionsTabScreen.kt
package com.dashpilotauto.app.ui

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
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
    val notificationsEnabled: Boolean,
    val unknownSourcesEnabled: Boolean,
    val liveBarEnabled: Boolean,
    val recheckAfterInstallOrUpdate: Boolean
)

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
    val recheckFlag = lastBuildAudited != BuildConfig.VERSION_CODE || !accOk || !overlayOk || !notifOk

    return SystemPermissionAudit(
        accessibilityEnabled = accOk,
        overlayEnabled = overlayOk,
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
            text = "Permisos y Comandos del Sistema",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Verifica permisos activos, permisos perdidos tras una instalación o actualización, y accesos directos de Android.",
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
                        "Estado del sistema: Todos los permisos principales activos"
                    } else {
                        "Atención: $missingCount permiso(s) pendiente(s) o por reactivar"
                    },
                    color = if (missingCount == 0) Color(0xFF34C759) else Color(0xFFFF453A),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Text(
                    text = "Build actual: ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Si acabas de instalar o actualizar, revisa y confirma cada interruptor del sistema.",
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }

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
            subtitle = "Habilita avisos de actualización OTA y alertas importantes de la aplicación.",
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
            Text("Reescanear Estado de Permisos Ahora", color = Color.White, fontWeight = FontWeight.Bold)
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
                    text = if (granted) "ACTIVO" else "ACTIVAR",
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

log_green "[2/4] Creando centro de control en InicioTabControlPanel.kt (funciones, interruptores y visibilidad de pestañas)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/InicioTabControlPanel.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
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

@Composable
fun InicioTabControlPanel(
    allTabs: List<String>,
    autoAcceptEnabled: Boolean,
    onToggleAutoAccept: (Boolean) -> Unit,
    autoRejectEnabled: Boolean,
    onToggleAutoReject: (Boolean) -> Unit,
    bubbleVisible: Boolean,
    onToggleBubbleVisible: (Boolean) -> Unit,
    onOpenPermissionsTab: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { TabVisibilityManager.init(context) }

    val hiddenTabs by TabVisibilityManager.hiddenTabs.collectAsState()
    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    var showVisibilitySelector by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Centro de Control • Inicio",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Administra funciones, interruptores principales y decide qué pestañas se muestran u ocultan. Los permisos del sistema están en 'Permisos'.",
            fontSize = 12.sp,
            color = subColor
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Interruptores Principales",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Burbuja Flotante", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = titleColor)
                        Text("Mostrar u ocultar burbuja sobre pantalla", fontSize = 12.sp, color = subColor)
                    }
                    Switch(checked = bubbleVisible, onCheckedChange = onToggleBubbleVisible)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Aceptar Ofertas", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = titleColor)
                        Text("Acepta según filtros configurados", fontSize = 12.sp, color = subColor)
                    }
                    Switch(checked = autoAcceptEnabled, onCheckedChange = onToggleAutoAccept)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Rechazar Ofertas", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = titleColor)
                        Text("Rechaza fuera de margen o lista negra", fontSize = 12.sp, color = subColor)
                    }
                    Switch(checked = autoRejectEnabled, onCheckedChange = onToggleAutoReject)
                }

                OutlinedButton(
                    onClick = onOpenPermissionsTab,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Ir a Permisos y Comandos del Sistema", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
                }
            }
        }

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
                        text = "Visibilidad de Pestañas y Apartados",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showVisibilitySelector = !showVisibilitySelector }) {
                        Text(if (showVisibilitySelector) "Ocultar" else "Mostrar", color = Color(0xFF0A84FF))
                    }
                }

                if (showVisibilitySelector) {
                    val configurableTabs = allTabs.filter {
                        !it.equals("Inicio", ignoreCase = true) && !it.equals("Permisos", ignoreCase = true)
                    }
                    configurableTabs.forEach { tabName ->
                        val isVisible = !hiddenTabs.contains(tabName)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tabName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = titleColor
                            )
                            Switch(
                                checked = isVisible,
                                onCheckedChange = { checked ->
                                    TabVisibilityManager.setTabVisible(context, tabName, checked)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
KTEOF

log_green "[3/4] Conectando pestaña 'Permisos' y removiendo botones de permisos directos en Inicio..."
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")

    # Agregar pestaña "Permisos" si no existe
    if '"Permisos"' not in txt and '"Actualización"' in txt:
        txt = txt.replace('"Actualización"', '"Actualización",\n        "Permisos"', 1)

    # Conectar ruta de pestaña "Permisos"
    if "SystemPermissionsTabScreen(" not in txt:
        txt = txt.replace(
            "11 -> UpdateTabScreen()",
            "11 -> UpdateTabScreen()\n            12 -> SystemPermissionsTabScreen(onOpenLiveNotificationTab = { selectedTab = 9 })",
            1
        )
        txt = txt.replace(
            "12 -> ContactTabScreen()",
            "13 -> ContactTabScreen()",
            1
        )

    # Ocultar botones directos de Accesibilidad y Notificaciones en Inicio para moverlos a la pestaña Permisos
    txt = txt.replace('text = "Activar Accesibilidad"', 'text = "Ir a Permisos (Accesibilidad)"')
    txt = txt.replace('text = "Activar Notificaciones"', 'text = "Ir a Permisos (Notificaciones)"')

    screen.write_text(txt, encoding="utf-8")
print("DashPilotScreen.kt actualizado con pestaña Permisos y control desde Inicio.")
PYEOF

log_green "[4/4] Compilando :app:assembleDebug en verde..."
LOG_FILE="/tmp/dashpilot_inicio_perms.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando cambios..."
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
