#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
R="\033[0;31m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_red() { printf "${R}%s\033[0m\n" "$1"; }

export TARGET_VER_NAME="2.0.0"
export TARGET_VER_CODE="200"
export TARGET_TAG="v2.0.0"

log_green "[1/5] Limpiando historial de compilación y subiendo a v2.0.0 (Master)..."
rm -rf app/build
python3 - <<'PYEOF'
import json, re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}200", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}2.0.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] RESTAURANDO EL CEREBRO: Motores de Auto-Click e Inteligencia..."
mkdir -p app/src/main/java/com/dashpilotauto/app/engine
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/AutoAcceptRejectOptimizer.kt
package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

object AutoAcceptRejectOptimizer {
    @Volatile private var lastActionTimestampMs: Long = 0L
    @Volatile private var lastHandledOfferFingerprint: String = ""
    @Volatile private var lastHandledTimestampMs: Long = 0L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 250L
    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) { lastActionTimestampMs = nowMs }
    
    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 2000L) return false
        lastHandledOfferFingerprint = clean
        lastHandledTimestampMs = nowMs
        return true
    }

    fun resetOfferCycle() {
        lastHandledOfferFingerprint = ""
        lastHandledTimestampMs = 0L
    }

    fun findNodeByLabels(root: AccessibilityNodeInfo?, labels: List<String>): AccessibilityNodeInfo? {
        if (root == null) return null
        val targets = labels.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (targets.any { t -> textVal == t || descVal == t || (t.length >= 6 && (textVal.contains(t) || descVal.contains(t))) }) return current
            for (i in 0 until current.childCount) current.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    private fun dispatchTapAtCenter(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) return false
        val path = Path().apply { moveTo(rect.exactCenterX().coerceAtLeast(1f), rect.exactCenterY().coerceAtLeast(1f)) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, 60L)).build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            if (clickableNode.isClickable && clickableNode.isEnabled) {
                if (clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { markActionDispatched(); return true }
                break
            }
            clickableNode = clickableNode.parent
            hops++
        }
        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { markActionDispatched(); return true }
        if (dispatchTapAtCenter(service, node)) { markActionDispatched(); return true }
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val ok = triggerNodeOrGesture(service, findNodeByLabels(root, listOf("Aceptar", "Accept")))
        if (ok) resetOfferCycle()
        return ok
    }

    fun clickRejectStepOneOrConfirm(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(root, listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer"))
        if (confirmNode != null) {
            val ok = triggerNodeOrGesture(service, confirmNode)
            if (ok) resetOfferCycle()
            return ok
        }
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("Rechazar", "Decline")))
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/RouteIntelligenceSuite.kt
package com.dashpilotauto.app.engine

import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.ConcurrentHashMap

object RouteIntelligenceSuite {
    enum class StoreSpeedProfile(val label: String, val extraWaitMinutes: Int) {
        BULLET("Tienda Bala", 0), BALANCED("Ritmo Normal", 3), TRAP("Tienda Trampa", 12)
    }

    private val storeWaitLog = ConcurrentHashMap<String, MutableList<Int>>()

    fun getStoreSpeedProfile(storeName: String): StoreSpeedProfile {
        val key = storeName.trim().lowercase()
        val bucket = storeWaitLog[key] ?: return StoreSpeedProfile.BALANCED
        val avg = synchronized(bucket) { if (bucket.isEmpty()) return StoreSpeedProfile.BALANCED; bucket.average() }
        return when { avg <= 4.0 -> StoreSpeedProfile.BULLET; avg >= 11.0 -> StoreSpeedProfile.TRAP; else -> StoreSpeedProfile.BALANCED }
    }

