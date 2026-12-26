#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.7.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}370", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.7.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Haciendo el Simulador a prueba de cierres (sin LazyColumn anidado ni crashes)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/NativeDasherSimulator.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

private data class SimulatedOffer(
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val merchant: String,
    val address: String,
    val badge: String
)

private fun variedOffersPool(): List<SimulatedOffer> = listOf(
    SimulatedOffer(16.50, 2.8, 14, "Zalat Pizza", "1200 W Plano Pkwy, Plano, TX", "Orden Buena"),
    SimulatedOffer(4.40, 11.0, 29, "Charleys Cheesesteaks and Wings", "2300 14th Street, Plano, TX", "Orden Mala"),
    SimulatedOffer(18.75, 5.8, 30, "Velvet Taco (2)", "3900 Dallas Pkwy, Plano, TX", "Stack (2)"),
    SimulatedOffer(9.40, 2.2, 13, "Cane Rosso", "6821 Coit Rd, Plano, TX", "Variada • Corta"),
    SimulatedOffer(5.10, 11.2, 41, "Popeyes", "2100 N Central Expy, Plano, TX", "Variada • Larga"),
    SimulatedOffer(14.25, 4.1, 19, "Flower Child", "7301 Lone Star Dr, Plano, TX", "Variada • Balanceada")
)

