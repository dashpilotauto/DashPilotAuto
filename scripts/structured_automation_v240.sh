#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v2.4.0 (Centro de Automatización)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}240", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}2.4.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Actualizando Base de Datos de Toggles (AppPrefs.kt)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt
package com.dashpilotauto.app.data
import android.content.Context

object AppPrefs {
    private const val PREFS = "dashpilot_prefs"
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoClickEnabled(c: Context) = prefs(c).getBoolean("auto_click", false)
    fun setAutoClickEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_click", v).apply()
    
    fun isAutoNavBotEnabled(c: Context) = prefs(c).getBoolean("auto_nav_bot", true)
    fun setAutoNavBotEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav_bot", v).apply()
    
    fun isAutoNavManualEnabled(c: Context) = prefs(c).getBoolean("auto_nav_manual", true)
    fun setAutoNavManualEnabled(c: Context, v: Boolean) = prefs(c).edit().putBoolean("auto_nav_manual", v).apply()
    
    fun getMinPayout(c: Context) = prefs(c).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = prefs(c).edit().putFloat("min_payout", v).apply()
    fun getMinDpm(c: Context) = prefs(c).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = prefs(c).edit().putFloat("min_dpm", v).apply()
    fun getMaxMiles(c: Context) = prefs(c).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = prefs(c).edit().putFloat("max_miles", v).apply()
}
KTEOF

log_green "[3/5] Rediseñando el Dashboard con Toggles Independientes..."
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.ui.theme.*
import com.dashpilotauto.app.data.AppPrefs

enum class NavRoute { HOME, SIMULATOR, GATES }

@Composable
fun DashPilotRoot() {
    var currentRoute by remember { mutableStateOf(NavRoute.HOME) }
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, contentColor = TextSecondary, tonalElevation = 8.dp) {
                NavigationBarItem(selected = currentRoute == NavRoute.HOME, onClick = { currentRoute = NavRoute.HOME }, icon = { Icon(Icons.Rounded.Home, "Inicio") }, label = { Text("Inicio") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentBlue, selectedTextColor = AccentBlue, indicatorColor = Color.Transparent))
                NavigationBarItem(selected = currentRoute == NavRoute.SIMULATOR, onClick = { currentRoute = NavRoute.SIMULATOR }, icon = { Icon(Icons.Rounded.PlayArrow, "Simulador") }, label = { Text("Simulador") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentGreen, selectedTextColor = AccentGreen, indicatorColor = Color.Transparent))
                NavigationBarItem(selected = currentRoute == NavRoute.GATES, onClick = { currentRoute = NavRoute.GATES }, icon = { Icon(Icons.Rounded.VpnKey, "Portones") }, label = { Text("Portones") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentAmber, selectedTextColor = AccentAmber, indicatorColor = Color.Transparent))
            }
        },
        containerColor = BgDark
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (currentRoute) {
                NavRoute.HOME -> DashboardScreen()
                NavRoute.SIMULATOR -> WebStyleDasherSimulatorTab()
                NavRoute.GATES -> PlaceholderScreen("Gestión de Portones (v2.4.0)")
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    var autoClick by remember { mutableStateOf(AppPrefs.isAutoClickEnabled(context)) }
    var autoNavBot by remember { mutableStateOf(AppPrefs.isAutoNavBotEnabled(context)) }
    var autoNavManual by remember { mutableStateOf(AppPrefs.isAutoNavManualEnabled(context)) }
    
    var minPayout by remember { mutableStateOf(AppPrefs.getMinPayout(context)) }
    var minDpm by remember { mutableStateOf(AppPrefs.getMinDpm(context)) }
    var maxMiles by remember { mutableStateOf(AppPrefs.getMaxMiles(context)) }

    LaunchedEffect(autoClick, autoNavBot, autoNavManual, minPayout, minDpm, maxMiles) {
        AppPrefs.setAutoClickEnabled(context, autoClick)
        AppPrefs.setAutoNavBotEnabled(context, autoNavBot)
        AppPrefs.setAutoNavManualEnabled(context, autoNavManual)
        AppPrefs.setMinPayout(context, minPayout)
        AppPrefs.setMinDpm(context, minDpm)
        AppPrefs.setMaxMiles(context, maxMiles)
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("DashPilot Auto", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TextPrimary)
        
        // TARJETA DE CONTROL MAESTRO
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Centro de Automatización", color = AccentBlue, fontSize = 16.sp, fontWeight = FontWeight.Black)
                
                // Toggle 1: Auto-Clicker
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Clicker (Bot)", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Acepta/Rechaza automáticamente", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = autoClick, onCheckedChange = { autoClick = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentGreen))
                }
                HorizontalDivider(color = Color.DarkGray, thickness = 1.dp)
                
                // Toggle 2: Auto-Nav del Bot
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Navegación del Bot", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Abre Maps si el bot acepta", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = autoNavBot, onCheckedChange = { autoNavBot = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentBlue))
                }
                HorizontalDivider(color = Color.DarkGray, thickness = 1.dp)
                
                // Toggle 3: Auto-Nav Manual (Tú tocas)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Navegación Manual", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("Abre Maps si TÚ tocas Aceptar", color = TextSecondary, fontSize = 12.sp)
                    }
                    Switch(checked = autoNavManual, onCheckedChange = { autoNavManual = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentAmber))
                }
            }
        }

        // TARJETA DE FILTROS
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Reglas de Rentabilidad", color = AccentGreen, fontSize = 16.sp, fontWeight = FontWeight.Black)
                FilterSliderRow("Pago Mínimo", "$%.2f".format(minPayout), minPayout, 3f..20f) { minPayout = (it * 4).toInt() / 4f }
                FilterSliderRow("Mínimo $/Milla", "$%.2f/mi".format(minDpm), minDpm, 0.5f..4f) { minDpm = (it * 4).toInt() / 4f }
                FilterSliderRow("Millas Máximas", "%.1f mi".format(maxMiles), maxMiles, 1f..15f) { maxMiles = (it * 2).toInt() / 2f }
            }
        }
    }
}

