package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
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
import com.dashpilotauto.app.data.MessageStage
import com.dashpilotauto.app.data.QuickMessageTemplate

@Composable
fun MessagesTabSection(theme: AppThemeStyle? = null) {
    val context = LocalContext.current
    val templates by AppPrefs.messageTemplates.collectAsState()
    val activeTheme by AppPrefs.themeStyleFlow.collectAsState()
    val uiTheme = theme ?: activeTheme

    var autoMasterOn by remember { mutableStateOf(AppPrefs.isAutoMessagesMasterEnabled(context)) }
    var dynamicVarsOn by remember { mutableStateOf(AppPrefs.isDynamicVarsEnabled(context)) }
    val activeCustomer by AppPrefs.activeCustomerName.collectAsState()
    val activeStore by AppPrefs.activeStoreName.collectAsState()
    var autoPressSendOn by remember { mutableStateOf(AppPrefs.isMsgAutoPressSendEnabled(context)) }

    var arriveStoreOn by remember { mutableStateOf(AppPrefs.isMsgArriveStoreEnabled(context)) }
    var arriveStoreDelayText by remember { mutableStateOf(AppPrefs.getMsgArriveStoreDelay(context).toString()) }
    var afterConfirmOn by remember { mutableStateOf(AppPrefs.isMsgAfterConfirmEnabled(context)) }
    var afterConfirmDelayText by remember { mutableStateOf(AppPrefs.getMsgAfterConfirmDelay(context).toString()) }
    var beforeDeliveryOn by remember { mutableStateOf(AppPrefs.isMsgBeforeDeliveryEnabled(context)) }
    var beforeDeliveryDelayText by remember { mutableStateOf(AppPrefs.getMsgBeforeDeliveryDelay(context).toString()) }

    var newTitle by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }
    var newStage by remember { mutableStateOf(MessageStage.QUICK_ONLY) }
    var editingTemplate by remember { mutableStateOf<QuickMessageTemplate?>(null) }

    fun saveStageTimings(showToast: Boolean = false) {
        val d1 = (arriveStoreDelayText.trim().toIntOrNull() ?: AppPrefs.getMsgArriveStoreDelay(context)).coerceIn(0, 15)
        val d2 = (afterConfirmDelayText.trim().toIntOrNull() ?: AppPrefs.getMsgAfterConfirmDelay(context)).coerceIn(0, 15)
        val d3 = (beforeDeliveryDelayText.trim().toIntOrNull() ?: AppPrefs.getMsgBeforeDeliveryDelay(context)).coerceIn(0, 15)
        arriveStoreDelayText = d1.toString(); afterConfirmDelayText = d2.toString(); beforeDeliveryDelayText = d3.toString()

        AppPrefs.setAutoMessagesMasterEnabled(context, autoMasterOn)
        AppPrefs.setDynamicVarsEnabled(context, dynamicVarsOn)
        AppPrefs.setMsgAutoPressSendEnabled(context, autoPressSendOn)
        AppPrefs.setMsgArriveStoreEnabled(context, arriveStoreOn)
        AppPrefs.setMsgArriveStoreDelay(context, d1)
        AppPrefs.setMsgAfterConfirmEnabled(context, afterConfirmOn)
        AppPrefs.setMsgAfterConfirmDelay(context, d2)
        AppPrefs.setMsgBeforeDeliveryEnabled(context, beforeDeliveryOn)
        AppPrefs.setMsgBeforeDeliveryDelay(context, d3)

        if (showToast) Toast.makeText(context, "Mensajes y tiempos guardados (v3.24.7)", Toast.LENGTH_SHORT).show()
    }

    fun copyAndQueue(text: String) {
        if (text.isBlank()) return
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("DashPilot Mensaje", text))
        } catch (_: Exception) {}
        AppPrefs.queueBubbleManualMessage(text)
        Toast.makeText(context, "Mensaje copiado y en cola de envío", Toast.LENGTH_SHORT).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AutoMessageStageConfigCard()

        MessageStudioProCard()

        Card(colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.ChatBubbleOutline, contentDescription = null, tint = Color(0xFF4ADE80))
                    Text("1. Envío Automático por Etapas", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Activar mensajes automáticos", color = uiTheme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    ThemedSwitch(checked = autoMasterOn, onCheckedChange = { autoMasterOn = it; saveStageTimings() }, theme = uiTheme)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Pulsar botón 'Enviar' automáticamente", color = uiTheme.textSecondary, fontSize = 12.sp)
                    ThemedSwitch(checked = autoPressSendOn, onCheckedChange = { autoPressSendOn = it; saveStageTimings() }, theme = uiTheme)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Variables dinámicas {cliente} y {tienda}", color = uiTheme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (dynamicVarsOn) "Activo • Detectado: ${activeCustomer.ifBlank { "Sin cliente aún" }} | ${activeStore.ifBlank { "Sin tienda aún" }}" else "Desactivado • Envía texto literal",
                            color = if (dynamicVarsOn) Color(0xFF60A5FA) else uiTheme.textSecondary, fontSize = 10.sp
                        )
                    }
                    ThemedSwitch(checked = dynamicVarsOn, onCheckedChange = { dynamicVarsOn = it; saveStageTimings() }, theme = uiTheme)
                }
                HorizontalDivider(color = uiTheme.borderColor)
                StageDelayRow(uiTheme, "1) Al llegar a tienda (antes de confirmar)", arriveStoreDelayText, arriveStoreOn, { arriveStoreDelayText = it }, { arriveStoreOn = it; saveStageTimings() })
                StageDelayRow(uiTheme, "2) Después de confirmar la orden", afterConfirmDelayText, afterConfirmOn, { afterConfirmDelayText = it }, { afterConfirmOn = it; saveStageTimings() })
                StageDelayRow(uiTheme, "3) Antes de entregar la orden", beforeDeliveryDelayText, beforeDeliveryOn, { beforeDeliveryDelayText = it }, { beforeDeliveryOn = it; saveStageTimings() })
                Button(onClick = { saveStageTimings(showToast = true) }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = uiTheme.primaryAccent)) {
                    Text("Guardar tiempos de mensajes", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("2. Crear Texto Rápido (Disponible en Burbuja)", color = Color(0xFF60A5FA), fontWeight = FontWeight.Black, fontSize = 15.sp)
                OutlinedTextField(value = newTitle, onValueChange = { newTitle = it }, label = { Text("Título corto (ej. En tienda)", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = newBody, onValueChange = { newBody = it }, label = { Text("Texto del mensaje", fontSize = 11.sp) }, modifier = Modifier.fillMaxWidth())
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { newBody = (newBody + " {cliente}").trim() }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                        Text("+ {cliente}", fontSize = 11.sp, color = Color(0xFF60A5FA), fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { newBody = (newBody + " {tienda}").trim() }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                        Text("+ {tienda}", fontSize = 11.sp, color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MessageStage.entries.forEach { st ->
                        val active = newStage == st
                        val shortLabel = when (st) {
                            MessageStage.ARRIVE_STORE -> "Tienda"
                            MessageStage.AFTER_CONFIRM_ORDER -> "Confirmada"
                            MessageStage.BEFORE_DELIVERY -> "Entrega"
                            MessageStage.QUICK_ONLY -> "Rápido"
                        }
                        Button(onClick = { newStage = st }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp), shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = if (active) uiTheme.primaryAccent else uiTheme.elevatedSurface)) {
                            Text(shortLabel, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (newTitle.isNotBlank() && newBody.isNotBlank()) {
                                AppPrefs.upsertMessageTemplate(context, QuickMessageTemplate(System.currentTimeMillis(), newTitle.trim(), newBody.trim(), newStage, true))
                                newTitle = ""; newBody = ""
                            }
                        },
                        modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) { Text("Agregar texto rápido", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                    OutlinedButton(onClick = { AppPrefs.restoreDefaultMessages(context) }, shape = RoundedCornerShape(12.dp)) {
                        Text("Predeterminados", fontSize = 11.sp, color = uiTheme.textPrimary)
                    }
                }
            }
        }

        val currentEdit = editingTemplate
        if (currentEdit != null) {
            EditMessageDialog(uiTheme, currentEdit, { editingTemplate = null }) { updated ->
                AppPrefs.upsertMessageTemplate(context, updated); editingTemplate = null
            }
        }

        templates.forEach { tpl ->
            Card(colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().border(1.dp, uiTheme.borderColor, RoundedCornerShape(16.dp))) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tpl.title, color = uiTheme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(tpl.stage.label, color = Color(0xFF60A5FA), fontSize = 11.sp)
                        }
                        ThemedSwitch(checked = tpl.enabled, onCheckedChange = { on -> AppPrefs.upsertMessageTemplate(context, tpl.copy(enabled = on)) }, theme = uiTheme)
                    }
                    Text(tpl.body, color = uiTheme.textSecondary, fontSize = 12.sp)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { copyAndQueue(AppPrefs.formatMessageForCurrentContext(context, tpl.body)) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFF4ADE80))
                            Spacer(Modifier.width(4.dp)); Text("Enviar / Copiar", fontSize = 11.sp, color = Color(0xFF4ADE80))
                        }
                        OutlinedButton(onClick = { editingTemplate = tpl }, shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFFBBF24))
                            Spacer(Modifier.width(4.dp)); Text("Editar", fontSize = 11.sp, color = Color(0xFFFBBF24))
                        }
                        OutlinedButton(onClick = { AppPrefs.deleteMessageTemplate(context, tpl.id) }, shape = RoundedCornerShape(10.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFF87171))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StageDelayRow(theme: AppThemeStyle, title: String, delayText: String, enabled: Boolean, onDelayChange: (String) -> Unit, onToggle: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(value = delayText, onValueChange = onDelayChange, label = { Text("$title (seg)", fontSize = 10.sp) }, singleLine = true, enabled = enabled, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        ThemedSwitch(checked = enabled, onCheckedChange = onToggle, theme = theme)
    }
}