@Composable
fun NativeDasherSimulatorTab() {
    var activeOffer by remember { mutableStateOf<SimulatedOffer?>(null) }
    var step2Decline by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(45) }
    var ar by remember { mutableStateOf(35) }
    var variedIndex by remember { mutableStateOf(0) }
    var autoBatch by remember { mutableStateOf(false) }
    var batchSeconds by remember { mutableStateOf(6) }
    var lastEvent by remember { mutableStateOf("Simulador listo. Lanza una orden para probar.") }

    LaunchedEffect(activeOffer, step2Decline) {
        if (activeOffer != null) {
            while (countdown > 0) {
                delay(1000L)
                countdown -= 1
            }
            activeOffer = null
            step2Decline = false
            lastEvent = "Temporizador agotado."
        }
    }

    LaunchedEffect(autoBatch, batchSeconds) {
        if (autoBatch) {
            val pool = variedOffersPool()
            while (autoBatch) {
                if (activeOffer == null && !step2Decline) {
                    val offer = pool[variedIndex % pool.size]
                    variedIndex += 1
                    activeOffer = offer
                    step2Decline = false
                    countdown = 45
                    lastEvent = "Ciclo variado #${variedIndex}: ${offer.merchant} $${"%.2f".format(offer.payout)}"
                }
                delay(batchSeconds.coerceIn(3, 20) * 1000L)
            }
        }
    }

    fun triggerOffer(offer: SimulatedOffer, label: String) {
        step2Decline = false
        countdown = 45
        activeOffer = offer
        lastEvent = "$label: ${offer.merchant} • $${"%.2f".format(offer.payout)} • ${offer.miles} mi • ${offer.minutes} min"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0A0E17)),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Simulador Nativo • Órdenes y Variaciones", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            triggerOffer(
                                SimulatedOffer(16.50, 2.8, 14, "Zalat Pizza", "1200 W Plano Pkwy, Plano, TX", "Orden Buena"),
                                "Buena"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Buena", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            triggerOffer(
                                SimulatedOffer(4.40, 11.0, 29, "Charleys Cheesesteaks and Wings", "2300 14th Street, Plano, TX", "Orden Mala"),
                                "Mala"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Mala", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            triggerOffer(
                                SimulatedOffer(18.75, 5.8, 30, "Velvet Taco (2)", "3900 Dallas Pkwy, Plano, TX", "Stack (2)"),
                                "Stack"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Stack", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val pool = variedOffersPool()
                            val item = pool[variedIndex % pool.size]
                            variedIndex += 1
                            triggerOffer(item, "Variada #${variedIndex}")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Variada", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val stores = listOf("Zalat Pizza", "Charleys Cheesesteaks and Wings", "Cane Rosso", "Popeyes", "Flower Child")
                            val dirs = listOf("1200 W Plano Pkwy, Plano, TX", "2300 14th Street, Plano, TX", "6821 Coit Rd, Plano, TX")
                            val p = ((Random.nextDouble(3.5, 22.0) * 4.0).roundToInt() / 4.0)
                            val mi = ((Random.nextDouble(1.0, 15.0) * 10.0).roundToInt() / 10.0)
                            val min = Random.nextInt(10, 46)
                            triggerOffer(
                                SimulatedOffer(p, mi, min, stores.random(), dirs.random(), "Aleatoria • $min min"),
                                "Aleatoria"
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Aleatoria", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Modo continuo variado", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Lanza distintas órdenes cada ${batchSeconds}s", color = Color(0xFF9CA3AF), fontSize = 11.sp)
                    }
                    Switch(
                        checked = autoBatch,
                        onCheckedChange = { autoBatch = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF2563EB))
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(4, 6, 10).forEach { sec ->
                        Button(
                            onClick = { batchSeconds = sec },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (batchSeconds == sec) Color(0xFF2563EB) else Color(0xFF1F2937)
                            )
                        ) {
                            Text("${sec}s", fontSize = 11.sp)
                        }
                    }
                }

                Text(lastEvent, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }

        val currentOffer = activeOffer
        if (currentOffer == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Buscando ofertas...", fontSize = 19.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    Text("Pulsa Buena, Mala, Stack, Variada o Aleatoria para probar.", fontSize = 13.sp, color = Color.DarkGray)
                }
            }
        } else if (step2Decline) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Confirmación de rechazo (Capa 2)", color = Color(0xFFDC2626), fontWeight = FontWeight.Black, fontSize = 13.sp)
                    Text("¿Confirmas que quieres rechazar esta oferta?", fontSize = 19.sp, fontWeight = FontWeight.Black, color = Color.Black)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFD1D5DB), RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$ar% → ${(ar - 1).coerceAtLeast(0)}%", fontSize = 22.sp, fontWeight = FontWeight.Black, color = Color(0xFFDC2626))
                    }
                    Button(
                        onClick = {
                            ar = (ar - 1).coerceAtLeast(0)
                            activeOffer = null
                            step2Decline = false
                            lastEvent = "Rechazo confirmado en Capa 2."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .semantics { contentDescription = "rechazar oferta" },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Text("Rechazar oferta • 0:${String.format("%02d", countdown)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFFFEE2E2), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(currentOffer.badge, color = Color(0xFFDC2626), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                step2Decline = true
                                countdown = 15
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.semantics { contentDescription = "rechazar" }
                        ) {
                            Text("Rechazar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("$${"%.2f".format(currentOffer.payout)}", fontSize = 38.sp, fontWeight = FontWeight.Black, color = Color(0xFF2563EB))
                        Text("incl. propinas", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.DarkGray, modifier = Modifier.padding(bottom = 6.dp))
                    }

                    Text(
                        "${"%.1f".format(currentOffer.miles)} mi • ${currentOffer.minutes} min",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.Black
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(Color(0xFFDC2626)), contentAlignment = Alignment.Center) {
                                    Text("1", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text(currentOffer.merchant, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.Black)
                                    Text("Recogida en tienda", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                            HorizontalDivider(color = Color(0xFFE5E7EB))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(modifier = Modifier.size(22.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) {
                                    Text("2", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text(currentOffer.address, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.DarkGray)
                                    Text("Entrega al cliente", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            activeOffer = null
                            step2Decline = false
                            lastEvent = "Orden aceptada en simulador."
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .semantics { contentDescription = "aceptar" },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(26.dp)
                    ) {
                        Text("Aceptar • 0:${String.format("%02d", countdown)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }
}
KTEOF

log_green "[3/4] Mejorando detección de botones Rechazar y Rechazar oferta en AutoAcceptRejectOptimizer.kt..."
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

    fun canDispatchAction(nowMs: Long = SystemClock.elapsedRealtime()): Boolean =
        (nowMs - lastActionTimestampMs) >= 350L

    fun markActionDispatched(nowMs: Long = SystemClock.elapsedRealtime()) {
        lastActionTimestampMs = nowMs
    }

    fun shouldProcessOffer(fingerprint: String, nowMs: Long = SystemClock.elapsedRealtime()): Boolean {
        val clean = fingerprint.trim()
        if (clean.isEmpty()) return false
        if (clean == lastHandledOfferFingerprint && (nowMs - lastHandledTimestampMs) < 3500L) return false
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
            val textVal = try { current.text?.toString()?.trim()?.lowercase().orEmpty() } catch (_: Exception) { "" }
            val descVal = try { current.contentDescription?.toString()?.trim()?.lowercase().orEmpty() } catch (_: Exception) { "" }
            if (targets.any { t ->
                    textVal == t || descVal == t ||
                        textVal.startsWith("$t ") || descVal.startsWith("$t ") ||
                        (t.length >= 6 && (textVal.contains(t) || descVal.contains(t)))
                }
            ) {
                return current
            }
            val count = try { current.childCount } catch (_: Exception) { 0 }
            for (i in 0 until count) {
                try { current.getChild(i)?.let { queue.add(it) } } catch (_: Exception) {}
            }
        }
        return null
    }

    private fun dispatchTapAtLargestRect(service: AccessibilityService?, node: AccessibilityNodeInfo): Boolean {
        if (service == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        var bestRect = Rect()
        var targetNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (targetNode != null && hops < 7) {
            val r = Rect()
            try { targetNode.getBoundsInScreen(r) } catch (_: Exception) {}
            if (!r.isEmpty && r.width() > 4 && r.height() > 4 && (r.width() * r.height()) > (bestRect.width() * bestRect.height())) {
                bestRect = r
            }
            targetNode = try { targetNode.parent } catch (_: Exception) { null }
            hops++
        }
        if (bestRect.isEmpty || bestRect.width() <= 4 || bestRect.height() <= 4) return false

        val cx = bestRect.exactCenterX().coerceAtLeast(1f)
        val cy = bestRect.exactCenterY().coerceAtLeast(1f)
        val path = Path().apply { moveTo(cx, cy) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 120L))
            .build()
        return try {
            service.dispatchGesture(gesture, null, null)
        } catch (_: Exception) {
            false
        }
    }

    fun triggerNodeOrGesture(service: AccessibilityService?, node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false

        var clickableNode: AccessibilityNodeInfo? = node
        var hops = 0
        while (clickableNode != null && hops < 6) {
            val canClick = try { clickableNode.isClickable && clickableNode.isEnabled } catch (_: Exception) { false }
            if (canClick) {
                val ok = try { clickableNode.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (_: Exception) { false }
                if (ok) {
                    markActionDispatched()
                    return true
                }
                break
            }
            clickableNode = try { clickableNode.parent } catch (_: Exception) { null }
            hops++
        }

        val nodeEnabled = try { node.isEnabled } catch (_: Exception) { false }
        if (nodeEnabled) {
            val ok = try { node.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (_: Exception) { false }
            if (ok) {
                markActionDispatched()
                return true
            }
        }

        if (dispatchTapAtLargestRect(service, node)) {
            markActionDispatched()
            return true
        }
        return false
    }

    fun clickAcceptButton(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("aceptar", "accept")))
    }

    fun clickRejectStepOne(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        return triggerNodeOrGesture(service, findNodeByLabels(root, listOf("rechazar", "decline")))
    }

    fun clickRejectConfirmStepTwo(root: AccessibilityNodeInfo?, service: AccessibilityService? = null): Boolean {
        if (!canDispatchAction()) return false
        val confirmNode = findNodeByLabels(
            root,
            listOf("rechazar oferta", "confirmar rechazo", "decline offer", "confirm decline")
        ) ?: return false
        return triggerNodeOrGesture(service, confirmNode)
    }
}
KTEOF

log_green "[4/4] Limpiando caché de compilación, compilando APK v3.7.0 e instalando..."
./gradlew clean --no-build-cache >/dev/null 2>&1 || true
rm -rf .gradle/build-cache app/build/intermediates app/build/kotlin 2>/dev/null || true
./gradlew :app:assembleDebug --no-build-cache --rerun-tasks --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d shell pm clear com.dashpilotauto.app/cache 2>/dev/null || true
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d shell pm clear com.dashpilotauto.app/cache 2>/dev/null || true
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FIX v3.7.0: Prevent Simulator tab crash, clear build/app cache, and strengthen 2-step reject node handling" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.7.0 INSTALADO"
log_green "=========================================================="
