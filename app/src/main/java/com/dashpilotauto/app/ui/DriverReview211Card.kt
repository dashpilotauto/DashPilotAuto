package com.dashpilotauto.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DriverLedgerStore211
import com.dashpilotauto.app.engine.*
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun number211(raw: String) = raw.trim().replace(',', '.').toDoubleOrNull()
private fun decimal211(n: Double) = String.format(Locale.US, "%.2f", n)
private fun money211(n: Long) = decimal211(n / 100.0)

@Composable
private fun Field211(label: String, value: String, onChange: (String) -> Unit, numeric: Boolean = true) {
    OutlinedTextField(value = value, onValueChange = { if (it.length <= 24) onChange(it) },
        label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text))
}
@Composable
private fun <T> Pick211(label: String, selected: T, options: List<T>, title: (T) -> String, change: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) { Text(label + ": " + title(selected)) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { item -> DropdownMenuItem(text = { Text(title(item)) }, onClick = { change(item); open = false }) }
        }
    }
}
@Composable
fun DriverReview211Card(surface: Color, textColor: Color) {
    val history by AppPrefs.historyRecords.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    var pay by remember { mutableStateOf("5") }
    var mile by remember { mutableStateOf("1.5") }
    var hour by remember { mutableStateOf("20") }
    var max by remember { mutableStateOf("12") }
    var platform by remember { mutableStateOf("Todas") }
    var mpg by remember { mutableStateOf("30") }
    var gas by remember { mutableStateOf("") }
    var returnMiles by remember { mutableStateOf("0") }
    val platforms = remember(history) { listOf("Todas") + history.map { it.platformApp }.distinct().sorted() }
    val result = remember(expanded, history, platform, pay, mile, hour, max) {
        if (!expanded) return@remember null
        val p = number211(pay); val m = number211(mile); val h = number211(hour); val d = number211(max)
        if (p == null || m == null || h == null || d == null) null else
            DriverReview211.review(history.asSequence().filter { platform == "Todas" || it.platformApp == platform }
                .sortedByDescending { it.timestampMs }.take(500).map {
                    ReviewOffer(it.id, it.platformApp, it.merchant, it.payout, it.miles, it.minutes, it.accepted, it.tipAmount)
                }.toList(), ReviewThresholds(p, m, h, d))
    }
    Card(colors = CardDefaults.cardColors(containerColor = surface, contentColor = textColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Laboratorio de rentabilidad", style = MaterialTheme.typography.titleMedium)
            Text("Compara filtros con hasta 500 ofertas históricas, sin cambiar el autoclick.")
            OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) { Text(if (expanded) "Cerrar análisis" else "Simular filtros") }
            if (expanded) {
                Pick211("Plataforma", platform, platforms, { it }) { platform = it }
                Field211("Pago mínimo ($)", pay, { pay = it })
                Field211("Mínimo $/milla", mile, { mile = it })
                Field211("Mínimo $/hora", hour, { hour = it })
                Field211("Millas máximas", max, { max = it })
                result?.let { r ->
                    Text("Muestra: " + r.count + " · Incompletas: " + r.missing)
                    Text("Aceptadas registradas: " + r.accepted + " · Cumplen simulación: " + r.passing)
                    Text("Valor anunciado hipotético: $" + decimal211(r.passingPayout))
                    Text("Distancia anunciada: " + decimal211(r.passingMiles) + " mi · " + r.passingMinutes + " min")
                    Text("Propinas registradas: $" + decimal211(r.tips) + " (" + r.knownTips + " registros con dato)")
                    Field211("Rendimiento del vehículo (MPG)", mpg, { mpg = it })
                    Field211("Gasolina ($/galón)", gas, { gas = it })
                    Field211("Millas adicionales de regreso (total)", returnMiles, { returnMiles = it })
                    val extra = number211(returnMiles)?.takeIf { it.isFinite() && it >= 0 }
                    val fuel = extra?.let { DriverReview211.fuel(r.passingMiles + it, number211(mpg) ?: -1.0, number211(gas) ?: -1.0) }
                    if (fuel != null) Text("Combustible estimado: $" + decimal211(fuel) + " · Diferencia: $" + decimal211(r.passingPayout - fuel))
                    if (r.merchants.isNotEmpty()) {
                        Text("Comercios con más coincidencias", style = MaterialTheme.typography.titleSmall)
                        r.merchants.forEach { (merchant, count) -> Text(merchant + " · " + count) }
                    }
                    Text("No representa ingresos reales, tiempo conectado ni una predicción del mercado. Las millas adicionales son manuales; no son una ruta GPS.")
                } ?: Text("Introduce parámetros válidos.")
            }
        }
    }
}
@Composable
fun DriverLedger211Card(surface: Color, textColor: Color) {
    val auth by AuthManager.state.collectAsState()
    if (!auth.isLoggedIn || auth.email.isBlank()) return
    key(auth.email) { LedgerContent211(auth.email, surface, textColor) }
}
@Composable
private fun LedgerContent211(email: String, surface: Color, textColor: Color) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<LedgerRow>?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var amount by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(LedgerKind.INCOME) }
    var platform by remember { mutableStateOf(LedgerPlatform.DOORDASH) }
    var period by remember { mutableStateOf("Este mes") }
    var page by remember { mutableStateOf(0) }
    var target by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }
    var delete by remember { mutableStateOf<LedgerRow?>(null) }
    var confirmDuplicate by remember { mutableStateOf<LedgerRow?>(null) }
    var pendingExport by remember { mutableStateOf<List<LedgerRow>?>(null) }
    LaunchedEffect(email) {
        rows = withContext(Dispatchers.IO) { DriverLedgerStore211.read(context, email) }
        loaded = true
    }
    fun save(next: List<LedgerRow>) {
        if (busy) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { DriverLedgerStore211.save(context, email, next) }
            if (ok) { rows = next; amount = ""; editing = null; message = "Registro guardado." }
            else message = "No se pudo guardar. Verifica tu sesión y el límite de 5000 registros."
            busy = false
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val snapshot = pendingExport
        pendingExport = null
        if (uri != null && snapshot != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        check(DriverLedgerStore211.read(context, email) != null)
                        context.contentResolver.openOutputStream(uri, "wt")!!.bufferedWriter(Charsets.UTF_8).use {
                            it.write(DriverLedger211.csv(snapshot))
                        }
                    }.isSuccess
                }
                message = if (ok) "CSV exportado." else "No se pudo exportar."
            }
        }
    }
    val filtered = remember(rows, period) {
        val today = LocalDate.now().toString()
        rows.orEmpty().filter { period == "Todo" || (if (period == "Este mes") it.date.take(7) == today.take(7) else it.date.take(4) == today.take(4)) }
            .sortedByDescending { it.date }
    }
    val total = remember(filtered) { DriverLedger211.totals(filtered) }
    val currentPage = page.coerceIn(0, ((filtered.size - 1).coerceAtLeast(0)) / 15)
    Card(colors = CardDefaults.cardColors(containerColor = surface, contentColor = textColor)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Contabilidad personal PRO", style = MaterialTheme.typography.titleMedium)
            Text("Ingresos recibidos, gastos reales y millas de trabajo. Registro manual, separado de las ofertas aceptadas.")
            OutlinedButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) { Text(if (expanded) "Cerrar registro" else "Abrir registro") }
            if (expanded) {
                if (!loaded) Text("Cargando…")
                else if (rows == null) Text("Registro no disponible o dañado. No se sobrescribirá.")
                else {
                    Pick211("Período", period, listOf("Este mes", "Este año", "Todo"), { it }) { period = it; page = 0 }
                    Text("Ingresos $" + money211(total.income) + " · Gastos $" + money211(total.expenses))
                    Text("Saldo $" + money211(total.net) + " · Millas " + money211(total.miles))
                    Text("Saldo de los movimientos ingresados, no beneficio fiscal.")
                    Field211("Meta neta del período ($)", target, { target = it })
                    Field211("Días de trabajo planificados restantes", days, { days = it })
                    val targetCents = DriverReview211.units(target)
                    val plannedDays = days.toIntOrNull()?.takeIf { it in 1..366 }
                    if (targetCents != null && plannedDays != null) {
                        val gap = (targetCents - total.net).coerceAtLeast(0L)
                        Text("Falta $" + money211(gap) + " · Referencia diaria $" + decimal211(gap / 100.0 / plannedDays))
                    }
                    Field211("Fecha (AAAA-MM-DD)", date, { date = it }, false)
                    Pick211("Concepto", kind, LedgerKind.values().toList(), { it.label }) { kind = it }
                    Pick211("Plataforma", platform, LedgerPlatform.values().toList(), { it.label }) { platform = it }
                    Field211(if (kind == LedgerKind.BUSINESS_MILES) "Millas reales" else "Importe ($)", amount, { amount = it })
                    Button(enabled = !busy, onClick = {
                        val units = DriverReview211.units(amount)
                        val current = rows ?: return@Button
                        if (units == null || !DriverReview211.date(date)) message = "Fecha o valor inválido; usa hasta dos decimales."
                        else {
                            val item = LedgerRow(editing ?: UUID.randomUUID().toString(), date, kind, platform, units)
                            if (current.any { it.id != item.id && it.copy(id = item.id) == item }) confirmDuplicate = item
                            else save(listOf(item) + current.filter { it.id != item.id })
                        }
                    }) { Text(if (editing == null) "Registrar" else "Guardar edición") }
                    if (editing != null) TextButton(onClick = { editing = null; amount = "" }) { Text("Cancelar edición") }
                    OutlinedButton(enabled = !busy && filtered.isNotEmpty(), onClick = {
                        pendingExport = filtered.toList()
                        launcher.launch("DashPilot_movimientos.csv")
                    }) { Text("Exportar período CSV") }
                    Text("Movimientos: " + filtered.size)
                    Row {
                        TextButton(enabled = currentPage > 0, onClick = { page = currentPage - 1 }) { Text("Anterior") }
                        TextButton(enabled = (currentPage + 1) * 15 < filtered.size, onClick = { page = currentPage + 1 }) { Text("Siguiente") }
                    }
                    filtered.drop(currentPage * 15).take(15).forEach { item ->
                        Text(item.date + " · " + item.kind.label + " · " + item.platform.label + " · " + money211(item.units))
                        Row {
                            TextButton(enabled = !busy, onClick = {
                                editing = item.id; date = item.date; amount = money211(item.units); kind = item.kind; platform = item.platform
                            }) { Text("Editar") }
                            TextButton(enabled = !busy, onClick = { delete = item }) { Text("Eliminar") }
                        }
                        HorizontalDivider()
                    }
                    Text("Datos locales del perfil; exporta una copia si necesitas conservarlos al reinstalar.")
                }
                if (message.isNotBlank()) Text(message)
            }
        }
    }
    delete?.let { item ->
        AlertDialog(onDismissRequest = { delete = null }, title = { Text("¿Eliminar movimiento?") },
            text = { Text("Se quitará del registro personal y de sus totales.") },
            confirmButton = { TextButton(onClick = { delete = null; rows?.let { save(it.filterNot { r -> r.id == item.id }) } }) { Text("Eliminar") } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancelar") } })
    }
    confirmDuplicate?.let { item ->
        AlertDialog(onDismissRequest = { confirmDuplicate = null }, title = { Text("Movimiento parecido") },
            text = { Text("Ya existe un registro con los mismos datos. Confirma solo si es otro movimiento real.") },
            confirmButton = { TextButton(onClick = { confirmDuplicate = null; rows?.let { save(listOf(item) + it.filterNot { r -> r.id == item.id }) } }) { Text("Registrar igualmente") } },
            dismissButton = { TextButton(onClick = { confirmDuplicate = null }) { Text("Cancelar") } })
    }
}
