#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v2.8.0 (Simulador 100% Nativo Compose)..."
python3 - <<'PYEOF'
import re
from pathlib import Path
gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists(): gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}280", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}2.8.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/4] Creando el Simulador Nativo de DoorDash (Jetpack Compose)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/NativeDasherSimulator.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

data class SimulatedOffer(
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val merchant: String,
    val address: String,
    val badge: String
)

@Composable
fun NativeDasherSimulatorTab() {
    var activeOffer by remember { mutableStateOf<SimulatedOffer?>(null) }
    var step2Decline by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(45) }
    var totalEarnings by remember { mutableStateOf(0.0) }
    var ar by remember { mutableStateOf(38) }
    var logs by remember { mutableStateOf(listOf("Simulador Nativo Iniciado. Listo para pruebas.")) }

    // Temporizador
    LaunchedEffect(activeOffer, step2Decline) {
        if (activeOffer != null) {
            while (countdown > 0) {
                delay(1000L)
                countdown--
            }
            // Timeout
            activeOffer = null
            step2Decline = false
            logs = listOf("[Timeout] Orden ignorada") + logs
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFE8EEF5))) {
        // 1. Falso Mapa de Fondo
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawPath(
                path = Path().apply {
                    moveTo(size.width * 0.4f, 0f)
                    lineTo(size.width * 0.4f, size.height)
                },
                color = Color(0xFFF59E0B),
                style = Stroke(width = 12f)
            )
            drawPath(
                path = Path().apply {
                    moveTo(0f, size.height * 0.3f)
                    lineTo(size.width, size.height * 0.35f)
                },
                color = Color(0xFFF59E0B),
                style = Stroke(width = 12f)
            )
            drawCircle(color = Color(0x332563EB), radius = 100f, center = Offset(size.width * 0.5f, size.height * 0.6f))
            drawCircle(color = Color(0xFF2563EB), radius = 20f, center = Offset(size.width * 0.5f, size.height * 0.6f))
            drawCircle(color = Color.White, radius = 10f, center = Offset(size.width * 0.5f, size.height * 0.6f))
        }

        Column(modifier = Modifier.fillMaxSize()) {
            // 2. Cabecera (Status y Ganancias)
            Row(
                modifier = Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.95f)).padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF10B981)))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(if (activeOffer != null) "¡Nueva entrega!" else "Buscando pedidos...", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.Black)
                        Text("Plano / North Dallas", fontSize = 12.sp, color = Color.Gray)
                    }
                }
                Box(modifier = Modifier.background(Color(0xFF10B981), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Text("$${String.format("%.2f", totalEarnings)}", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }

            // 3. Panel de Control QA
            Card(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("QA Panel: Lanzar Órdenes", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                activeOffer = SimulatedOffer(16.50, 2.8, 14, "Zalat Pizza", "Legacy West", "Pago elevado para Platinum")
                                countdown = 45; step2Decline = false
                                logs = listOf("Orden Buena lanzada: $16.50") + logs
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(0.dp)
                        ) { Text("Buena", fontSize = 11.sp) }
                        
                        Button(
                            onClick = {
                                activeOffer = SimulatedOffer(4.25, 8.4, 34, "Wingstop", "Greenville Ave", "Pedido estándar")
                                countdown = 45; step2Decline = false
                                logs = listOf("Orden Mala lanzada: $4.25") + logs
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF43F5E)),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(0.dp)
                        ) { Text("Mala", fontSize = 11.sp) }
                        
                        Button(
                            onClick = {
                                activeOffer = SimulatedOffer(18.75, 5.8, 30, "Velvet Taco (2)", "Dallas", "2 pedidos")
                                countdown = 45; step2Decline = false
                                logs = listOf("Stack lanzado: $18.75") + logs
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(0.dp)
                        ) { Text("Stack", fontSize = 11.sp) }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(modifier = Modifier.fillMaxWidth().height(60.dp).background(Color.Black, RoundedCornerShape(8.dp)).padding(8.dp)) {
                        Text(logs.take(3).joinToString("\n"), color = Color(0xFF32D74B), fontSize = 10.sp, lineHeight = 14.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // 4. Tarjetas de Oferta (Idéntico a DoorDash)
            if (activeOffer == null) {
                // Estado Inactivo
                Box(modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).padding(24.dp)) {
                    Column {
                        Text("Buscando ofertas...", fontSize = 20.sp, fontWeight = FontWeight.Black, color = Color.Black)
                        Text("Estás en una zona muy activa.", fontSize = 14.sp, color = Color.Gray)
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            } else if (step2Decline) {
                // Paso 2: Confirmar Rechazo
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

                        Button(
                            onClick = {
                                ar -= 1
                                activeOffer = null
                                step2Decline = false
                                logs = listOf("[Manual/Bot] Oferta Rechazada 100%") + logs
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(28.dp)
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
                // Paso 1: Tarjeta de Oferta Activa
                Box(modifier = Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).padding(20.dp)) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Box(modifier = Modifier.background(Color(0xFFFFF1F2), RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(activeOffer!!.badge, color = Color(0xFFF43F5E), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            // Botón de Rechazo (Paso 1)
                            Button(
                                onClick = {
                                    step2Decline = true
                                    countdown = 15
                                    logs = listOf("[Manual/Bot] Clic en Rechazar (Paso 1)") + logs
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF3F4F6)),
                                shape = RoundedCornerShape(20.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Rechazar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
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
                                    Column {
                                        Text(activeOffer!!.merchant, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.Black)
                                        Text("Recogida estimada en 4 min", fontSize = 12.sp, color = Color.Gray)
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFE5E7EB))
                                Row {
                                    Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(Color.Black), contentAlignment = Alignment.Center) { Text("2", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(activeOffer!!.address, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.DarkGray)
                                        Text("Punto de entrega al cliente", fontSize = 12.sp, color = Color.Gray)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Botón de Aceptar
                        Button(
                            onClick = {
                                totalEarnings += activeOffer!!.payout
                                activeOffer = null
                                logs = listOf("[Manual/Bot] Orden Aceptada Exitosamente") + logs
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(28.dp)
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
}
KTEOF

log_green "[3/4] Cambiando el Enrutamiento al Simulador Nativo en DashPilotApp.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

app_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotApp.kt")
if app_path.exists():
    content = app_path.read_text(encoding="utf-8")
    content = content.replace("WebStyleDasherSimulatorTab()", "NativeDasherSimulatorTab()")
    app_path.write_text(content, encoding="utf-8")
PYEOF

log_green "[4/4] Limpiando el Servicio de Accesibilidad para usar SOLO Clics Nativos 100% Puros..."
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
        
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
            val nodeText = event.source?.text?.toString()?.lowercase() ?: event.source?.contentDescription?.toString()?.lowercase() ?: ""
            val rawText = event.text?.joinToString(" ")?.lowercase() ?: ""
            
            if (nodeText.contains("aceptar") || nodeText.contains("accept") || rawText.contains("aceptar") || rawText.contains("accept")) {
                if (AppPrefs.isAutoNavEnabled(this)) {
                    Toast.makeText(this, "Maps abierto por Clic Manual", Toast.LENGTH_SHORT).show()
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
            if (AppPrefs.isAutoRejectEnabled(this)) AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            return
        }

        val hasAccept = outTexts.any { it.contains("aceptar", true) || it.contains("accept", true) }
        val hasReject = outTexts.any { it.contains("rechazar", true) || it.contains("decline", true) }
        if (!hasAccept || !hasReject) return

        val joined = outTexts.joinToString(" | ")
        val payoutMatch = Regex("""\$\s*(\d+(?:\.\d+)?)""").find(joined)
        val milesMatch = Regex("""(\d+(?:\.\d+)?)\s*(mi|miles|millas)""", RegexOption.IGNORE_CASE).find(joined)
        val timeMatch = Regex("""(\d+)\s*(min|minutos|minutes)""", RegexOption.IGNORE_CASE).find(joined)
        
        val payout = payoutMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: return
        val miles = milesMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 1.0
        val minutes = timeMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        if (!AutoAcceptRejectOptimizer.shouldProcessOffer("$payout-$miles")) return
        
        val minPayout = AppPrefs.getMinPayout(this).toDouble()
        val minDpm = AppPrefs.getMinDpm(this).toDouble()
        val maxMiles = AppPrefs.getMaxMiles(this).toDouble()
        val maxTime = AppPrefs.getMaxTime(this)

        val storeName = joined
        val storeProfile = RouteIntelligenceSuite.getStoreSpeedProfile(storeName)
        var effectivePayout = payout
        if (storeProfile == RouteIntelligenceSuite.StoreSpeedProfile.TRAP) effectivePayout -= 3.0
        
        val dpm = if (miles > 0.1) effectivePayout / miles else effectivePayout
        
        val shouldAccept = effectivePayout >= minPayout && dpm >= minDpm && miles <= maxMiles && minutes <= maxTime
        
        val verdict = if(shouldAccept) "ACEPTAR" else "RECHAZAR"
        Toast.makeText(this, "Eval: \$${effectivePayout} | ${minutes}m -> $verdict", Toast.LENGTH_SHORT).show()

        val autoAcc = AppPrefs.isAutoAcceptEnabled(this)
        val autoRej = AppPrefs.isAutoRejectEnabled(this)

        if (shouldAccept && autoAcc) {
            val ok = AutoAcceptRejectOptimizer.clickAcceptButton(root, this)
            if (ok && AppPrefs.isAutoNavEnabled(this)) autoNavigate()
            if (!ok) AutoAcceptRejectOptimizer.resetOfferCycle()
        } else if (!shouldAccept && autoRej) {
            val ok = AutoAcceptRejectOptimizer.clickRejectStepOneOrConfirm(root, this)
            if (!ok) AutoAcceptRejectOptimizer.resetOfferCycle()
        } else {
            AutoAcceptRejectOptimizer.resetOfferCycle()
        }
    }
}
KTEOF

log_green "[5/5] Compilando APK v2.8.0 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "ADB no encontrado. Usa el botón RUN en Android Studio."
fi

git add -A
git commit -m "NATIVE SIMULATOR v2.8.0: Replaced WebView with 100% Native Compose UI for flawless accessibility clicks" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: SIMULADOR 100% NATIVO INSTALADO (v2.8.0)"
log_green "IMPORTANTE: Ve a Ajustes de Android, apaga la Accesibilidad de DashPilotAuto y vuélvela a encender."
log_green "=========================================================="
