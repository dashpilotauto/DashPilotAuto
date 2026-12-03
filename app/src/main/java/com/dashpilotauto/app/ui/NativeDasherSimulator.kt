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
    SimulatedOffer(18.50, 3.2, 16, "Zalat Pizza", "1200 W Plano Pkwy, Plano, TX", "Orden variada • Alta propina"),
    SimulatedOffer(5.25, 9.6, 38, "Wingstop", "1445 Los Rios Blvd, Plano, TX", "Orden variada • Ruta larga"),
    SimulatedOffer(21.40, 6.1, 29, "Velvet Taco (2)", "3900 Dallas Pkwy, Plano, TX", "Stack 2 entregas"),
    SimulatedOffer(8.90, 2.1, 13, "Cane Rosso", "6821 Coit Rd, Plano, TX", "Orden variada • Corta"),
    SimulatedOffer(4.75, 1.4, 24, "Popeyes", "2100 N Central Expy, Plano, TX", "Orden variada • Espera lenta"),
    SimulatedOffer(14.80, 4.5, 21, "Flower Child", "7301 Lone Star Dr, Plano, TX", "Orden variada • Balanceada")
)

@Composable
fun NativeDasherSimulatorTab() {
    var activeOffer by remember { mutableStateOf<SimulatedOffer?>(null) }
    var step2Decline by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(45) }
    var ar by remember { mutableStateOf(38) }
    var variedIndex by remember { mutableStateOf(0) }
    var autoBatch by remember { mutableStateOf(false) }
    var batchSeconds by remember { mutableStateOf(6) }
    var lastEvent by remember { mutableStateOf("Simulador listo. Selecciona o lanza una orden.") }

    LaunchedEffect(activeOffer?.merchant, activeOffer?.payout, step2Decline) {
        if (activeOffer != null) {
            while (countdown > 0) {
                delay(1000L)
                countdown -= 1
            }
            activeOffer = null
            step2Decline = false
            lastEvent = "Tiempo agotado en oferta simulada."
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
                    countdown = 45
                    step2Decline = false
                    lastEvent = "Variada #${variedIndex}: ${offer.merchant} $${"%.2f".format(offer.payout)}"
                }
                delay((batchSeconds.coerceIn(3, 20)) * 1000L)
            }
        }
    }

    fun launchOffer(offer: SimulatedOffer, tag: String) {
        activeOffer = offer
        step2Decline = false
        countdown = 45
        lastEvent = "$tag: ${offer.merchant} • $${"%.2f".format(offer.payout)} • ${offer.miles} mi • ${offer.minutes} min"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E17))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Lanzador de Órdenes del Simulador", color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            launchOffer(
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
                            launchOffer(
                                SimulatedOffer(4.25, 8.4, 34, "Wingstop", "1445 Los Rios Blvd, Plano, TX", "Orden Mala"),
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
                            launchOffer(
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
                            val chosen = pool[variedIndex % pool.size]
                            variedIndex += 1
                            launchOffer(chosen, "Variada #${variedIndex}")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Variada (Ciclo)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            val merchants = listOf("Zalat Pizza", "Wingstop", "Cane Rosso", "Popeyes", "Flower Child")
                            val streets = listOf("1200 W Plano Pkwy, Plano, TX", "7301 Lone Star Dr, Plano, TX", "6821 Coit Rd, Plano, TX")
                            val p = ((Random.nextDouble(3.5, 22.0) * 4.0).roundToInt() / 4.0)
                            val mi = ((Random.nextDouble(1.0, 15.0) * 10.0).roundToInt() / 10.0)
                            val min = Random.nextInt(10, 46)
                            val m = merchants.random()
                            val dir = streets.random()
                            launchOffer(
                                SimulatedOffer(p, mi, min, m, dir, "Aleatoria • $min min"),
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
                        Text("Lanzamiento continuo variado", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Cada $batchSeconds seg lanza una orden distinta", color = Color(0xFF9CA3AF), fontSize = 11.sp)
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
                    Text("Usa los botones de arriba para lanzar una orden y probar el autoclick.", fontSize = 13.sp, color = Color.DarkGray)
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