    fun dismissAnnoyingPopupIfPresent(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val dismissLabels = setOf("ahora no", "no gracias", "descartar", "cerrar", "dismiss", "close", "not now")
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val txt = node.text?.toString()?.trim()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (txt in dismissLabels || desc in dismissLabels) {
                var target: AccessibilityNodeInfo? = node
                var hops = 0
                while (target != null && hops < 5) {
                    if (target.isClickable && target.isEnabled && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                    target = target.parent
                    hops++
                }
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return false
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer
import com.dashpilotauto.app.engine.RouteIntelligenceSuite

class DashPilotAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val scanRunnable = object : Runnable {
        override fun run() {
            try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
            handler.postDelayed(this, 700L) // Escáner maestro
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(scanRunnable)
        Toast.makeText(this, "DashPilot: Escáner 700ms Activo", Toast.LENGTH_SHORT).show()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
    }

    override fun onInterrupt() {}

    private fun collectVisibleTexts(root: AccessibilityNodeInfo?): List<String> {
        if (root == null) return emptyList()
        val out = ArrayList<String>(64)
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return out
    }

    private fun evaluateAndActOnSimulatorOrLiveScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        RouteIntelligenceSuite.dismissAnnoyingPopupIfPresent(root)

        val texts = collectVisibleTexts(root)
        if (texts.isEmpty()) return

        val confirmKeywords = listOf("Rechazar oferta", "Confirmar rechazo", "Decline offer")
        if (texts.any { t -> confirmKeywords.any { it.equals(t, ignoreCase = true) } }) {
            AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        val hasAccept = texts.any { it.contains("Aceptar", true) || it.contains("Accept", true) }
        val hasReject = texts.any { it.contains("Rechazar", true) || it.contains("Decline", true) }
        if (!hasAccept || !hasReject) return

        val joined = texts.joinToString(" | ")
        val payoutMatch = Regex("""\$(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*mi\b""", RegexOption.IGNORE_CASE).find(joined)
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

        val fingerprint = "$payout-$miles"
        if (!AutoAcceptRejectOptimizer.shouldProcessOffer(fingerprint)) return
        
        val dpm = if (miles > 0.1) payout / miles else payout
        val shouldAccept = payout >= 7.0 && dpm >= 1.50 && miles <= 7.5
        
        Toast.makeText(this, "DashPilot Evaluó: " + if(shouldAccept) "ACEPTAR" else "RECHAZAR", Toast.LENGTH_SHORT).show()

        val ok = if (shouldAccept) AutoAcceptRejectOptimizer.clickAcceptButton(root, this) 
                 else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
        
        if (!ok) AutoAcceptRejectOptimizer.resetOfferCycle()
    }
}
KTEOF

log_green "[3/5] REESCRIBIENDO EL DISEÑO CENTRAL (Colores, UI Base y Navegación)..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui/theme
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/theme/Color.kt
package com.dashpilotauto.app.ui.theme
import androidx.compose.ui.graphics.Color

val BgDark = Color(0xFF000000)
val SurfaceDark = Color(0xFF1C1C1E)
val AccentBlue = Color(0xFF0A84FF)
val AccentGreen = Color(0xFF32D74B)
val AccentRed = Color(0xFFFF453A)
val AccentAmber = Color(0xFFFF9F0A)
val TextPrimary = Color(0xFFFFFFFF)
val TextSecondary = Color(0xFF8E8E93)
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/theme/Theme.kt
package com.dashpilotauto.app.ui.theme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val iOSDarkScheme = darkColorScheme(
    primary = AccentBlue, background = BgDark, surface = SurfaceDark,
    onPrimary = TextPrimary, onBackground = TextPrimary, onSurface = TextPrimary
)

@Composable
fun DashPilotTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = iOSDarkScheme, content = content)
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/DashPilotApp.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.ui.theme.*

enum class NavRoute { HOME, SIMULATOR, GATES }

@Composable
fun DashPilotRoot() {
    var currentRoute by remember { mutableStateOf(NavRoute.HOME) }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, contentColor = TextSecondary, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = currentRoute == NavRoute.HOME, onClick = { currentRoute = NavRoute.HOME },
                    icon = { Icon(Icons.Rounded.Home, "Inicio") }, label = { Text("Inicio") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentBlue, selectedTextColor = AccentBlue, indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = currentRoute == NavRoute.SIMULATOR, onClick = { currentRoute = NavRoute.SIMULATOR },
                    icon = { Icon(Icons.Rounded.PlayArrow, "Simulador") }, label = { Text("Simulador") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentGreen, selectedTextColor = AccentGreen, indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = currentRoute == NavRoute.GATES, onClick = { currentRoute = NavRoute.GATES },
                    icon = { Icon(Icons.Rounded.VpnKey, "Portones") }, label = { Text("Portones") },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentAmber, selectedTextColor = AccentAmber, indicatorColor = Color.Transparent)
                )
            }
        },
        containerColor = BgDark
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (currentRoute) {
                NavRoute.HOME -> DashboardScreen(onNavigate = { currentRoute = it })
                NavRoute.SIMULATOR -> WebStyleDasherSimulatorTab()
                NavRoute.GATES -> PlaceholderScreen("Gestión de Portones (v2.0.0)")
            }
        }
    }
}