@Composable
fun FilterSliderRow(label: String, valueStr: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 13.sp)
            Text(valueStr, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue))
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(title, color = TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}
KTEOF

log_green "[4/5] Afilando Toque Táctil (Dedo) y Orquestador de Eventos..."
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

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 300L
    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) { lastActionTimestampMs = nowMs }
    
    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 2500L) return false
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
        val targets = labels.map { it.trim().lowercase() }
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            val textVal = current.text?.toString()?.trim()?.lowercase().orEmpty()
            val descVal = current.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
            if (targets.any { t -> textVal.contains(t) || descVal.contains(t) }) return current
            for (i in 0 until current.childCount) current.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    private fun dispatchTapAtCenter(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val rect = Rect()
        node.getBoundsInScreen(rect)
        
        // Si el nodo de texto dice 0,0, buscamos las coordenadas de su padre visible
        var targetNode: AccessibilityNodeInfo? = node
        while (targetNode != null && (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2)) {
            targetNode = targetNode.parent
            targetNode?.getBoundsInScreen(rect)
        }
        
        if (rect.isEmpty || rect.width() <= 2 || rect.height() <= 2) return false
        
        val x = rect.exactCenterX().coerceAtLeast(1f)
        val y = rect.exactCenterY().coerceAtLeast(1f)
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0L, 60L)).build()
        return service.dispatchGesture(gesture, null, null)
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        
        // 1. Intento Suave: Buscar si él o su padre responden a ACTION_CLICK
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
        
        // 2. Intento Agresivo: Respaldo por Coordenadas Físicas (Dedo virtual)
        if (dispatchTapAtCenter(service, node)) { markActionDispatched(); return true }
        
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val ok = triggerNodeOrGesture(service, findNodeByLabels(root, listOf("aceptar", "accept")))
        if (ok) resetOfferCycle()
        return ok
    }

    fun clickRejectStepOneOrConfirm(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(root, listOf("rechazar oferta", "confirmar rechazo", "decline offer"))
        if (confirmNode != null) {
            val ok = triggerNodeOrGesture(service, confirmNode)
            if (ok) resetOfferCycle()
            return ok
        }
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("rechazar", "decline")))
    }
}
KTEOF

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt
package com.dashpilotauto.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.dashpilotauto.app.engine.AutoAcceptRejectOptimizer
import com.dashpilotauto.app.engine.RouteIntelligenceSuite
import com.dashpilotauto.app.data.AppPrefs

