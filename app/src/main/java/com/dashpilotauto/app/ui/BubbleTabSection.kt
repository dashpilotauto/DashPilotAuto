package com.dashpilotauto.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BubbleChart
import androidx.compose.material.icons.rounded.Tune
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
import com.dashpilotauto.app.data.BubbleExpandEffect

@Composable
fun BubbleTabSection(theme: AppThemeStyle? = null) {
    val context = LocalContext.current
    val flowTheme by AppPrefs.themeStyleFlow.collectAsState()
    val uiTheme = theme ?: flowTheme
    val selectedEffect by AppPrefs.bubbleEffectFlow.collectAsState()

    var showTime by remember { mutableStateOf(AppPrefs.isBubbleShowTimeEnabled(context)) }
    var showDpm by remember { mutableStateOf(AppPrefs.isBubbleShowDpmEnabled(context)) }
    var showMpm by remember { mutableStateOf(AppPrefs.isBubbleShowMpmEnabled(context)) }
    var showCustomer by remember { mutableStateOf(AppPrefs.isBubbleShowCustomerEnabled(context)) }

    var cmdQuickMsg by remember { mutableStateOf(AppPrefs.isBubbleCmdQuickMsgEnabled(context)) }
    var cmdAccept by remember { mutableStateOf(AppPrefs.isBubbleCmdAcceptEnabled(context)) }
    var cmdReject by remember { mutableStateOf(AppPrefs.isBubbleCmdRejectEnabled(context)) }
    var cmdSaveSnap by remember { mutableStateOf(AppPrefs.isBubbleCmdSaveSnapEnabled(context)) }
    var cmdScanNow by remember { mutableStateOf(AppPrefs.isBubbleCmdScanNowEnabled(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.BubbleChart, contentDescription = null, tint = uiTheme.primaryAccent)
                    Text("Datos Visibles en la Burbuja", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleIndividualSwitch("Mostrar tiempo (min)", showTime, uiTheme) {
                    showTime = it; AppPrefs.setBubbleShowTimeEnabled(context, it)
                }
                BubbleIndividualSwitch("Mostrar precio por milla ($/mi)", showDpm, uiTheme) {
                    showDpm = it; AppPrefs.setBubbleShowDpmEnabled(context, it)
                }
                BubbleIndividualSwitch("Mostrar minutos por milla (min/mi)", showMpm, uiTheme) {
                    showMpm = it; AppPrefs.setBubbleShowMpmEnabled(context, it)
                }
                BubbleIndividualSwitch("Mostrar nombre del cliente", showCustomer, uiTheme) {
                    showCustomer = it; AppPrefs.setBubbleShowCustomerEnabled(context, it)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = uiTheme.secondaryAccent)
                    Text("Comandos Ejecutables desde la Burbuja", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleIndividualSwitch("Comando: Mensaje Rápido", cmdQuickMsg, uiTheme) {
                    cmdQuickMsg = it; AppPrefs.setBubbleCmdQuickMsgEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Aceptar orden", cmdAccept, uiTheme) {
                    cmdAccept = it; AppPrefs.setBubbleCmdAcceptEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Rechazar orden", cmdReject, uiTheme) {
                    cmdReject = it; AppPrefs.setBubbleCmdRejectEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Guardar lectura", cmdSaveSnap, uiTheme) {
                    cmdSaveSnap = it; AppPrefs.setBubbleCmdSaveSnapEnabled(context, it)
                }
                BubbleIndividualSwitch("Comando: Escanear pantalla ahora", cmdScanNow, uiTheme) {
                    cmdScanNow = it; AppPrefs.setBubbleCmdScanNowEnabled(context, it)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = uiTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, uiTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Efecto de Desplegamiento", color = uiTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                BubbleExpandEffect.entries.forEach { effect ->
                    val active = selectedEffect == effect
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { AppPrefs.setBubbleExpandEffect(context, effect) }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(effect.title, color = uiTheme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(effect.description, color = uiTheme.textSecondary, fontSize = 11.sp)
                        }
                        RadioButton(
                            selected = active,
                            onClick = { AppPrefs.setBubbleExpandEffect(context, effect) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BubbleIndividualSwitch(
    label: String,
    checked: Boolean,
    theme: AppThemeStyle,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = theme.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
        )
    }
}
