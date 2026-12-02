package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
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

    LaunchedEffect(step2Confirm) {
        if (step2Confirm) {
            var left = 15
            while(left > 0) { delay(1000); left-- }
            step2Confirm = false
        }
    }

    Column(modifier = modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("SIMULADOR WEB MAESTRO", color = Color(0xFF16A34A), fontWeight = FontWeight.Black, fontSize = 18.sp)
        
        if (!step2Confirm) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().border(2.dp, Color(0xFFE5E7EB), RoundedCornerShape(20.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("$16.50", fontSize = 36.sp, fontWeight = FontWeight.Black)
                    Text("Velvet Taco • Legacy West\n911 N Peak St, Dallas, TX", fontSize = 14.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { step2Confirm = true }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4B5563))) { Text("Rechazar") }
                        Button(onClick = { }, modifier = Modifier.weight(1.5f), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEB1700))) { Text("Aceptar") }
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
                }
            }
        }
    }
}
