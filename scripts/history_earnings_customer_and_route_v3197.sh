#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.19.7..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3197", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.19.7{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Ampliando OrderHistoryRecord y funciones de edición/eliminación/totales Lun-Dom en AppPrefs.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

old_record = """data class OrderHistoryRecord(
    val id: Long,
    val timestampMs: Long,
    val merchant: String,
    val address: String,
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val accepted: Boolean,
    val reason: String
)"""

new_record = """data class OrderHistoryRecord(
    val id: Long,
    val timestampMs: Long,
    val merchant: String,
    val address: String,
    val payout: Double,
    val miles: Double,
    val minutes: Int,
    val accepted: Boolean,
    val reason: String,
    val customerName: String = "",
    val customerAddress: String = ""
)"""

if old_record in txt:
    txt = txt.replace(old_record, new_record)

# Asegura serialización y deserialización segura con customerName y customerAddress
old_ser = """            obj.put("accepted", item.accepted)
            obj.put("reason", item.reason)"""

new_ser = """            obj.put("accepted", item.accepted)
            obj.put("reason", item.reason)
            obj.put("customerName", item.customerName)
            obj.put("customerAddress", item.customerAddress)"""

if old_ser in txt:
    txt = txt.replace(old_ser, new_ser)

old_deser = """                    accepted = obj.optBoolean("accepted", false),
                    reason = obj.optString("reason", "")
                )"""

new_deser = """                    accepted = obj.optBoolean("accepted", false),
                    reason = obj.optString("reason", ""),
                    customerName = obj.optString("customerName", ""),
                    customerAddress = obj.optString("customerAddress", "")
                )"""

if old_deser in txt:
    txt = txt.replace(old_deser, new_deser)

mgmt_funcs = """
    fun updateHistoryRecord(context: Context, updated: OrderHistoryRecord) {
        val next = _historyRecords.value.map { if (it.id == updated.id) updated else it }
        _historyRecords.value = next
        persistHistory(context, next)
    }

    fun deleteHistoryRecord(context: Context, recordId: Long) {
        val next = _historyRecords.value.filterNot { it.id == recordId }
        _historyRecords.value = next
        persistHistory(context, next)
    }

    fun enrichAcceptedOrderCustomer(context: Context, customerName: String, customerAddress: String) {
        val cleanName = customerName.trim()
        val cleanAddr = customerAddress.trim()
        if (cleanName.isBlank() && cleanAddr.isBlank()) return
        val current = _historyRecords.value
        val idx = current.indexOfFirst { it.accepted }
        if (idx >= 0) {
            val item = current[idx]
            val mergedCust = if (cleanName.isNotBlank()) cleanName else item.customerName
            val mergedAddr = if (cleanAddr.isNotBlank() && cleanAddr != "Dirección pendiente") cleanAddr else item.customerAddress
            if (mergedCust != item.customerName || mergedAddr != item.customerAddress) {
                val updated = item.copy(customerName = mergedCust, customerAddress = mergedAddr)
                val next = current.toMutableList().apply { set(idx, updated) }
                _historyRecords.value = next
                persistHistory(context, next)
            }
        }
        val bState = _bubbleState.value
        if (bState.hasOffer && cleanName.isNotBlank()) {
            _bubbleState.value = bState.copy(
                address = if (cleanAddr.isNotBlank()) "Cliente: $cleanName • $cleanAddr" else "Cliente: $cleanName"
            )
        }
    }
"""

if "updateHistoryRecord" not in txt:
    txt = txt.replace("    fun clearHistory(context: Context)", mgmt_funcs + "\n    fun clearHistory(context: Context)")

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/5] Añadiendo opciones 'Empezar la ruta' y guardando cliente/dirección al aceptar en DashPilotAccessibilityService.kt..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt")
txt = p.read_text(encoding="utf-8")

# Añade etiquetas adicionales de empezar la ruta
txt = txt.replace(
    '"ir a la tienda", "navigate", "navegar", "ruta"',
    '"empezar la ruta", "start route", "ir a la tienda", "navegar a la tienda", "ruta a entrega", "navigate", "navegar", "start navigation", "ruta"'
)

# Al detectar info de cliente en entrega, enriquece la última orden aceptada y la burbuja
old_upsert = """        if (customerDelivery != null) {
            val active = pendingEval
            AppPrefs.upsertCustomerOrder("""

new_upsert = """        if (customerDelivery != null) {
            val active = pendingEval
            AppPrefs.enrichAcceptedOrderCustomer(
                context = applicationContext,
                customerName = customerDelivery.first,
                customerAddress = customerDelivery.second
            )
            AppPrefs.upsertCustomerOrder("""

if old_upsert in txt:
    txt = txt.replace(old_upsert, new_upsert)

