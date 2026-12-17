package com.dashpilotauto.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BlacklistedStoreCard

@Composable
fun StoreBlacklistTabScreen(theme: AppThemeStyle) {
    val context = LocalContext.current
    val storeCards by AppPrefs.blacklistedStoresFlow.collectAsState()
    val autoRejectStoresOn by AppPrefs.autoRejectBlacklistedStoresFlow.collectAsState()

    var storeNameInput by remember { mutableStateOf("") }
    var reasonInput by remember { mutableStateOf("") }
    var editingCard by remember { mutableStateOf<BlacklistedStoreCard?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, Color(0xFFEF4444).copy(alpha = 0.7f), RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, tint = Color(0xFFEF4444))
                        Column {
                            Text(
                                text = "Lista Negra de Tiendas",
                                color = Color(0xFFF87171),
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "El autoclick rechaza automáticamente estas tiendas",
                                color = theme.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                    ThemedSwitch(
                        checked = autoRejectStoresOn,
                        onCheckedChange = { AppPrefs.setAutoRejectBlacklistedStoresEnabled(context, it) },
                        theme = theme
                    )
                }

                OutlinedTextField(
                    value = storeNameInput,
                    onValueChange = { storeNameInput = it },
                    label = { Text("Nombre de la tienda (ej. Wingstop, McDonald's)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        focusedBorderColor = theme.primaryAccent,
                        unfocusedBorderColor = theme.borderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = reasonInput,
                    onValueChange = { reasonInput = it },
                    label = { Text("Motivo opcional (ej. Demora larga, poco pago)", fontSize = 11.sp) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        focusedBorderColor = theme.primaryAccent,
                        unfocusedBorderColor = theme.borderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val cleanName = storeNameInput.trim()
                            if (cleanName.isNotBlank()) {
                                val currentEdit = editingCard
                                if (currentEdit != null) {
                                    AppPrefs.updateBlacklistedStore(
                                        context = context,
                                        id = currentEdit.id,
                                        newStoreName = cleanName,
                                        newReason = reasonInput,
                                        enabled = currentEdit.enabled
                                    )
                                    editingCard = null
                                } else {
                                    AppPrefs.addBlacklistedStore(
                                        context = context,
                                        storeName = cleanName,
                                        reason = reasonInput.ifBlank { "Agregada manualmente" }
                                    )
                                }
                                storeNameInput = ""
                                reasonInput = ""
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                    ) {
                        Text(
                            text = if (editingCard != null) "Guardar Cambios" else "Agregar Tarjeta",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    if (editingCard != null) {
                        OutlinedButton(
                            onClick = {
                                editingCard = null
                                storeNameInput = ""
                                reasonInput = ""
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Cancelar", color = theme.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        if (storeCards.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
            ) {
                Text(
                    text = "No hay tarjetas de tiendas en lista negra. Agrega una arriba o pulsa Lista Negra en el panel expandido de la burbuja.",
                    color = theme.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            storeCards.forEach { cardItem ->
                val borderCol = if (cardItem.enabled) Color(0xFFEF4444) else theme.borderColor
                Card(
                    colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.2.dp, borderCol.copy(alpha = 0.75f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Storefront,
                                    contentDescription = null,
                                    tint = if (cardItem.enabled) Color(0xFFF87171) else theme.textSecondary
                                )
                                Column {
                                    Text(
                                        text = cardItem.storeName,
                                        color = theme.textPrimary,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = cardItem.reason.ifBlank { "Rechazo automático activo" },
                                        color = theme.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            ThemedSwitch(
                                checked = cardItem.enabled,
                                onCheckedChange = { AppPrefs.toggleBlacklistedStoreEnabled(context, cardItem.id) },
                                theme = theme
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    editingCard = cardItem
                                    storeNameInput = cardItem.storeName
                                    reasonInput = cardItem.reason
                                }
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                                Spacer(Modifier.width(4.dp))
                                Text("Editar", color = theme.textPrimary, fontSize = 12.sp)
                            }
                            TextButton(
                                onClick = {
                                    if (editingCard?.id == cardItem.id) {
                                        editingCard = null
                                        storeNameInput = ""
                                        reasonInput = ""
                                    }
                                    AppPrefs.deleteBlacklistedStore(context, cardItem.id)
                                }
                            ) {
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
}
