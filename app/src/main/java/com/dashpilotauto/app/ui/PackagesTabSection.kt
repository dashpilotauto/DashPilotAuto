package com.dashpilotauto.app.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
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

private fun isDashPilotAccessibilityActive(context: Context): Boolean {
    return try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        enabledServices.any { info -> info.resolveInfo?.serviceInfo?.packageName == context.packageName }
    } catch (_: Exception) { false }
}

@Composable
fun PackagesTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current

    var externalPackagesOn by remember { mutableStateOf(AppPrefs.isExternalPackagesEnabled(context)) }
    var dasherSimProOn by remember { mutableStateOf(AppPrefs.isDasherSimProEnabled(context)) }
    var extraPackagesText by remember { mutableStateOf(AppPrefs.getExtraPackages(context)) }
    var statusNotice by remember { mutableStateOf("") }

    fun savePackagesConfig() {
        AppPrefs.setExternalPackagesEnabled(context, externalPackagesOn)
        AppPrefs.setDasherSimProEnabled(context, dasherSimProOn)
        if (context.packageName == "com.dashpilotauto.app" && (!externalPackagesOn || !dasherSimProOn)) {
            com.dashpilotauto.app.data.RealOperationSettings.setSimulator(context, false)
        }
        AppPrefs.setExtraPackages(context, extraPackagesText)
        AppPrefs.requestImmediateScan()
        statusNotice = "Configuración aplicada y ciclo de lectura reiniciado."
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = theme.cardSurface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Science, contentDescription = null, tint = theme.secondaryAccent)
                    Text("Simulador Dasher Sim Pro", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
                Text("Paquete: com.dashersim.pro", color = theme.textSecondary, fontSize = 11.sp)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Detectar órdenes en Dasher Sim Pro", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text("Paquete permitido. Activa el simulador desde Inicio para ejecutar acciones.", color = theme.textSecondary, fontSize = 11.sp)
                    }
                    ThemedSwitch(checked = dasherSimProOn && externalPackagesOn, onCheckedChange = { if (externalPackagesOn) { dasherSimProOn = it; savePackagesConfig() } }, theme = theme)
                }
                OutlinedButton(onClick = { AppPrefs.requestImmediateScan(); statusNotice = "Ciclo reiniciado para probar próxima oferta en simulador." }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent); Spacer(Modifier.width(6.dp))
                    Text("Reiniciar ciclo de prueba ahora", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = theme.cardSurface), shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth().border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = theme.primaryAccent)
                    Text("Control de Paquetes Permitidos", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }
                Text("App oficial: com.doordash.driverapp", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Permitir paquetes fuera de DoorDash", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(if (externalPackagesOn) "Abierto a simuladores / paquetes configurados" else "Solo app oficial de DoorDash", color = theme.textSecondary, fontSize = 11.sp)
                    }
                    ThemedSwitch(checked = externalPackagesOn, onCheckedChange = { externalPackagesOn = it; savePackagesConfig() }, theme = theme)
                }
                OutlinedTextField(value = extraPackagesText, onValueChange = { extraPackagesText = it }, label = { Text("Paquetes extra (separados por coma)", fontSize = 11.sp) }, singleLine = true, enabled = externalPackagesOn, modifier = Modifier.fillMaxWidth())
                Button(onClick = { savePackagesConfig() }, modifier = Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)) {
                    Text("Guardar y aplicar paquetes", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                if (statusNotice.isNotBlank()) Text(statusNotice, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