# Al aceptar por autoclick, incluye nombre y dirección de cliente si ya se conocen y muestra el nombre en la burbuja
old_acc_hist = """                    AppPrefs.addHistoryRecord(
                        applicationContext,
                        OrderHistoryRecord(
                            id = System.currentTimeMillis(),
                            timestampMs = System.currentTimeMillis(),
                            merchant = merchant,
                            address = address.ifBlank { "Sin dirección" },
                            payout = payout,
                            miles = miles,
                            minutes = minutes,
                            accepted = true,
                            reason = reasonText
                        )
                    )
                    AppPrefs.updateBubbleOffer(
                        hasOffer = true,
                        phase = "DESPUES",
                        merchant = merchant,
                        address = address.ifBlank { "Sin dirección" },
                        payout = payout,
                        miles = miles,
                        minutes = minutes,
                        verdict = "ACEPTADO",
                        statusSummary = "Aceptado automáticamente • $reasonText"
                    )"""

new_acc_hist = """                    val currentCust = AppPrefs.activeCustomerName.value.trim()
                    val bubbleAddrWithCust = if (currentCust.isNotBlank()) {
                        "Cliente: $currentCust • ${address.ifBlank { "Sin dirección" }}"
                    } else {
                        address.ifBlank { "Sin dirección" }
                    }
                    AppPrefs.addHistoryRecord(
                        applicationContext,
                        OrderHistoryRecord(
                            id = System.currentTimeMillis(),
                            timestampMs = System.currentTimeMillis(),
                            merchant = merchant,
                            address = address.ifBlank { "Sin dirección" },
                            payout = payout,
                            miles = miles,
                            minutes = minutes,
                            accepted = true,
                            reason = reasonText,
                            customerName = currentCust,
                            customerAddress = address.ifBlank { "Sin dirección" }
                        )
                    )
                    AppPrefs.updateBubbleOffer(
                        hasOffer = true,
                        phase = "DESPUES",
                        merchant = merchant,
                        address = bubbleAddrWithCust,
                        payout = payout,
                        miles = miles,
                        minutes = minutes,
                        verdict = "ACEPTADO",
                        statusSummary = if (currentCust.isNotBlank()) "Aceptado • Cliente: $currentCust" else "Aceptado automáticamente • $reasonText"
                    )"""

if old_acc_hist in txt:
    txt = txt.replace(old_acc_hist, new_acc_hist)

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/5] Creando HistoryTabSection.kt con control de ganancias (Día, Semana Lun-Dom), cliente, dirección, editar, eliminar y guardar..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt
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

private enum class HistoryFilterMode(val label: String) {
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

    var filterMode by remember { mutableStateOf(HistoryFilterMode.ACEPTADAS) }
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
            HistoryFilterMode.ACEPTADAS -> historyList.filter { it.accepted }
            HistoryFilterMode.TODAS -> historyList
            HistoryFilterMode.RECHAZADAS -> historyList.filter { !it.accepted }
        }
    }

    val formatter = remember { SimpleDateFormat("EEE HH:mm", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Panel de control de ganancias: Día, Semana (Lun-Dom) y Total Aceptadas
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

        // Selector de vista y limpieza
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HistoryFilterMode.entries.forEach { mode ->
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
            visibleRecords.forEach { item ->
                val accent = if (item.accepted) Color(0xFF22C55E) else Color(0xFFEF4444)
                val lineAddress = item.customerAddress.ifBlank { item.address }.ifBlank { "Sin dirección" }
                val customerLabel = item.customerName.ifBlank { "Cliente no detectado" }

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
                                text = if (item.accepted) "ACEPTADA" else "RECHAZADA",
                                color = accent,
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp
                            )
                            Text(
                                text = formatter.format(Date(item.timestampMs)),
                                color = theme.textSecondary,
                                fontSize = 11.sp
                            )
                        }

                        Text(item.merchant, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)

                        if (item.accepted) {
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
                        } else if (item.address.isNotBlank() && item.address != "Sin dirección") {
                            Text(item.address, color = theme.textSecondary, fontSize = 12.sp, maxLines = 1)
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("$${"%.2f".format(item.payout)}", color = accent, fontWeight = FontWeight.Black, fontSize = 14.sp)
                            Text("${"%.1f".format(item.miles)} mi", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("${item.minutes} min", color = Color(0xFFFBBF24), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { editingRecord = item }) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("Editar", color = theme.textPrimary, fontSize = 12.sp)
                            }
                            TextButton(onClick = { AppPrefs.deleteHistoryRecord(context, item.id) }) {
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
KTEOF

log_green "[5/5] Conectando HistoryTabSection en DashPilotScreen.kt y compilando v3.19.7..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.19.6", "DashPilotAuto • v3.19.7")

old_hist_branch = re.compile(
    r"            AppMenuTab\.HISTORIAL -> \{.*?\n            \}",
    re.DOTALL
)
new_hist_branch = """            AppMenuTab.HISTORIAL -> {
                item { HistoryTabSection(theme) }
            }"""

if old_hist_branch.search(txt):
    txt = old_hist_branch.sub(new_hist_branch, txt, count=1)

p.write_text(txt, encoding="utf-8")
PYEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "V3.19.7: Add start-route labels, auto-save accepted orders with customer & address, bubble customer reminder, and full History earnings/edit/delete control" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.19.7 COMPILADO"
log_green "=========================================================="
