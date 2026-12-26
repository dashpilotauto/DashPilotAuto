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
CURRENT_CODE=${CURRENT_CODE:-91}
NEXT_CODE=$((CURRENT_CODE + 1))

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.9.1"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.9.1"
export TARGET_NOTES="Novedades de DashPilotAuto v0.9.1 (Build ${NEXT_CODE}):
• Elimina el simulador DD anterior y lo reemplaza por el nuevo Simulador interactivo estilo web dentro de la app.
• Permite ajustar filtros en vivo (pago minimo, $/mi, millas max, minutos max, paradas) y probar Orden Buena, Orden Mala, Stack (2) y Modo Automatico Continuo con rechazo en 2 pasos y Event Log en vivo."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE} y version.json..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(ver_code),
    "versionName": ver_name,
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/v{ver_name}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Escribiendo WebStyleDasherSimulator.kt y reemplazando el simulador DD en DashPilotScreen.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/WebStyleDasherSimulator.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.overlay.BubbleEnhancements
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SimulatedDasherOffer(
    val id: Int,
    val amount: Double,
    val hasPlus: Boolean,
    val miles: Double,
    val minutes: Int,
    val stops: Int,
    val storeName: String,
    val dropoffAddress: String,
    val hasGateCode: Boolean = false
) {
    val dollarsPerMile: Double
        get() = if (miles <= 0.1) amount else amount / miles

    val formattedAmount: String
        get() = String.format(Locale.US, "$%.2f%s", amount, if (hasPlus) "+" else "")
}

