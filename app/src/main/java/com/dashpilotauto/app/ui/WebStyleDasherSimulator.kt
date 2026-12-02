package com.dashpilotauto.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun WebStyleDasherSimulatorTab(modifier: Modifier = Modifier) {
    var step2Confirm by remember { mutableStateOf(false) }
    var currentOfferType by remember { mutableStateOf("BUENA") }
    
    var minPayout by remember { mutableFloatStateOf(7.5f) }
    var maxMiles by remember { mutableFloatStateOf(6.5f) }

    LaunchedEffect(step2Confirm) {
        if (step2Confirm) {
            delay(15000L)
            step2Confirm = false
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("SIMULADOR INTERACTIVO v1.1", color = Color(0xFF16A34A), fontWeight = FontWeight.Black, fontSize = 18.sp)
        
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ajuste de Filtros en Vivo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Pago Mínimo: $${minPayout}", color = Color(0xFF38BDF8))
                    Text("Millas Máximas: ${maxMiles}mi", color = Color(0xFF38BDF8))
                }
                Slider(value = minPayout, onValueChange = { minPayout = it }, valueRange = 3f..20f)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { currentOfferType = "BUENA"; step2Confirm = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))) { Text("Buena") }
                    Button(onClick = { currentOfferType = "MALA"; step2Confirm = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))) { Text("Mala") }
                    Button(onClick = { currentOfferType = "STACK"; step2Confirm = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))) { Text("Stack") }
                }
            }
        }

        val offerAmount = when(currentOfferType) { "BUENA" -> "$16.50"; "MALA" -> "$4.25"; else -> "$18.75+" }
        val offerDetails = when(currentOfferType) { "BUENA" -> "2.8 mi • 14 min"; "MALA" -> "8.4 mi • 31 min"; else -> "5.8 mi • 25 min (2 paradas)" }

        if (!step2Confirm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().border(2.dp, Color(0xFFE5E7EB), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(offerAmount, fontSize = 36.sp, fontWeight = FontWeight.Black, color = Color(0xFF111827))
                    Text(offerDetails, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4B5563))
                    Text("Velvet Taco • Legacy West", fontSize = 14.sp, color = Color(0xFF4B5563))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { step2Confirm = true }, modifier = Modifier.weight(1f).height(50.dp)) { Text("Rechazar", color = Color.Black, fontWeight = FontWeight.Bold) }
                        Button(onClick = { }, modifier = Modifier.weight(1.5f).height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700))) { Text("Aceptar", fontWeight = FontWeight.Bold) }
                    }
                }
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                modifier = Modifier.fillMaxWidth().border(3.dp, Color(0xFFDC2626), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("¿Confirmas que quieres rechazar esta oferta?", fontSize = 18.sp, fontWeight = FontWeight.Black, color = Color(0xFF111827))
                    Button(onClick = { step2Confirm = false }, modifier = Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700))) { Text("Rechazar oferta") }
                    OutlinedButton(onClick = { step2Confirm = false }, modifier = Modifier.fillMaxWidth()) { Text("Volver a la oferta", color = Color.Black) }
                }
            }
        }
    }
}
