package com.dashpilotauto.app.ui

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.engine.AutoScheduleProfileManager

@Composable
fun AutoScheduleProfilesCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(AutoScheduleProfileManager.isEnabled(context)) }
    var slots by remember { mutableStateOf(AutoScheduleProfileManager.getSlots(context)) }
    var editingId by remember { mutableStateOf<String?>(null) }
    val activeSlot = remember(slots, enabled) { AutoScheduleProfileManager.currentSlot(context) }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (enabled) primaryAccent.copy(alpha = 0.7f) else textSecondary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Perfiles Automáticos por Horario",
                        color = textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        if (enabled && activeSlot != null) "Activo ahora: ${activeSlot.label}"
                        else "Ajusta Mín $, $/mi y Máx mi según la hora del día",
                        color = if (enabled) primaryAccent else textSecondary,
                        fontSize = 12.sp
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        AutoScheduleProfileManager.setEnabled(context, it)
                        if (it) {
                            val applied = AutoScheduleProfileManager.applyIfDue(context, force = true)
                            if (applied != null) {
                                Toast.makeText(context, "Perfil aplicado: ${applied.label}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }

            slots.forEach { slot ->
                val isCurrent = activeSlot?.id == slot.id
                val isEditing = editingId == slot.id
                Surface(
                    color = if (isCurrent) primaryAccent.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    slot.label + if (isCurrent) " • ACTUAL" else "",
                                    color = if (isCurrent) primaryAccent else textPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    "Mín $${"%.2f".format(slot.minPay)}  •  $${"%.2f".format(slot.minDpm)}/mi  •  Máx ${"%.1f".format(slot.maxMiles)} mi",
                                    color = textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            TextButton(onClick = { editingId = if (isEditing) null else slot.id }) {
                                Text(if (isEditing) "Cerrar" else "Editar", color = primaryAccent, fontSize = 12.sp)
                            }
                        }

                        if (isEditing) {
                            var payTxt by remember(slot.id) { mutableStateOf("%.2f".format(slot.minPay)) }
                            var dpmTxt by remember(slot.id) { mutableStateOf("%.2f".format(slot.minDpm)) }
                            var miTxt by remember(slot.id) { mutableStateOf("%.1f".format(slot.maxMiles)) }

                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = payTxt,
                                    onValueChange = { payTxt = it },
                                    label = { Text("Mín $", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = dpmTxt,
                                    onValueChange = { dpmTxt = it },
                                    label = { Text("$/mi", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = miTxt,
                                    onValueChange = { miTxt = it },
                                    label = { Text("Máx mi", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Button(
                                onClick = {
                                    val p = payTxt.toDoubleOrNull() ?: slot.minPay
                                    val d = dpmTxt.toDoubleOrNull() ?: slot.minDpm
                                    val m = miTxt.toDoubleOrNull() ?: slot.maxMiles
                                    AutoScheduleProfileManager.saveSlot(context, slot.id, p, d, m)
                                    slots = AutoScheduleProfileManager.getSlots(context)
                                    editingId = null
                                    if (enabled && isCurrent) {
                                        AutoScheduleProfileManager.applyIfDue(context, force = true)
                                    }
                                    Toast.makeText(context, "Horario guardado", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Guardar Horario")
                            }
                        }
                    }
                }
            }

            if (activeSlot != null) {
                OutlinedButton(
                    onClick = {
                        AutoScheduleProfileManager.applyIfDue(context, force = true)
                        Toast.makeText(context, "Filtros actualizados a ${activeSlot.label}", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Aplicar perfil actual ahora (${activeSlot.label})", fontSize = 12.sp)
                }
            }
        }
    }
}