class DashPilotAccessibilityService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private val scanRunnable = object : Runnable {
        override fun run() {
            try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
            handler.postDelayed(this, 700L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        handler.post(scanRunnable)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        handler.removeCallbacks(scanRunnable)
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try { evaluateAndActOnSimulatorOrLiveScreen(rootInActiveWindow) } catch (_: Exception) {}
        
        // EVENTO 1: DETECCIÓN DE CLIC MANUAL POR EL USUARIO
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val nodeText = event.source?.text?.toString()?.lowercase() ?: event.source?.contentDescription?.toString()?.lowercase() ?: ""
            val rawText = event.text?.joinToString(" ")?.lowercase() ?: ""
            
            if (nodeText.contains("aceptar") || nodeText.contains("accept") || rawText.contains("aceptar") || rawText.contains("accept")) {
                if (AppPrefs.isAutoNavManualEnabled(this)) {
                    Toast.makeText(this, "DashPilot: Abriendo Maps (Clic Manual)", Toast.LENGTH_SHORT).show()
                    autoNavigate()
                }
            }
        }
    }
    
    override fun onInterrupt() {}

    private fun autoNavigate() {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=restaurante"))
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch(e: Exception){}
    }

    private fun evaluateAndActOnSimulatorOrLiveScreen(root: AccessibilityNodeInfo?) {
        if (root == null) return
        val pkg = root.packageName?.toString().orEmpty()
        if (pkg != packageName && pkg != "com.doordash.driverapp") return

        if (RouteIntelligenceSuite.dismissAnnoyingPopupIfPresent(root)) return

        val outTexts = ArrayList<String>()
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        while (queue.isNotEmpty()) {
            val n = queue.removeFirst()
            n.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { outTexts.add(it) }
            n.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { outTexts.add(it) }
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        if (outTexts.isEmpty()) return

        val confirmKeywords = listOf("rechazar oferta", "confirmar rechazo", "decline offer")
        if (outTexts.any { t -> confirmKeywords.any { it.equals(t, ignoreCase = true) } }) {
            if (AppPrefs.isAutoClickEnabled(this)) AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        val hasAccept = outTexts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = outTexts.any { it.contains("rechazar", true) || it.contains("decline", true) }
        if (!hasAccept || !hasReject) return

        val joined = outTexts.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(joined)
        
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0

        if (!AutoAcceptRejectOptimizer.shouldProcessOffer("$payout-$miles")) return
        
        val minPayout = AppPrefs.getMinPayout(this).toDouble()
        val minDpm = AppPrefs.getMinDpm(this).toDouble()
        val maxMiles = AppPrefs.getMaxMiles(this).toDouble()

        val storeName = joined
        val storeProfile = RouteIntelligenceSuite.getStoreSpeedProfile(storeName)
        var effectivePayout = payout
        if (storeProfile == RouteIntelligenceSuite.StoreSpeedProfile.TRAP) effectivePayout -= 3.0
        
        val dpm = if (miles > 0.1) effectivePayout / miles else effectivePayout
        val shouldAccept = effectivePayout >= minPayout && dpm >= minDpm && miles <= maxMiles

        // EVENTO 2: EL BOT DECIDE SI TOCA O NO SEGÚN EL TOGGLE
        if (AppPrefs.isAutoClickEnabled(this)) {
            Toast.makeText(this, "Bot Evaluó: \$${effectivePayout} -> ${if(shouldAccept) "ACEPTAR" else "RECHAZAR"}", Toast.LENGTH_SHORT).show()
            val ok = if (shouldAccept) AutoAcceptRejectOptimizer.clickAcceptButton(root, this) 
                     else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            
            if (ok && shouldAccept && AppPrefs.isAutoNavBotEnabled(this)) {
                Toast.makeText(this, "DashPilot: Abriendo Maps (Bot Aceptó)", Toast.LENGTH_SHORT).show()
                autoNavigate()
            } else if (!ok) {
                AutoAcceptRejectOptimizer.resetOfferCycle()
            }
        } else {
            // Solo log para ti (porque el bot no tocará nada)
            Toast.makeText(this, "Sugiero: ${if(shouldAccept) "ACEPTAR" else "RECHAZAR"} (Modo Manual)", Toast.LENGTH_SHORT).show()
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
KTEOF

log_green "[5/5] Compilando APK v2.4.0..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "UI & AUTO v2.4.0: Structured Dashboard with independent toggles for Auto-Click, Auto-Nav (Bot), and Auto-Nav (Manual)." || true
git push origin main
