package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.BackupRestoreManager
import com.dashpilotauto.app.engine.GateCodeGeoEngine
import com.dashpilotauto.app.engine.HiddenTipRadar
import com.dashpilotauto.app.engine.NetEarningsEngine
import com.dashpilotauto.app.engine.VoiceCommandEngine

@Composable
fun RouteIntelligenceProPanel() {
    val context = LocalContext.current

    var gateLabel by remember { mutableStateOf("") }
    var gateCode by remember { mutableStateOf("") }
    var blackAddr by remember { mutableStateOf("") }
    var samplePay by remember { mutableStateOf("8.50") }
    var sampleMiles by remember { mutableStateOf("4.2") }
    var sampleItems by remember { mutableStateOf("6") }
    var statusMsg by remember { mutableStateOf("") }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copiado", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsAccordionCard(
            title = "Inteligencia en Ruta, GPS, Voz y Backup (Fase 3)",
            subtitle = "$/h neto · IRS · Portones · Lista Negra · Propina Oculta · JSON",
            initiallyExpanded = false
        ) {
            val payVal = samplePay.toDoubleOrNull() ?: 0.0
            val milesVal = sampleMiles.toDoubleOrNull() ?: 0.0
            val itemsVal = sampleItems.toIntOrNull() ?: 1
            val net = NetEarningsEngine.calculateNet(payVal, milesVal, 25.0)
            val tip = HiddenTipRadar.analyze(payVal, milesVal, itemsVal)

            Text(
                text = "Neto est.: $${"%.2f".format(net.netPay)} ($${"%.2f".format(net.netDollarsPerHour)}/h) · IRS: $${"%.2f".format(net.irsDeduction)}",
                color = Color(0xFF00E5A3),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Radar Propina: ${tip.confidenceScore}% (${tip.reason})",
                color = if (tip.isLikelyHiddenTip) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                fontSize = 11.sp
            )

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = samplePay, onValueChange = { samplePay = it },
                    label = { Text("Pago $", fontSize = 10.sp) }, singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = sampleMiles, onValueChange = { sampleMiles = it },
                    label = { Text("Millas", fontSize = 10.sp) }, singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = sampleItems, onValueChange = { sampleItems = it },
                    label = { Text("Ítems", fontSize = 10.sp) }, singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = gateLabel, onValueChange = { gateLabel = it },
                    label = { Text("Complejo / Portón", fontSize = 10.sp) }, singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = gateCode, onValueChange = { gateCode = it },
                    label = { Text("Código", fontSize = 10.sp) }, singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Button(
                onClick = {
                    if (gateLabel.isNotBlank() && gateCode.isNotBlank()) {
                        GateCodeGeoEngine.saveGateCode(GateCodeGeoEngine.SavedGateCode(gateLabel, gateCode, 0.0, 0.0))
                        statusMsg = "Portón guardado: $gateLabel ($gateCode) · Total: ${GateCodeGeoEngine.getAllGateCodes().size}"
                        gateLabel = ""; gateCode = ""
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            ) { Text("Guardar Código de Portón") }

            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = blackAddr, onValueChange = { blackAddr = it },
                label = { Text("Dirección Lista Negra", fontSize = 10.sp) }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = {
                    if (blackAddr.isNotBlank()) {
                        GateCodeGeoEngine.addBlacklistedAddress(blackAddr)
                        statusMsg = "Bloqueada: $blackAddr · Total: ${GateCodeGeoEngine.getBlacklistedAddresses().size}"
                        blackAddr = ""
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) { Text("Agregar a Lista Negra") }

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { copyText("Mensaje espera", VoiceCommandEngine.defaultWaitingMessage()) },
                    modifier = Modifier.weight(1f)
                ) { Text("Msg Espera", fontSize = 11.sp) }
                Button(
                    onClick = { copyText("Alerta SOS", VoiceCommandEngine.defaultPanicMessage()) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.weight(1f)
                ) { Text("SOS Pánico", fontSize = 11.sp) }
            }

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val json = BackupRestoreManager.exportToJson()
                        copyText("Backup JSON", json)
                        statusMsg = "Backup .json copiado al portapapeles"
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Exportar JSON", fontSize = 11.sp) }
                OutlinedButton(
                    onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                        val res = BackupRestoreManager.importFromJson(clip)
                        statusMsg = if (res.ok) "Restaurado: ${res.restoredGateCodes} portones, ${res.restoredBlacklist} bloqueadas"
                        else "Error JSON: ${res.error}"
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Importar JSON", fontSize = 11.sp) }
            }

            if (statusMsg.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(statusMsg, color = Color(0xFFFACC15), fontSize = 11.sp)
            }
        }
    }
}
