package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import com.dashpilotauto.app.data.CustomerProfile
import com.dashpilotauto.app.data.DwellingType
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DwellingFilter(val label: String) {
    TODOS("Todos"), APARTAMENTO("Apartamento"), EDIFICIO("Edificio"), CASA("Casa"), LISTA_NEGRA("Lista Negra")
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    if (text.isBlank()) return
    try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    } catch (_: Exception) {}
}

@Composable
fun CustomersTabSection() {
    val context = LocalContext.current
    val customers by AppPrefs.customerProfiles.collectAsState()
    val uiTheme by AppPrefs.themeStyleFlow.collectAsState()
    val selectedKey by AppPrefs.selectedCustomerKey.collectAsState()
    var rejectBlacklistedOn by remember { mutableStateOf(AppPrefs.isAutoRejectBlacklistEnabled(context)) }

    var searchQuery by remember { mutableStateOf("") }
    var dwellingFilter by remember { mutableStateOf(DwellingFilter.TODOS) }
    var showAddForm by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<CustomerProfile?>(null) }

    var newCustomerName by remember { mutableStateOf("") }
    var newCustomerAddress by remember { mutableStateOf("") }
    var newAccessCode by remember { mutableStateOf("") }
    var newStoreName by remember { mutableStateOf("") }
    var newStoreAddress by remember { mutableStateOf("") }
    var newPayoutText by remember { mutableStateOf("") }

    val filteredCustomers = remember(customers, searchQuery, dwellingFilter) {
        customers.filter { profile ->
            val matchesType = when (dwellingFilter) {
                DwellingFilter.TODOS -> true
                DwellingFilter.APARTAMENTO -> profile.dwellingType == DwellingType.APARTAMENTO
                DwellingFilter.EDIFICIO -> profile.dwellingType == DwellingType.EDIFICIO
                DwellingFilter.CASA -> profile.dwellingType == DwellingType.CASA
                DwellingFilter.LISTA_NEGRA -> profile.blacklisted
            }
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() || profile.customerName.lowercase().contains(q) || profile.customerAddress.lowercase().contains(q) ||
                    profile.accessCode.lowercase().contains(q) || profile.orders.any { it.storeName.lowercase().contains(q) }
            matchesType && matchesQuery
        }
    }
    val formatter = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Person, contentDescription = null, tint = Color(0xFF60A5FA))
                        Text("Usuarios (${customers.size})", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { showAddForm = !showAddForm }) { Text(if (showAddForm) "Cerrar" else "+ Nuevo", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                        if (customers.isNotEmpty()) TextButton(onClick = { AppPrefs.clearCustomers(context) }) { Text("Borrar todo", color = Color(0xFFF87171), fontSize = 12.sp) }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Rechazar si está en Lista Negra", color = uiTheme.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    ThemedSwitch(checked = rejectBlacklistedOn, onCheckedChange = { rejectBlacklistedOn = it; AppPrefs.setAutoRejectBlacklistEnabled(context, it) }, theme = uiTheme)
                }

                OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, label = { Text("Buscar por nombre, dirección, código o tienda", fontSize = 12.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DwellingFilter.entries.forEach { tab ->
                        val active = dwellingFilter == tab
                        Button(onClick = { dwellingFilter = tab }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = if (active) uiTheme.primaryAccent else uiTheme.elevatedSurface)) {
                            Text(if (tab == DwellingFilter.LISTA_NEGRA) "Negro" else tab.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }

                AnimatedVisibility(visible = showAddForm) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HorizontalDivider(color = uiTheme.borderColor)
                        Text("Registrar cliente o agregar orden a cliente existente", color = Color(0xFF93C5FD), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(value = newCustomerName, onValueChange = { newCustomerName = it }, label = { Text("Nombre del cliente", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = newCustomerAddress, onValueChange = { newCustomerAddress = it }, label = { Text("Dirección (Apt, Suite, Edificio o Casa)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = newAccessCode, onValueChange = { newAccessCode = it }, label = { Text("Código de acceso (apto / edificio / portón)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = newStoreName, onValueChange = { newStoreName = it }, label = { Text("Tienda", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = newStoreAddress, onValueChange = { newStoreAddress = it }, label = { Text("Dirección de la tienda", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = newPayoutText, onValueChange = { newPayoutText = it }, label = { Text("Precio ($)", fontSize = 11.sp) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                        Button(
                            onClick = {
                                val price = newPayoutText.replace(",", ".").toDoubleOrNull() ?: 0.0
                                if (newCustomerName.isNotBlank()) {
                                    AppPrefs.upsertCustomerOrder(context, newCustomerName, newCustomerAddress, "$newCustomerAddress $newAccessCode", newAccessCode, newStoreName, newStoreAddress, price, 0.0, 0)
                                    newCustomerName = ""; newCustomerAddress = ""; newAccessCode = ""; newStoreName = ""; newStoreAddress = ""; newPayoutText = ""; showAddForm = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                        ) { Text("Guardar Cliente / Orden", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    }
                }
            }
        }

        val currentEdit = editingProfile
        if (currentEdit != null) {
            EditCustomerDialog(uiTheme, currentEdit, { editingProfile = null }) { name, addr, type, code, note, blocked ->
                AppPrefs.updateCustomerDetails(context, currentEdit.customerKey, name, addr, type, code, note, blocked); editingProfile = null
            }
        }

        if (filteredCustomers.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Text("No hay clientes en este filtro. Se agrupan automáticamente al leer órdenes o entregas en DoorDash.", color = uiTheme.textSecondary, fontSize = 13.sp, modifier = Modifier.padding(16.dp))
            }
        } else {
            filteredCustomers.forEach { profile ->
                CustomerGroupCard(
                    theme = uiTheme, profile = profile, isSelected = profile.customerKey == selectedKey, formatter = formatter,
                    onSelect = {
                        AppPrefs.selectCustomer(context, profile.customerKey)
                        val payload = if (profile.accessCode.isNotBlank()) "${profile.customerAddress} | Código: ${profile.accessCode}" else profile.customerAddress
                        copyToClipboard(context, "Cliente", payload)
                    },
                    onEdit = { editingProfile = profile },
                    onToggleBlacklist = { AppPrefs.toggleCustomerBlacklist(context, profile.customerKey) },
                    onDelete = { AppPrefs.deleteCustomer(context, profile.customerKey) },
                    onCopyCode = { copyToClipboard(context, "Código de acceso", profile.accessCode) }
                )
            }
        }
    }
}

@Composable
private fun EditCustomerDialog(theme: AppThemeStyle, profile: CustomerProfile, onDismiss: () -> Unit, onSave: (String, String, DwellingType, String, String, Boolean) -> Unit) {
    var name by remember(profile.customerKey) { mutableStateOf(profile.customerName) }
    var address by remember(profile.customerKey) { mutableStateOf(profile.customerAddress) }
    var dwellingType by remember(profile.customerKey) { mutableStateOf(profile.dwellingType) }
    var accessCode by remember(profile.customerKey) { mutableStateOf(profile.accessCode) }
    var note by remember(profile.customerKey) { mutableStateOf(profile.note) }
    var blacklisted by remember(profile.customerKey) { mutableStateOf(profile.blacklisted) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = theme.cardSurface, titleContentColor = theme.textPrimary, textContentColor = theme.textSecondary,
        title = { Text("Editar Cliente", fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nombre", fontSize = 11.sp) }, singleLine = true)
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Dirección", fontSize = 11.sp) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DwellingType.entries.forEach { t ->
                        Button(onClick = { dwellingType = t }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp), colors = ButtonDefaults.buttonColors(containerColor = if (dwellingType == t) theme.primaryAccent else theme.borderColor)) {
                            Text(t.label, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
                OutlinedTextField(value = accessCode, onValueChange = { accessCode = it }, label = { Text("Código de acceso", fontSize = 11.sp) }, singleLine = true)
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("Nota de entrega", fontSize = 11.sp) }, singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Mover a Lista Negra", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    ThemedSwitch(checked = blacklisted, onCheckedChange = { blacklisted = it }, theme = theme)
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(name, address, dwellingType, accessCode, note, blacklisted) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))) { Text("Guardar cambios", fontSize = 12.sp, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", fontSize = 12.sp) } }
    )
}

@Composable
private fun CustomerGroupCard(theme: AppThemeStyle, profile: CustomerProfile, isSelected: Boolean, formatter: SimpleDateFormat, onSelect: () -> Unit, onEdit: () -> Unit, onToggleBlacklist: () -> Unit, onDelete: () -> Unit, onCopyCode: () -> Unit) {
    var expanded by remember { mutableStateOf(true) }
    val (badgeColor, iconVector) = when {
        profile.blacklisted -> Color(0xFFEF4444) to Icons.Rounded.Block
        profile.dwellingType == DwellingType.APARTAMENTO -> Color(0xFFF59E0B) to Icons.Rounded.Apartment
        profile.dwellingType == DwellingType.EDIFICIO -> Color(0xFF60A5FA) to Icons.Rounded.LocationCity
        else -> Color(0xFF22C55E) to Icons.Rounded.Home
    }
    Card(colors = CardDefaults.cardColors(containerColor = theme.cardSurface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().border(if (isSelected) 2.dp else 1.dp, if (isSelected) Color(0xFF38BDF8) else badgeColor.copy(alpha = 0.55f), RoundedCornerShape(16.dp))) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(iconVector, contentDescription = null, tint = badgeColor, modifier = Modifier.size(18.dp))
                        Text(profile.customerName, color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp)
                        if (isSelected) Text("SELECCIONADO", color = Color(0xFF38BDF8), fontSize = 10.sp, fontWeight = FontWeight.Black)
                    }
                    Text(profile.customerAddress, color = theme.textSecondary, fontSize = 12.sp)
                    if (profile.dwellingType != DwellingType.CASA && profile.accessCode.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Código ${profile.dwellingType.label}: ${profile.accessCode}", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("Copiar", color = Color(0xFF60A5FA), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onCopyCode() })
                        }
                    }
                    if (profile.note.isNotBlank()) Text("Nota: ${profile.note}", color = theme.textSecondary, fontSize = 11.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Surface(color = badgeColor.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                        Text(if (profile.blacklisted) "LISTA NEGRA" else profile.dwellingType.label.uppercase(), color = badgeColor, fontSize = 10.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("${profile.orders.size} orden(es) • $${"%.2f".format(profile.totalSpent)}", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = theme.textPrimary, modifier = Modifier.padding(start = 4.dp))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onSelect, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp), shape = RoundedCornerShape(8.dp)) { Text("Seleccionar", fontSize = 10.sp, color = Color(0xFF38BDF8), maxLines = 1) }
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp), shape = RoundedCornerShape(8.dp)) { Text("Editar", fontSize = 10.sp, color = Color(0xFFFBBF24), maxLines = 1) }
                OutlinedButton(onClick = onToggleBlacklist, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp), shape = RoundedCornerShape(8.dp)) { Text(if (profile.blacklisted) "Quitar" else "Lista Negra", fontSize = 10.sp, color = Color(0xFFF87171), maxLines = 1) }
                OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp), shape = RoundedCornerShape(8.dp)) { Text("Eliminar", fontSize = 10.sp, color = Color(0xFFEF4444), maxLines = 1) }
            }
            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = theme.borderColor)
                    if (profile.orders.isEmpty()) Text("Sin órdenes agrupadas aún.", color = theme.textSecondary, fontSize = 12.sp)
                    else profile.orders.forEach { order ->
                        Card(colors = CardDefaults.cardColors(containerColor = theme.elevatedSurface), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(order.storeName, color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                    Text("$${"%.2f".format(order.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 13.sp)
                                }
                                Text(order.storeAddress, color = theme.textSecondary, fontSize = 11.sp)
                                Text(formatter.format(Date(order.timestampMs)), color = theme.textSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