@Composable
private fun EditMessageDialog(theme: AppThemeStyle, template: QuickMessageTemplate, onDismiss: () -> Unit, onSave: (QuickMessageTemplate) -> Unit) {
    var title by remember(template.id) { mutableStateOf(template.title) }
    var body by remember(template.id) { mutableStateOf(template.body) }
    var stage by remember(template.id) { mutableStateOf(template.stage) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = theme.cardSurface, titleContentColor = theme.textPrimary, textContentColor = theme.textSecondary,
        title = { Text("Editar Mensaje", fontWeight = FontWeight.Black, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Título", fontSize = 11.sp) }, singleLine = true)
                OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Mensaje", fontSize = 11.sp) })
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MessageStage.entries.forEach { st ->
                        val shortLabel = when (st) { MessageStage.ARRIVE_STORE -> "Tienda"; MessageStage.AFTER_CONFIRM_ORDER -> "Confirm."; MessageStage.BEFORE_DELIVERY -> "Entrega"; MessageStage.QUICK_ONLY -> "Rápido" }
                        Button(onClick = { stage = st }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp), colors = ButtonDefaults.buttonColors(containerColor = if (stage == st) theme.primaryAccent else theme.borderColor)) {
                            Text(shortLabel, fontSize = 10.sp, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { if (title.isNotBlank() && body.isNotBlank()) onSave(template.copy(title = title.trim(), body = body.trim(), stage = stage)) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))) { Text("Guardar", fontSize = 12.sp, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar", fontSize = 12.sp) } }
    )
}
