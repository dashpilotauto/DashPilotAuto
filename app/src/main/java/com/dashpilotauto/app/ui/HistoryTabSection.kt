package com.dashpilotauto.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.OrderHistoryRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HistoryTabFilterMode(val label: String) {
    ACEPTADAS("Aceptadas"),
    TODAS("Todas"),
    RECHAZADAS("Rechazadas")
}

private fun startOfTodayMs(): Long {
    val cal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

private fun startOfWeekMondayMs(): Long {
    val cal = Calendar.getInstance().apply {
        firstDayOfWeek = Calendar.MONDAY
        set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

@Composable
fun HistoryTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    val historyList by AppPrefs.historyRecords.collectAsState()

    var filterMode by remember { mutableStateOf(HistoryTabFilterMode.ACEPTADAS) }
    var editingRecord by remember { mutableStateOf<OrderHistoryRecord?>(null) }
    var showAddAcceptedDialog by remember { mutableStateOf(false) }

    val dayStart = remember { startOfTodayMs() }
    val weekStart = remember { startOfWeekMondayMs() }

    val acceptedOrders = remember(historyList) { historyList.filter { it.accepted } }
    val dayAcceptedSum = remember(acceptedOrders, dayStart) {
        acceptedOrders.filter { it.timestampMs >= dayStart }.sumOf { it.payout }
    }
    val dayAcceptedCount = remember(acceptedOrders, dayStart) {
        acceptedOrders.count { it.timestampMs >= dayStart }
    }
    val weekAcceptedSum = remember(acceptedOrders, weekStart) {
        acceptedOrders.filter { it.timestampMs >= weekStart }.sumOf { it.payout }
    }
    val weekAcceptedCount = remember(acceptedOrders, weekStart) {
        acceptedOrders.count { it.timestampMs >= weekStart }
    }
    val totalAcceptedEarnings = remember(acceptedOrders) {
        acceptedOrders.sumOf { it.payout }
    }

    val visibleRecords = remember(historyList, filterMode) {
        when (filterMode) {
            HistoryTabFilterMode.ACEPTADAS -> historyList.filter { it.accepted }
            HistoryTabFilterMode.TODAS -> historyList
            HistoryTabFilterMode.RECHAZADAS -> historyList.filter { !it.accepted }
        }
    }

    val formatter = remember { SimpleDateFormat("EEE HH:mm", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Color(0xFF22C55E).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Control de Ganancias (Aceptadas)",
                        color = Color(0xFF4ADE80),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Button(
                        onClick = { showAddAcceptedDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Guardar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.elevatedSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("HOY ($dayAcceptedCount)", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(dayAcceptedSum)}", color = Color(0xFF4ADE80), fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.elevatedSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("SEMANA LUN-DOM ($weekAcceptedCount)", color = theme.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("$${"%.2f".format(weekAcceptedSum)}", color = theme.secondaryAccent, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                Surface(
                    color = theme.elevatedSurface,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Total acumulado (${acceptedOrders.size} aceptadas)", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("$${"%.2f".format(totalAcceptedEarnings)}", color = Color(0xFF22C55E), fontSize = 15.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryTabFilterMode.entries.forEach { mode ->
                val selected = filterMode == mode
                Button(
                    onClick = { filterMode = mode },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) theme.primaryAccent else theme.elevatedSurface
                    )
                ) {
                    Text(mode.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                }
            }
            if (historyList.isNotEmpty()) {
                IconButton(onClick = { AppPrefs.clearHistory(context) }) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Borrar todo", tint = Color(0xFFF87171))
                }
            }
        }

        if (visibleRecords.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Aún no hay órdenes guardadas en este filtro.",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            visibleRecords.forEach { record ->
                val accent = if (record.accepted) Color(0xFF22C55E) else Color(0xFFEF4444)
                val lineAddress = record.customerAddress.ifBlank { record.address }.ifBlank { "Sin dirección" }
                val customerLabel = record.customerName.ifBlank { "Cliente no detectado" }

                Card(
                    colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (record.accepted) "ACEPTADA" else "RECHAZADA",
                                color = accent,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp
                            )
                            Text(
                                text = formatter.format(Date(record.timestampMs)),
                                color = theme.textSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Text(record.merchant, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)

                        if (record.accepted) {
                            Text(
                                text = "Cliente: $customerLabel",
                                color = theme.secondaryAccent,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Text(
                                text = lineAddress,
                                color = theme.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        } else if (record.address.isNotBlank() && record.address != "Sin dirección") {
                            Text(record.address, color = theme.textSecondary, fontSize = 12.sp, maxLines = 1)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$${"%.2f".format(record.payout)}", color = accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text("${"%.1f".format(record.miles)} mi", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${record.minutes} min", color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { editingRecord = record }) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("Editar", color = theme.textPrimary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { AppPrefs.deleteHistoryRecord(context, record.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFF87171))
                                Spacer(Modifier.width(4.dp))
                                Text("Eliminar", color = Color(0xFFF87171), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    val currentEdit = editingRecord
    if (currentEdit != null) {
        HistoryOrderEditorDialog(
            theme = theme,
            title = "Editar orden",
            initial = currentEdit,
            onDismiss = { editingRecord = null },
            onSave = { saved ->
                AppPrefs.updateHistoryRecord(context, saved)
                editingRecord = null
            }
        )
    }

    if (showAddAcceptedDialog) {
        HistoryOrderEditorDialog(
            theme = theme,
            title = "Guardar orden aceptada",
            initial = OrderHistoryRecord(
                id = System.currentTimeMillis(),
                timestampMs = System.currentTimeMillis(),
                merchant = "",
                address = "",
                payout = 0.0,
                miles = 0.0,
                minutes = 0,
                accepted = true,
                reason = "Guardada manualmente en control",
                customerName = "",
                customerAddress = ""
            ),
            onDismiss = { showAddAcceptedDialog = false },
            onSave = { created ->
                AppPrefs.addHistoryRecord(context, created.copy(accepted = true))
                showAddAcceptedDialog = false
            }
        )
    }
}

@Composable
private fun HistoryOrderEditorDialog(
    theme: AppThemeStyle,
    title: String,
    initial: OrderHistoryRecord,
    onDismiss: () -> Unit,
    onSave: (OrderHistoryRecord) -> Unit
) {
    var merchant by remember(initial.id) { mutableStateOf(initial.merchant) }
    var customerName by remember(initial.id) { mutableStateOf(initial.customerName) }
    var customerAddress by remember(initial.id) {
        mutableStateOf(initial.customerAddress.ifBlank { initial.address })
    }
    var payoutText by remember(initial.id) { mutableStateOf("%.2f".format(initial.payout)) }
    var milesText by remember(initial.id) { mutableStateOf("%.1f".format(initial.miles)) }
    var minutesText by remember(initial.id) { mutableStateOf(initial.minutes.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = theme.cardSurface,
        title = { Text(title, color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it },
                    label = { Text("Tienda / Restaurante", fontSize = 11.sp) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("Nombre del cliente", fontSize = 11.sp) },
                    singleLine = true
                )
                OutlinedTextField(
                    value = customerAddress,
                    onValueChange = { customerAddress = it },
                    label = { Text("Dirección del cliente", fontSize = 11.sp) },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = payoutText,
                        onValueChange = { payoutText = it },
                        label = { Text("Pago ($)", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = milesText,
                        onValueChange = { milesText = it },
                        label = { Text("Millas", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it },
                        label = { Text("Min", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pVal = payoutText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val mVal = milesText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val minVal = minutesText.trim().toIntOrNull() ?: 0
                    onSave(
                        initial.copy(
                            merchant = merchant.trim().ifBlank { "Orden DoorDash" },
                            customerName = customerName.trim(),
                            customerAddress = customerAddress.trim(),
                            address = customerAddress.trim().ifBlank { initial.address.ifBlank { "Sin dirección" } },
                            payout = pVal,
                            miles = mVal,
                            minutes = minVal
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = theme.textSecondary)
            }
        }
    )
}
