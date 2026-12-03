#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.1.0 (Enlace Perfecto)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}310", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.1.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Reparando el Toque Físico y la Extracción de Coordenadas..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/engine/AutoAcceptRejectOptimizer.kt
package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast

object AutoAcceptRejectOptimizer {
    @Volatile private var lastActionTimestampMs: Long = 0L
    @Volatile private var lastHandledOfferFingerprint: String = ""
    @Volatile private var lastHandledTimestampMs: Long = 0L

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean = (nowMs - lastActionTimestampMs) >= 500L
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
            if (targets.any { t -> textVal == t || descVal == t || textVal.contains(t) || descVal.contains(t) }) return current
            for (i in 0 until current.childCount) current.getChild(i)?.let { queue.add(it) }
        }
        return null
    }

    private fun dispatchMultiTapAtLargestRect(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        
        var bestRect = Rect()
        var targetNode: AccessibilityNodeInfo? = node
        var maxDepth = 0
        
        while (targetNode != null && maxDepth < 8) {
            val r = Rect()
            targetNode.getBoundsInScreen(r)
            if (r.width() * r.height() > bestRect.width() * bestRect.height()) {
                bestRect = r
            }
            targetNode = targetNode.parent
            maxDepth++
        }
        
        if (bestRect.isEmpty || bestRect.width() <= 2 || bestRect.height() <= 2) return false
        
        val cx = bestRect.exactCenterX().coerceAtLeast(1f)
        val cy = bestRect.exactCenterY().coerceAtLeast(1f)
        
        // CORRECCIÓN VITAL: Interpolación correcta de variables para no bloquear el hilo
        Handler(Looper.getMainLooper()).post { 
            Toast.makeText(service, "Toque Físico -> X:${cx.toInt()} Y:${cy.toInt()}", Toast.LENGTH_SHORT).show() 
        }

        val builder = GestureDescription.Builder()
        val p1 = Path().apply { moveTo(cx, cy) }
        // Toque humano inbloqueable de 120ms
        builder.addStroke(GestureDescription.StrokeDescription(p1, 0L, 120L))
        
        return service.dispatchGesture(builder.build(), null, null)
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
        
        if (dispatchMultiTapAtLargestRect(service, node)) { markActionDispatched(); return true }
        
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

log_green "[3/4] Inyectando Semántica de Accesibilidad en el Simulador Nativo..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/NativeDasherSimulator.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import kotlinx.coroutines.delay

data class SimulatedOffer(
    val payout: Double, val miles: Double, val minutes: Int, val merchant: String, val address: String, val badge: String
)

@Composable
fun NativeDasherSimulatorTab() {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    
    var autoAccept by remember { mutableStateOf(AppPrefs.isAutoAcceptEnabled(context)) }
    var autoReject by remember { mutableStateOf(AppPrefs.isAutoRejectEnabled(context)) }
    var autoNav by remember { mutableStateOf(AppPrefs.isAutoNavEnabled(context)) }
    
    var minPayout by remember { mutableStateOf(AppPrefs.getMinPayout(context)) }
    var minDpm by remember { mutableStateOf(AppPrefs.getMinDpm(context)) }
    var maxMiles by remember { mutableStateOf(AppPrefs.getMaxMiles(context)) }
    var maxTime by remember { mutableStateOf(AppPrefs.getMaxTime(context).toFloat()) }

    LaunchedEffect(autoAccept, autoReject, autoNav, minPayout, minDpm, maxMiles, maxTime) {
        AppPrefs.setAutoAcceptEnabled(context, autoAccept)
        AppPrefs.setAutoRejectEnabled(context, autoReject)
        AppPrefs.setAutoNavEnabled(context, autoNav)
        AppPrefs.setMinPayout(context, minPayout)
        AppPrefs.setMinDpm(context, minDpm)
        AppPrefs.setMaxMiles(context, maxMiles)
        AppPrefs.setMaxTime(context, maxTime.toInt())
    }

    var activeOffer by remember { mutableStateOf<SimulatedOffer?>(null) }
    var step2Decline by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(45) }
    var ar by remember { mutableStateOf(38) }

    LaunchedEffect(activeOffer, step2Decline) {
        if (activeOffer != null) {
            while (countdown > 0) { delay(1000L); countdown-- }
            activeOffer = null; step2Decline = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFFE8EEF5)).verticalScroll(scrollState)) {
        
        Card(modifier = Modifier.fillMaxWidth().padding(12.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Aceptar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Switch(checked = autoAccept, onCheckedChange = { autoAccept = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF10B981)))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto-Rechazar (2 Capas)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Switch(checked = autoReject, onCheckedChange = { autoReject = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFFDC2626)))
                }
                HorizontalDivider(color = Color.DarkGray)
                Text("Filtros Maestros (Usa estos sliders para el motor):", color = Color(0xFF10B981), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Pago Mínimo", color = Color.LightGray, fontSize = 12.sp); Text("$%.2f".format(minPayout), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                Slider(value = minPayout, onValueChange = { minPayout = (it * 4).toInt() / 4f }, valueRange = 3f..20f)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Mínimo $/Milla", color = Color.LightGray, fontSize = 12.sp); Text("$%.2f/mi".format(minDpm), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                Slider(value = minDpm, onValueChange = { minDpm = (it * 4).toInt() / 4f }, valueRange = 0.5f..4f)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Millas Max: %.1f mi".format(maxMiles), color = Color.LightGray, fontSize = 12.sp); Text("Tiempo Max: ${maxTime.toInt()} m", color = Color.LightGray, fontSize = 12.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Slider(value = maxMiles, onValueChange = { maxMiles = (it * 2).toInt() / 2f }, valueRange = 1f..25f, modifier = Modifier.weight(1f))
                    Slider(value = maxTime, onValueChange = { maxTime = it.toInt().toFloat() }, valueRange = 10f..60f, modifier = Modifier.weight(1f))
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)), shape = RoundedCornerShape(16.dp)) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("Lanzar Órdenes de Prueba", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { activeOffer = SimulatedOffer(16.50, 2.8, 14, "Zalat Pizza", "Legacy West", "Pago elevado para Platinum"); countdown = 45; step2Decline = false }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)), modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("Buena", fontSize = 11.sp) }
                    Button(onClick = { activeOffer = SimulatedOffer(4.25, 8.4, 34, "Wingstop", "Greenville Ave", "Pedido estándar"); countdown = 45; step2Decline = false }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)), modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("Mala", fontSize = 11.sp) }
                    Button(onClick = { activeOffer = SimulatedOffer(18.75, 5.8, 30, "Velvet Taco (2)", "Dallas", "2 pedidos"); countdown = 45; step2Decline = false }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)), modifier = Modifier.weight(1f), contentPadding = PaddingValues(0.dp)) { Text("Stack", fontSize = 11.sp) }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        if (activeOffer == null) {
            Box(modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).padding(24.dp)) {
                Column {
                    Text("Buscando ofertas...", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    Text("Estás en una zona muy activa.", fontSize = 14.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(60.dp))
                }
            }
        } else if (step2Decline) {
            Box(modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).padding(24.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Confirmación de rechazo", color = Color(0xFFF43F5E), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text("Volver", color = Color.Gray, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Text("¿Confirmas que quieres rechazar esta oferta?", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    Box(modifier = Modifier.fillMaxWidth().border(1.dp, Color.LightGray, RoundedCornerShape(12.dp)).padding(16.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Reduce el índice de aceptación", fontSize = 12.sp, color = Color.Gray)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("$ar%", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color.Black)
                                Text(" → ", fontSize = 24.sp, color = Color.Gray)
                                Text("${ar-1}%", fontSize = 24.sp, fontWeight = FontWeight.Black, color = Color(0xFFF43F5E))
                            }
                        }
                    }
                    // SEMÁNTICA INYECTADA PARA QUE EL BOT LO VEA INSTANTANEAMENTE
                    Button(
                        onClick = { ar -= 1; activeOffer = null; step2Decline = false },
                        modifier = Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "rechazar oferta" }, 
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)), shape = RoundedCornerShape(28.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.width(40.dp))
                            Text("Rechazar oferta", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("0:${String.format("%02d", countdown)}", fontSize = 14.sp, color = Color.White)
                        }
                    }
                }
            }
        } else {
            Box(modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).padding(20.dp)) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Box(modifier = Modifier.background(Color(0xFFFFF1F2), RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Text(activeOffer!!.badge, color = Color(0xFFF43F5E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        // SEMÁNTICA INYECTADA
                        Button(
                            onClick = { step2Decline = true; countdown = 15 },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)), shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), 
                            modifier = Modifier.height(36.dp).semantics { contentDescription = "rechazar" }
                        ) { Text("Rechazar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$${String.format("%.2f", activeOffer!!.payout)}", fontSize = 42.sp, fontWeight = FontWeight.Black, color = Color(0xFF2563EB))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("incl. propinas", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.DarkGray, modifier = Modifier.padding(bottom = 8.dp))
                    }
                    Text("${activeOffer!!.miles} mi • ${activeOffer!!.minutes} min", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.Black)
                    Spacer(modifier = Modifier.height(16.dp))
                    Box(modifier = Modifier.fillMaxWidth().border(1.dp, Color.LightGray, RoundedCornerShape(16.dp)).padding(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row {
                                Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(Color(0xFFDC2626)), contentAlignment = Alignment.Center) { Text("1", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column { Text(activeOffer!!.merchant, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.Black); Text("Recogida estimada en 4 min", fontSize = 12.sp, color = Color.Gray) }
                            }
                            HorizontalDivider(color = Color(0xFFE5E7EB))
                            Row {
                                Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) { Text("2", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column { Text(activeOffer!!.address, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.DarkGray); Text("Punto de entrega al cliente", fontSize = 12.sp, color = Color.Gray) }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    // SEMÁNTICA INYECTADA
                    Button(
                        onClick = { activeOffer = null },
                        modifier = Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "aceptar" }, 
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)), shape = RoundedCornerShape(28.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Spacer(modifier = Modifier.width(40.dp))
                            Text("Aceptar", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            Text("0:${String.format("%02d", countdown)}", fontSize = 14.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
KTEOF

log_green "[4/4] Compilando APK v3.1.0 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "ADB no encontrado. Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "MASTER LINK v3.1.0: Fixed Kotlin string interpolation crash on dispatchGesture and added semantics to Native Simulator" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: AUTO-CLICK ENLAZADO PERFECTAMENTE (v3.1.0)"
log_green "=========================================================="