@Composable
fun WebStyleDasherSimulatorTab(modifier: Modifier = Modifier) {
    // Filtros ajustables en vivo dentro del simulador
    var showFiltersPanel by remember { mutableStateOf(true) }
    var minPayout by remember { mutableFloatStateOf(7.50f) }
    var minDollarsPerMile by remember { mutableFloatStateOf(1.75f) }
    var maxMiles by remember { mutableFloatStateOf(6.5f) }
    var maxMinutes by remember { mutableFloatStateOf(28f) }
    var maxStops by remember { mutableIntStateOf(2) }
    var autoEvaluateSim by remember { mutableStateOf(true) }

    // Estado de la orden activa y confirmación en 2 pasos
    var offerCounter by remember { mutableIntStateOf(1) }
    var activeOffer by remember {
        mutableStateOf<SimulatedDasherOffer?>(
            SimulatedDasherOffer(
                id = 1,
                amount = 16.50,
                hasPlus = false,
                miles = 2.8,
                minutes = 14,
                stops = 1,
                storeName = "Velvet Taco • Legacy West",
                dropoffAddress = "911 N Peak St, Dallas, TX 75204",
                hasGateCode = true
            )
        )
    }
    var showConfirmRejectModal by remember { mutableStateOf(false) }
    var offerSecondsLeft by remember { mutableIntStateOf(45) }
    var confirmSecondsLeft by remember { mutableIntStateOf(15) }
    var continuousAutoLoop by remember { mutableStateOf(false) }

    // Contadores de sesión simulada
    var acceptedCount by remember { mutableIntStateOf(0) }
    var rejectedCount by remember { mutableIntStateOf(0) }
    var simulatedEarnings by remember { mutableDoubleStateOf(0.0) }
    val eventLogs = remember {
        mutableStateListOf<String>(
            "[Inicio] Simulador interactivo listo. Ajusta tus filtros arriba o lanza una orden."
        )
    }

    fun appendLog(msg: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        eventLogs.add(0, "[$ts] $msg")
        while (eventLogs.size > 30) {
            eventLogs.removeAt(eventLogs.lastIndex)
        }
    }

    fun evaluateOfferAgainstFilters(offer: SimulatedDasherOffer): Pair<Boolean, String> {
        if (offer.amount < minPayout) {
            return false to String.format(Locale.US, "Pago $%.2f < mín. $%.2f", offer.amount, minPayout)
        }
        if (offer.dollarsPerMile < minDollarsPerMile) {
            return false to String.format(Locale.US, "$%.2f/mi < mín. $%.2f/mi", offer.dollarsPerMile, minDollarsPerMile)
        }
        if (offer.miles > maxMiles) {
            return false to String.format(Locale.US, "%.1f mi > máx. %.1f mi", offer.miles, maxMiles)
        }
        if (offer.minutes > maxMinutes.toInt()) {
            return false to "${offer.minutes} min > máx. ${maxMinutes.toInt()} min"
        }
        if (offer.stops > maxStops) {
            return false to "${offer.stops} paradas > máx. $maxStops"
        }
        return true to String.format(Locale.US, "Cumple filtros ($%.2f/mi • %.1f mi)", offer.dollarsPerMile, offer.miles)
    }

    fun launchOffer(template: SimulatedDasherOffer) {
        val nextId = offerCounter + 1
        offerCounter = nextId
        val newOffer = template.copy(id = nextId)
        activeOffer = newOffer
        showConfirmRejectModal = false
        offerSecondsLeft = 45
        confirmSecondsLeft = 15

        val (ok, reason) = evaluateOfferAgainstFilters(newOffer)
        BubbleEnhancements.updateLiveOfferDiagnosis(
            amount = newOffer.amount,
            miles = newOffer.miles,
            minutes = newOffer.minutes,
            stops = newOffer.stops,
            accepted = ok,
            reason = reason,
            hasGateCode = newOffer.hasGateCode
        )
        appendLog("Nueva oferta #${newOffer.id}: ${newOffer.formattedAmount} • ${newOffer.miles} mi (${newOffer.storeName}) -> $reason")
    }

    fun performAccept(offer: SimulatedDasherOffer, autoTriggered: Boolean = false) {
        acceptedCount += 1
        simulatedEarnings += offer.amount
        val prefix = if (autoTriggered) "AUTO-ACEPTADA" else "ACEPTADA"
        appendLog("$prefix: ${offer.formattedAmount} (${offer.storeName})")
        activeOffer = null
        showConfirmRejectModal = false
    }

    fun performRejectStep1(offer: SimulatedDasherOffer, autoTriggered: Boolean = false) {
        val prefix = if (autoTriggered) "AUTO-RECHAZO Paso 1" else "Rechazo Paso 1"
        appendLog("$prefix: Pulsado 'Rechazar' en ${offer.formattedAmount}")
        showConfirmRejectModal = true
        confirmSecondsLeft = 15
    }

    fun performRejectStep2Confirm(offer: SimulatedDasherOffer, autoTriggered: Boolean = false) {
        rejectedCount += 1
        val prefix = if (autoTriggered) "AUTO-RECHAZO Paso 2" else "Rechazo Paso 2"
        appendLog("$prefix: Pulsado 'Rechazar oferta' • Orden descartada")
        activeOffer = null
        showConfirmRejectModal = false
    }

    // Temporizador de oferta y ejecución automática simulada si el interruptor está activo
    LaunchedEffect(activeOffer?.id, showConfirmRejectModal, autoEvaluateSim) {
        val current = activeOffer ?: return@LaunchedEffect
        if (!showConfirmRejectModal) {
            if (autoEvaluateSim) {
                delay(1100L)
                val (ok, _) = evaluateOfferAgainstFilters(current)
                if (ok) {
                    performAccept(current, autoTriggered = true)
                    return@LaunchedEffect
                } else {
                    performRejectStep1(current, autoTriggered = true)
                    return@LaunchedEffect
                }
            }
            while (offerSecondsLeft > 0 && activeOffer?.id == current.id && !showConfirmRejectModal) {
                delay(1000L)
                offerSecondsLeft -= 1
            }
            if (offerSecondsLeft == 0 && activeOffer?.id == current.id) {
                appendLog("Tiempo agotado en oferta #${current.id}")
                activeOffer = null
            }
        } else {
            if (autoEvaluateSim) {
                delay(850L)
                performRejectStep2Confirm(current, autoTriggered = true)
                return@LaunchedEffect
            }
            while (confirmSecondsLeft > 0 && activeOffer?.id == current.id && showConfirmRejectModal) {
                delay(1000L)
                confirmSecondsLeft -= 1
            }
            if (confirmSecondsLeft == 0 && activeOffer?.id == current.id) {
                performRejectStep2Confirm(current, autoTriggered = false)
            }
        }
    }

    // Modo Automático Continuo (4s)
    LaunchedEffect(continuousAutoLoop) {
        val samplePool = listOf(
            SimulatedDasherOffer(0, 16.50, false, 2.8, 14, 1, "Velvet Taco • Legacy West", "911 N Peak St, Dallas, TX", true),
            SimulatedDasherOffer(0, 4.25, false, 8.4, 31, 1, "Wingstop • Greenville Ave", "4924 Greenville Ave, Dallas, TX", false),
            SimulatedDasherOffer(0, 18.75, true, 5.8, 25, 2, "Zalat Pizza + Cane Rosso", "Plano Pkwy, Plano, TX", true),
            SimulatedDasherOffer(0, 6.00, false, 7.1, 27, 1, "Dollar General • Garland", "Garland Rd, Dallas, TX", false),
            SimulatedDasherOffer(0, 13.25, true, 3.4, 16, 1, "Chick-fil-A • Preston Rd", "Preston Rd, Plano, TX", false)
        )
        var idx = 0
        while (continuousAutoLoop) {
            if (activeOffer == null) {
                launchOffer(samplePool[idx % samplePool.size])
                idx++
            }
            delay(4000L)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Cabecera del Simulador estilo Web + botón para mostrar/ocultar filtros
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Simulador Interactivo de Órdenes",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = String.format(Locale.US, "Aceptadas: %d ($%.2f) • Rechazadas: %d", acceptedCount, simulatedEarnings, rejectedCount),
                            color = Color(0xFF93C5FD),
                            fontSize = 12.sp
                        )
                    }

                    FilledTonalButton(
                        onClick = { showFiltersPanel = !showFiltersPanel },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Ajustar filtros",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (showFiltersPanel) "Ocultar Filtros" else "Ajustar Filtros",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Interruptor de evaluación automática dentro del simulador
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ejecución Automática en Simulador",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = if (autoEvaluateSim) "Auto-acepta y rechaza en 2 pasos según tus filtros" else "Manual: pulsa tú mismo Aceptar o Rechazar",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = autoEvaluateSim,
                        onCheckedChange = { autoEvaluateSim = it }
                    )
                }

                // Panel ajustable de filtros en vivo
                if (showFiltersPanel) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF1E293B),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Filtros en Vivo del Simulador",
                                color = Color(0xFF38BDF8),
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )

                            SimFilterSliderRow(
                                label = "Pago mínimo",
                                valueText = String.format(Locale.US, "$%.2f", minPayout),
                                value = minPayout,
                                range = 3f..25f,
                                onValueChange = { minPayout = (it * 4).toInt() / 4f }
                            )
                            SimFilterSliderRow(
                                label = "Mínimo $/milla",
                                valueText = String.format(Locale.US, "$%.2f/mi", minDollarsPerMile),
                                value = minDollarsPerMile,
                                range = 0.75f..4.0f,
                                onValueChange = { minDollarsPerMile = (it * 4).toInt() / 4f }
                            )
                            SimFilterSliderRow(
                                label = "Millas máximas",
                                valueText = String.format(Locale.US, "%.1f mi", maxMiles),
                                value = maxMiles,
                                range = 1f..15f,
                                onValueChange = { maxMiles = (it * 2).toInt() / 2f }
                            )
                            SimFilterSliderRow(
                                label = "Minutos máximos",
                                valueText = "${maxMinutes.toInt()} min",
                                value = maxMinutes,
                                range = 10f..60f,
                                onValueChange = { maxMinutes = it.toInt().toFloat() }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Paradas máximas: $maxStops",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(1, 2, 3).forEach { count ->
                                        FilterChip(
                                            selected = maxStops == count,
                                            onClick = { maxStops = count },
                                            label = { Text("$count", fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Botones de lanzamiento rápido (igual que el simulador web)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            launchOffer(
                                SimulatedDasherOffer(
                                    id = 0,
                                    amount = 16.50,
                                    hasPlus = false,
                                    miles = 2.8,
                                    minutes = 14,
                                    stops = 1,
                                    storeName = "Velvet Taco • Legacy West",
                                    dropoffAddress = "911 N Peak St, Dallas, TX 75204",
                                    hasGateCode = true
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Orden Buena",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            launchOffer(
                                SimulatedDasherOffer(
                                    id = 0,
                                    amount = 4.25,
                                    hasPlus = false,
                                    miles = 8.4,
                                    minutes = 31,
                                    stops = 1,
                                    storeName = "Wingstop • Greenville Ave",
                                    dropoffAddress = "4924 Greenville Ave, Dallas, TX",
                                    hasGateCode = false
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Orden Mala",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    Button(
                        onClick = {
                            launchOffer(
                                SimulatedDasherOffer(
                                    id = 0,
                                    amount = 18.75,
                                    hasPlus = true,
                                    miles = 5.8,
                                    minutes = 25,
                                    stops = 2,
                                    storeName = "Zalat Pizza + Cane Rosso",
                                    dropoffAddress = "Plano Pkwy, Plano, TX",
                                    hasGateCode = true
                                )
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Stack (2)",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                OutlinedButton(
                    onClick = { continuousAutoLoop = !continuousAutoLoop },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (continuousAutoLoop) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                        contentDescription = "Modo automático continuo",
                        tint = if (continuousAutoLoop) Color(0xFFEF4444) else Color(0xFF38BDF8),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (continuousAutoLoop) "Detener Modo Automático Continuo" else "Modo Automático Continuo (4s)",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Tarjeta de Oferta Estilo DoorDash Dasher o Modal de Confirmación en 2 Pasos
        val offer = activeOffer
        if (offer != null) {
            val (meetsFilters, filterVerdict) = evaluateOfferAgainstFilters(offer)

            if (!showConfirmRejectModal) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            width = 2.dp,
                            color = if (meetsFilters) Color(0xFF16A34A) else Color(0xFFDC2626),
                            shape = RoundedCornerShape(20.dp)
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (meetsFilters) Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                            ) {
                                Text(
                                    text = if (meetsFilters) "RENTABLE • $filterVerdict" else "NO CONVIENE • $filterVerdict",
                                    color = if (meetsFilters) Color(0xFF166534) else Color(0xFF991B1B),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }

                            Text(
                                text = "0:${String.format(Locale.US, "%02d", offerSecondsLeft)}",
                                color = Color(0xFFDC2626),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column {
                                Text(
                                    text = offer.formattedAmount,
                                    fontSize = 32.sp,
                                    fontWeight = FontWeight.Black,
                                    color = Color(0xFF111827)
                                )
                                Text(
                                    text = "incl. propinas • ${String.format(Locale.US, "$%.2f/mi", offer.dollarsPerMile)}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF4B5563)
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFF1F5F9)
                            ) {
                                Text(
                                    text = "${offer.stops} ${if (offer.stops == 1) "parada" else "paradas"} (${offer.miles} mi) • ${offer.minutes} min",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0xFFE5E7EB))

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = offer.storeName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = Color(0xFF111827)
                            )
                            Text(
                                text = offer.dropoffAddress,
                                fontSize = 12.sp,
                                color = Color(0xFF4B5563)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { performRejectStep1(offer, autoTriggered = false) },
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = "Rechazar",
                                    color = Color(0xFF111827),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp
                                )
                            }

                            Button(
                                onClick = { performAccept(offer, autoTriggered = false) },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700)),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                            ) {
                                Text(
                                    text = "Aceptar",
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            } else {
                // Paso 2: Modal de confirmación "¿Confirmas que quieres rechazar esta oferta?"
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(2.dp, Color(0xFFDC2626), RoundedCornerShape(20.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "¿Confirmas que quieres rechazar esta oferta?",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF111827)
                        )
                        Text(
                            text = "Confirmación en 2 pasos • Tiempo restante: 0:${String.format(Locale.US, "%02d", confirmSecondsLeft)}",
                            fontSize = 12.sp,
                            color = Color(0xFF4B5563)
                        )

                        Button(
                            onClick = { performRejectStep2Confirm(offer, autoTriggered = false) },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Text(
                                text = "Rechazar oferta",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }

                        OutlinedButton(
                            onClick = { showConfirmRejectModal = false },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Volver a la oferta",
                                color = Color(0xFF111827),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF1F5F9),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = null,
                        tint = Color(0xFF2563EB)
                    )
                    Text(
                        text = "Sin oferta activa en pantalla. Pulsa Orden Buena, Orden Mala o Stack (2) para probar.",
                        fontSize = 12.sp,
                        color = Color(0xFF334155)
                    )
                }
            }
        }

        // Event Log en vivo
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0B1120)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Event Log en Vivo",
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    TextButton(
                        onClick = { eventLogs.clear() },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                    ) {
                        Text("Limpiar", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    }
                }

                if (eventLogs.isEmpty()) {
                    Text(
                        text = "Sin eventos registrados.",
                        color = Color(0xFF64748B),
                        fontSize = 11.sp
                    )
                } else {
                    eventLogs.take(8).forEach { entry ->
                        Text(
                            text = entry,
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SimFilterSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, color = Color(0xFFE2E8F0), fontSize = 11.sp)
            Text(text = valueText, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier.height(26.dp)
        )
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path
import re

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Reemplazar llamadas al simulador DD antiguo en el routing de pestañas por WebStyleDasherSimulatorTab()
    patterns = [
        r'\bSimuladorDDTab\s*\([^)]*\)',
        r'\bDoorDashSimulatorTab\s*\([^)]*\)',
        r'\bSimuladorTab\s*\([^)]*\)',
        r'\bDDSimulatorScreen\s*\([^)]*\)'
    ]
    replaced = False
    for pat in patterns:
        if re.search(pat, stxt):
            stxt = re.sub(pat, 'WebStyleDasherSimulatorTab()', stxt)
            replaced = True

    # Renombrar etiquetas visibles "Simulador DD" -> "Simulador"
    stxt = stxt.replace('"Simulador DD"', '"Simulador"')
    stxt = stxt.replace('Simulador DD', 'Simulador')

    screen.write_text(stxt, encoding="utf-8")
    print(f"DashPilotScreen.kt actualizado (simulador DD reemplazado={replaced}).")
PYEOF

log_green "[3/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde..."
LOG_FILE="/tmp/dashpilot_v091_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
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

log_green "[4/4] Subiendo cambios a GitHub (main), publicando Release ${TARGET_TAG} y verificando SHA-256..."
git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): replace DD simulator with interactive web-style Dasher simulator and live filter controls" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