@Composable
fun DashboardScreen(onNavigate: (NavRoute) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Text("DashPilot Auto", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TextPrimary)
        Text("v2.0.0 • Motor Restaurado & Diseño iOS", fontSize = 14.sp, color = AccentBlue, fontWeight = FontWeight.Bold)

        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Piloto Automático", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("Activo (700ms)", color = AccentGreen, fontSize = 32.sp, fontWeight = FontWeight.Black)
            }
        }

        Button(
            onClick = { onNavigate(NavRoute.SIMULATOR) },
            modifier = Modifier.fillMaxWidth().height(80.dp), shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(32.dp))
                Column { Text("Abrir Simulador Web", fontSize = 18.sp, fontWeight = FontWeight.Bold); Text("Prueba Auto-Click y Filtros", fontSize = 12.sp, color = Color.White.copy(alpha=0.8f)) }
            }
        }
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(title, color = TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/MainActivity.kt
package com.dashpilotauto.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.dashpilotauto.app.ui.DashPilotRoot
import com.dashpilotauto.app.ui.theme.DashPilotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DashPilotTheme { DashPilotRoot() } }
    }
}
KTEOF

log_green "[4/5] REDISEÑANDO LA BURBUJA (GLASSMORPHISM / PÍLDORA)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
for kt_file in Path("app/src/main/java/com/dashpilotauto/app").rglob("*.kt"):
    content = kt_file.read_text(encoding="utf-8")
    if "DashPilotRoot" in content or "WebStyleDasherSimulatorTab" in content or "Theme" in content or "Color.kt" in content:
        continue
    changed = False
    if 'Color(0xFF' in content or 'RoundedCornerShape' in content:
        content = content.replace('Color(0xFF2563EB)', 'Color(0xFF0A84FF)')
        content = content.replace('Color(0xFF16A34A)', 'Color(0xFF32D74B)')
        content = content.replace('Color(0xFFDC2626)', 'Color(0xFFFF453A)')
        content = content.replace('Color(0xFF0B1120)', 'Color(0xE61C1C1E)')
        content = content.replace('Color(0xFF111827)', 'Color(0xE61C1C1E)')
        content = re.sub(r'RoundedCornerShape\([^)]+\)', 'RoundedCornerShape(999.dp)', content)
        changed = True
    if changed:
        kt_file.write_text(content, encoding="utf-8")
PYEOF

log_green "[5/5] COMPILANDO E INSTALANDO (v2.0.0)..."
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  log_green "Instalando por ADB en tu dispositivo..."
  if adb -d install -r -d "$APK_PATH"; then
      log_green "=========================================================="
      log_green "EXITO TOTAL: MOTOR RESTAURADO Y DISEÑO APLICADO (v2.0.0)"
      log_green "=========================================================="
  else
      log_red "ADB falló. Verifica el cable USB."
      exit 1
  fi
else
  log_red "ADB no encontrado. Usa el botón RUN en Android Studio."
  exit 1
fi

git add -A
git commit -m "MASTER RESET v2.0.0: Fully restored auto-click engine and perfected UI" || true
git push origin main
