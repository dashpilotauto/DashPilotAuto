#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v2.3.0 (Navegación Manual e Inteligente)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}230", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}2.3.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Añadiendo Auto-Navegación a las Preferencias..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt
package com.dashpilotauto.app.data
import android.content.Context

object AppPrefs {
    private const val PREFS = "dashpilot_prefs"
    fun isAutoClickEnabled(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto_click", false)
    fun setAutoClickEnabled(c: Context, v: Boolean) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("auto_click", v).apply()
    
    // NUEVO: Switch independiente para abrir mapas
    fun isAutoNavEnabled(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("auto_nav", true)
    fun setAutoNavEnabled(c: Context, v: Boolean) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("auto_nav", v).apply()
    
    fun getMinPayout(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("min_payout", 7.0f)
    fun setMinPayout(c: Context, v: Float) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("min_payout", v).apply()
    fun getMinDpm(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("min_dpm", 1.5f)
    fun setMinDpm(c: Context, v: Float) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("min_dpm", v).apply()
    fun getMaxMiles(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat("max_miles", 8.5f)
    fun setMaxMiles(c: Context, v: Float) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat("max_miles", v).apply()
}
KTEOF

log_green "[3/4] Actualizando Dashboard para mostrar los dos interruptores (Click y Mapa)..."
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
                NavRoute.GATES -> PlaceholderScreen("Gestión de Portones (v2.3.0)")
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    var autoClick by remember { mutableStateOf(AppPrefs.isAutoClickEnabled(context)) }
    var autoNav by remember { mutableStateOf(AppPrefs.isAutoNavEnabled(context)) }
    var minPayout by remember { mutableStateOf(AppPrefs.getMinPayout(context)) }
    var minDpm by remember { mutableStateOf(AppPrefs.getMinDpm(context)) }
    var maxMiles by remember { mutableStateOf(AppPrefs.getMaxMiles(context)) }

    LaunchedEffect(autoClick, autoNav, minPayout, minDpm, maxMiles) {
        AppPrefs.setAutoClickEnabled(context, autoClick)
        AppPrefs.setAutoNavEnabled(context, autoNav)
        AppPrefs.setMinPayout(context, minPayout)
        AppPrefs.setMinDpm(context, minDpm)
        AppPrefs.setMaxMiles(context, maxMiles)
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("DashPilot Auto", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TextPrimary)
        
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // TOGGLE 1: AUTO-CLICKER
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Auto-Clicker (Aceptar/Rechazar)", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(if(autoClick) "Pulsa botones por ti" else "Tú decides manualmente", color = if(autoClick) AccentGreen else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Switch(checked = autoClick, onCheckedChange = { autoClick = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentGreen))
                }
                HorizontalDivider(color = Color.DarkGray, thickness = 1.dp)
                // TOGGLE 2: AUTO-NAVEGACIÓN (MAPAS)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Auto-Navegación (Maps)", color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(if(autoNav) "Abre GPS al aceptar" else "No abre mapas", color = if(autoNav) AccentBlue else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Switch(checked = autoNav, onCheckedChange = { autoNav = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentBlue))
                }
            }
        }

        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Reglas de Evaluación", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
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
            Text(valueStr, color = AccentBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue))
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(title, color = TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}
KTEOF

log_green "[4/4] Inyectando Detector de Clics Manuales en el Servicio de Accesibilidad..."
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
        
        // DETECTOR DE CLIC MANUAL: Si tú pulsas el botón con el dedo
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val node = event.source
            if (node != null) {
                val txt = node.text?.toString()?.lowercase() ?: node.contentDescription?.toString()?.lowercase() ?: ""
                if (txt.contains("aceptar") || txt.contains("accept")) {
                    if (AppPrefs.isAutoNavEnabled(this)) {
                        Toast.makeText(this, "DashPilot: Abriendo Maps (Clic Manual)", Toast.LENGTH_SHORT).show()
                        autoNavigate()
                    }
                }
            }
        }
    }
    
    override fun onInterrupt() {}

    private fun autoNavigate() {
        if (!AppPrefs.isAutoNavEnabled(this)) return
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
        
        Toast.makeText(this, "Evaluado: \$${effectivePayout} -> ${if(shouldAccept) "ACEPTAR" else "RECHAZAR"}", Toast.LENGTH_SHORT).show()

        if (AppPrefs.isAutoClickEnabled(this)) {
            val ok = if (shouldAccept) AutoAcceptRejectOptimizer.clickAcceptButton(root, this) 
                     else AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            
            if (ok && shouldAccept) {
                Toast.makeText(this, "DashPilot: Abriendo Maps (Automático)", Toast.LENGTH_SHORT).show()
                autoNavigate()
            } else if (!ok) {
                AutoAcceptRejectOptimizer.resetOfferCycle()
            }
        } else {
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
KTEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "ADB no encontrado. Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "MANUAL NAV v2.3.0: Separated Auto-Click and Auto-Nav with UI toggles, triggering Maps on manual click" || true
git push origin main
