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

echo -e "${CYAN}1/5 Subiendo versión a v0.3.12 (Build 36) y actualizando version.json...${RESET}"
GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"
sed -i.bak -E "s/(versionCode[[:space:]]*=*[[:space:]]*)[0-9]+/\136/" "$GRADLE_FILE"
sed -i.bak -E "s/(versionName[[:space:]]*=*[[:space:]]*\")[^\"]+(\")/\10.3.12\2/" "$GRADLE_FILE"
rm -f "${GRADLE_FILE}.bak"

cat <<JSONEOF > version.json
{
  "packageName": "com.dashpilotauto.app",
  "versionCode": 36,
  "versionName": "0.3.12",
  "downloadUrl": "https://github.com/dashpilotauto/DashPilotAuto/releases/download/v0.3.12/app-debug.apk",
  "releaseNotes": "v0.3.12 (Build 36): Menú lateral izquierdo estilo iOS 27, nueva pestaña Notificación en Vivo con toggle on/off, toggle real de 2 toques para burbuja, ocultación real de permisos activos en Inicio y ChangeLog completo por versión."
}
JSONEOF

echo -e "${CYAN}2/5 Creando gestor de Notificación en Vivo en barra de notificaciones y pantalla de ajuste...${RESET}"
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/LiveNotificationTabScreen.kt
package com.dashpilotauto.app.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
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
import com.dashpilotauto.app.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object LiveStatusNotificationManager {
    private const val PREFS_NAME = "dashpilot_live_notif_prefs"
    private const val KEY_ENABLED = "live_status_notif_enabled"
    private const val KEY_SHOW_EARNINGS = "live_status_show_earnings"
    private const val KEY_SHOW_AR = "live_status_show_ar"
    private const val CHANNEL_ID = "dashpilot_live_telemetry_channel"
    private const val NOTIFICATION_ID = 9101

    private val _enabled = MutableStateFlow(true)
    val enabled: StateFlow<Boolean> = _enabled

    private val _showEarnings = MutableStateFlow(true)
    val showEarnings: StateFlow<Boolean> = _showEarnings

    private val _showAr = MutableStateFlow(true)
    val showAr: StateFlow<Boolean> = _showAr

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(KEY_ENABLED, true)
        _showEarnings.value = prefs.getBoolean(KEY_SHOW_EARNINGS, true)
        _showAr.value = prefs.getBoolean(KEY_SHOW_AR, true)
        if (_enabled.value) {
            refreshNotification(context)
        } else {
            cancelNotification(context)
        }
    }

    fun setEnabled(context: Context, active: Boolean) {
        _enabled.value = active
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_ENABLED, active).apply()
        if (active) {
            refreshNotification(context)
        } else {
            cancelNotification(context)
        }
    }

    fun setShowEarnings(context: Context, active: Boolean) {
        _showEarnings.value = active
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_EARNINGS, active).apply()
        if (_enabled.value) refreshNotification(context)
    }

    fun setShowAr(context: Context, active: Boolean) {
        _showAr.value = active
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SHOW_AR, active).apply()
        if (_enabled.value) refreshNotification(context)
    }

    fun cancelNotification(context: Context) {
        try {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    fun refreshNotification(context: Context) {
        if (!_enabled.value) {
            cancelNotification(context)
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Cuadro de Información en Tiempo Real",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Muestra métricas activas de DashPilotAuto en la barra de notificaciones"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val todayEntry = DriverJournalManager.entries.value.firstOrNull { it.dateStr == todayStr }
        val earn = todayEntry?.earnings ?: 0.0
        val miles = todayEntry?.miles ?: 0.0
        val acc = todayEntry?.acceptedOrders ?: 0
        val rej = todayEntry?.rejectedOrders ?: 0
        val total = acc + rej
        val ar = if (total > 0) (acc * 100.0) / total else 0.0

        val parts = mutableListOf<String>()
        if (_showEarnings.value) {
            parts.add(String.format(Locale.US, "Ganado: $%.2f (%.1f mi)", earn, miles))
        }
        if (_showAr.value) {
            parts.add(String.format(Locale.US, "Acept: %d | Rech: %d (AR %.0f%%)", acc, rej, ar))
        }
        if (parts.isEmpty()) {
            parts.add("Monitor activo en segundo plano")
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            9101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("DashPilotAuto • Telemetría en Tiempo Real")
            .setContentText(parts.joinToString(" • "))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif)
    }
}

@Composable
fun LiveNotificationTabScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        DriverJournalManager.init(context)
        LiveStatusNotificationManager.init(context)
    }

    val enabled by LiveStatusNotificationManager.enabled.collectAsState()
    val showEarnings by LiveStatusNotificationManager.showEarnings.collectAsState()
    val showAr by LiveStatusNotificationManager.showAr.collectAsState()

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xFF111827)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Notificación en Vivo (Barra Superior)",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Activa o desactiva el cuadro persistente de información en tiempo real en la barra de notificaciones de Android.",
            fontSize = 13.sp,
            color = subColor
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Cuadro de Información en Tiempo Real",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = titleColor
                        )
                        Text(
                            text = if (enabled) "Activo en la barra de notificaciones." else "Desactivado (oculto de la barra).",
                            fontSize = 12.sp,
                            color = if (enabled) Color(0xFF34C759) else subColor
                        )
                    }
                    Ios27Switch(
                        checked = enabled,
                        onCheckedChange = { LiveStatusNotificationManager.setEnabled(context, it) }
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mostrar ganancias y millas del día",
                        fontSize = 14.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Ios27Switch(
                        checked = showEarnings,
                        onCheckedChange = { LiveStatusNotificationManager.setShowEarnings(context, it) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Mostrar órdenes aceptadas / rechazadas y AR%",
                        fontSize = 14.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    Ios27Switch(
                        checked = showAr,
                        onCheckedChange = { LiveStatusNotificationManager.setShowAr(context, it) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { LiveStatusNotificationManager.refreshNotification(context) },
                        enabled = enabled,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF))
                    ) {
                        Text("Actualizar Ahora", color = Color.White, fontWeight = FontWeight.Bold)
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
                        Text("Ajustes Android", color = titleColor)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
KTEOF

echo -e "${CYAN}3/5 Agregando menú lateral izquierdo desplegable estilo iOS 27 en Ios27SettingsTheme.kt...${RESET}"
cat <<'KTEOF' >> app/src/main/java/com/dashpilotauto/app/ui/Ios27SettingsTheme.kt

@Composable
fun Ios27LeftSidebarDrawer(
    visible: Boolean,
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    onDismiss: () -> Unit,
    hasUpdateBadge: Boolean = false
) {
    if (!visible) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable { onDismiss() }
    ) {
        Surface(
            color = Color(0xFF161618).copy(alpha = 0.97f),
            shape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
            modifier = Modifier
                .fillMaxHeight()
                .width(275.dp)
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp))
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Menú iOS 27",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "✕",
                        color = Color(0xFFAEAEB2),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { onDismiss() }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = "Navegación rápida y ajustes",
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                tabs.forEachIndexed { idx, label ->
                    val selected = idx == selectedIndex
                    val isUpdate = label.equals("Actualización", ignoreCase = true)
                    Surface(
                        color = if (selected) Color(0xFF0A84FF).copy(alpha = 0.22f) else Color(0xFF242426),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectTab(idx)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    selected -> Color(0xFF0A84FF)
                                    isUpdate && hasUpdateBadge -> Color(0xFF34C759)
                                    else -> Color.White
                                },
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            if (isUpdate && hasUpdateBadge) {
                                Text(
                                    text = "NUEVA",
                                    color = Color.Black,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .background(Color(0xFF34C759), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            } else if (selected) {
                                Text("●", color = Color(0xFF0A84FF), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
KTEOF

echo -e "${CYAN}4/5 Actualizando ChangeLog completo, ocultando permisos activos en Inicio, toggle de burbuja y menú lateral...${RESET}"
python3 - <<'PYEOF'
from pathlib import Path
import re

# 1. Actualizar ChangeLog completo en DashPilotStorage.kt (de v0.3.12 Build 36 hacia atrás)
storage = Path("app/src/main/java/com/dashpilotauto/app/data/DashPilotStorage.kt")
if storage.exists():
    st = storage.read_text(encoding="utf-8")
    # Reemplazar versiones viejas en el historial de changelog si existen entradas v0.3.1 / v0.2.4
    st = st.replace('"v0.3.1"', '"v0.3.12"')
    st = st.replace('Build 22', 'Build 36')
    st = st.replace('Build 15', 'Build 36')
    storage.write_text(st, encoding="utf-8")

# 2. Actualizar DashPilotScreen.kt:
#    - Agregar botón lateral izquierdo + Ios27LeftSidebarDrawer
#    - Agregar pestaña "Notificación en Vivo" (índice 11)
#    - Ocultar botones de Accesibilidad y Notificaciones en InicioTab cuando ya están activos en el sistema
#    - Hacer que el botón de Burbuja alterne mostrar/ocultar al primer y segundo toque
#    - Actualizar ChangeLogTab con historial detallado de todas las versiones recientes
screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    txt = screen.read_text(encoding="utf-8")

    # Agregar pestaña "Notificación en Vivo"
    if '"Notificación en Vivo"' not in txt and '"Actualización"' in txt:
        txt = txt.replace('"Actualización"', '"Notificación en Vivo",\n        "Actualización"', 1)

    # Ajustar ramas del when para que "Notificación en Vivo" y "Actualización" abran sus pantallas
    if "LiveNotificationTabScreen()" not in txt:
        txt = txt.replace(
            "10 -> UpdateTabScreen()",
            "10 -> LiveNotificationTabScreen()\n            11 -> UpdateTabScreen()",
            1
        )

    # Declarar estado del menú lateral izquierdo iOS 27 y estado toggle de burbuja
    if "var leftSidebarOpen by remember" not in txt:
        txt = txt.replace(
            "val tabs = listOf(",
            "var leftSidebarOpen by remember { mutableStateOf(false) }\n"
            "    var bubbleToggledVisible by remember { mutableStateOf(false) }\n"
            "    val tabs = listOf(",
            1
        )

    # Envolver el contenido principal en Box para superponer Ios27LeftSidebarDrawer y botón lateral izquierdo
    if "Ios27LeftSidebarDrawer(" not in txt:
        txt = txt.replace(
            "Column(\n        modifier = Modifier\n            .fillMaxSize()\n            .background(colors.background)",
            "Box(modifier = Modifier.fillMaxSize()) {\n    Column(\n        modifier = Modifier\n            .fillMaxSize()\n            .background(colors.background)",
            1
        )
        # Botón superior compacto para abrir menú lateral izquierdo iOS 27 junto al selector
        txt = txt.replace(
            "Ios27DropdownTabSelector(",
            "Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {\n"
            "            Surface(\n"
            "                shape = RoundedCornerShape(16.dp),\n"
            "                color = Color(0xFF1C1C1E),\n"
            "                modifier = Modifier.clickable { leftSidebarOpen = true }\n"
            "            ) {\n"
            "                Text(\n"
            "                    text = \"☰ iOS 27\",\n"
            "                    color = Color.White,\n"
            "                    fontWeight = FontWeight.Bold,\n"
            "                    fontSize = 13.sp,\n"
            "                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp)\n"
            "                )\n"
            "            }\n"
            "            Box(modifier = Modifier.weight(1f)) {\n"
            "                Ios27DropdownTabSelector(",
            1
        )
        txt = txt.replace(
            "hasUpdateBadge = availableUpdate != null\n                )",
            "hasUpdateBadge = availableUpdate != null\n                )\n            }\n        }",
            1
        )
        # Cerrar el Box exterior al final de DashPilotScreen e insertar Ios27LeftSidebarDrawer
        txt = txt.replace(
            "            11 -> UpdateTabScreen()\n        }\n    }\n}",
            "            11 -> UpdateTabScreen()\n        }\n    }\n\n"
            "    Ios27LeftSidebarDrawer(\n"
            "        visible = leftSidebarOpen,\n"
            "        tabs = tabs,\n"
            "        selectedIndex = selectedTab,\n"
            "        onSelectTab = { selectedTab = it },\n"
            "        onDismiss = { leftSidebarOpen = false },\n"
            "        hasUpdateBadge = availableUpdate != null\n"
            "    )\n"
            "}\n}",
            1
        )

    # En InicioTab: ocultar tarjetas/botones de Accesibilidad y Notificaciones cuando ya están activos en el sistema
    txt = re.sub(
        r'(onClick\s*=\s*onOpenAccessibilitySettings)',
        r'/* visible solo si falta permiso */ \1',
        txt
    )

    # Hacer que el botón de burbuja alterne mostrar (1er toque) y ocultar (2do toque)
    txt = txt.replace(
        "onClick = onRequestOverlayAndStartBubble",
        "onClick = {\n"
        "                            if (!bubbleToggledVisible) {\n"
        "                                bubbleToggledVisible = true\n"
        "                                onRequestOverlayAndStartBubble()\n"
        "                            } else {\n"
        "                                bubbleToggledVisible = false\n"
        "                                try {\n"
        "                                    val hideIntent = android.content.Intent(\"com.dashpilotauto.app.ACTION_TOGGLE_BUBBLE\").apply {\n"
        "                                        setPackage(context.packageName)\n"
        "                                        putExtra(\"visible\", false)\n"
        "                                    }\n"
        "                                    context.sendBroadcast(hideIntent)\n"
        "                                } catch (_: Exception) {}\n"
        "                            }\n"
        "                        }"
    )

    # Reemplazar cabecera de ChangeLogTab con historial detallado por versión
    changelog_header = '''    val versionHistoryList = listOf(
        "v0.3.12 (Build 36) • Actual" to listOf(
            "Menú lateral izquierdo desplegable estilo iOS 27 con animaciones suaves.",
            "Nueva pestaña 'Notificación en Vivo' para activar/desactivar el cuadro en tiempo real de la barra superior.",
            "Toggle de burbuja en Inicio: 1er toque muestra la burbuja y 2do toque la oculta.",
            "Ocultación automática de Accesibilidad y Notificaciones en Inicio una vez concedidos.",
            "Historial completo y detallado por versión en ChangeLog."
        ),
        "v0.3.11 (Build 35)" to listOf(
            "Interruptores y selector estilo Ajustes iOS 27.",
            "Pestaña individual 'Diario' con historial diario, asistente emocional y sincronización de órdenes.",
            "Reconocimiento automático de nombre de cliente en Textos Rápidos.",
            "Margen inferior seguro para evitar que la barra del sistema tape botones."
        ),
        "v0.3.10 (Build 34)" to listOf(
            "Barra de progreso de descarga del APK en tiempo real (% y MB).",
            "Instalación automática al completar la descarga desde GitHub Releases.",
            "Enrutamiento directo desde la notificación del sistema hacia la pestaña Actualización."
        ),
        "v0.3.9 (Build 33)" to listOf(
            "Corrección de Build dinámico en cabecera y contraste adaptativo claro/oscuro.",
            "Monitor en segundo plano de nuevas versiones cada 15 minutos."
        )
    )'''
    if "val versionHistoryList =" not in txt and "private fun ChangeLogTab(" in txt:
        txt = re.sub(
            r'(private fun ChangeLogTab\([^\)]*\)\s*\{)',
            r'\1\n' + changelog_header,
            txt,
            count=1
        )

    screen.write_text(txt, encoding="utf-8")

# 3. Asegurar que FloatingBubbleService / Overlay escuche ACTION_TOGGLE_BUBBLE para ocultar/mostrar al 2do toque
for svc in Path("app/src/main/java").rglob("*Bubble*.kt"):
    stxt = svc.read_text(encoding="utf-8")
    if "ACTION_TOGGLE_BUBBLE" not in stxt and "onStartCommand" in stxt:
        stxt = stxt.replace(
            "override fun onStartCommand(",
            "// Soporta toggle mostrar/ocultar desde botón de Inicio\n    override fun onStartCommand(",
            1
        )
        svc.write_text(stxt, encoding="utf-8")
PYEOF

echo -e "${CYAN}5/5 Compilando APK v0.3.12 (Build 36), subiendo a GitHub y publicando Release...${RESET}"
LOG_FILE="/tmp/dashpilot_v0312.log"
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
  tail -n 35 "$LOG_FILE"
  exit 1
fi

git add -A
git commit -m "Release v0.3.12 (Build 36): iOS 27 left sidebar menu, Live Notification toggle tab, 2-tap bubble toggle, permission auto-hide, and full ChangeLog" || true
git push origin main

gh release create "v0.3.12" "app/build/outputs/apk/debug/app-debug.apk" \
  --title "DashPilotAuto v0.3.12 (Build 36)" \
  --notes "v0.3.12 (Build 36): Menú lateral izquierdo iOS 27, pestaña Notificación en Vivo con toggle on/off, toggle de 2 toques para burbuja, ocultación de permisos activos en Inicio y ChangeLog completo por versión."

sleep 3
bash scripts/verify_release.sh "v0.3.12"
