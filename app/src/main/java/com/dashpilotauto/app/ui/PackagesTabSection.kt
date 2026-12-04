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
        enabledServices.any { info ->
            info.resolveInfo?.serviceInfo?.packageName == context.packageName
        }
    } catch (_: Exception) {
        false
    }
}

@Composable
fun PackagesTabSection(
    theme: AppThemeStyle,
    onOpenAccessibilitySettings: () -> Unit
) {
    val context = LocalContext.current
    val serviceActive = remember { isDashPilotAccessibilityActive(context) }
    val lastPkg by AppPrefs.lastDetectedPackage.collectAsState()

    var externalPackagesOn by remember { mutableStateOf(AppPrefs.isExternalPackagesEnabled(context)) }
    var dasherSimProOn by remember { mutableStateOf(AppPrefs.isDasherSimProEnabled(context)) }
    var extraPackagesText by remember { mutableStateOf(AppPrefs.getExtraPackages(context)) }
    var statusNotice by remember { mutableStateOf("") }

    fun savePackagesConfig() {
        AppPrefs.setExternalPackagesEnabled(context, externalPackagesOn)
        AppPrefs.setDasherSimProEnabled(context, dasherSimProOn)
        AppPrefs.setExtraPackages(context, extraPackagesText)
        AppPrefs.requestImmediateScan()
        statusNotice = "Configuración aplicada y ciclo de lectura reiniciado."
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Bloque 1: Estado del servicio y paquete activo
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.5.dp,
                    if (serviceActive) Color(0xFF22C55E) else Color(0xFFF59E0B),
                    RoundedCornerShape(18.dp)
                )
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (serviceActive) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (serviceActive) Color(0xFF4ADE80) else Color(0xFFFBBF24)
                    )
                    Text(
                        text = if (serviceActive) "Servicio de Accesibilidad Activo" else "Activar Servicio de Accesibilidad",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }

                Text(
                    text = "Último paquete detectado: ${lastPkg.ifBlank { "Ninguno aún" }}",
                    color = theme.secondaryAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Al cambiar entre DoorDash y simuladores, se limpia el estado anterior para evitar cruces de comandos.",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )

                Button(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.elevatedSurface)
                ) {
                    Text("Abrir Ajustes de Accesibilidad", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        // Bloque 2: Simulador Dasher Sim Pro (com.dashersim.pro)
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Science, contentDescription = null, tint = theme.secondaryAccent)
                    Text("Simulador Dasher Sim Pro", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                Text(
                    text = "Paquete: com.dashersim.pro",
                    color = theme.textSecondary,
                    fontSize = 11.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detectar órdenes en Dasher Sim Pro",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Permite probar filtros y autoclick antes de salir a ruta",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = dasherSimProOn && externalPackagesOn,
                        enabled = externalPackagesOn,
                        onCheckedChange = {
                            dasherSimProOn = it
                            savePackagesConfig()
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                    )
                }

                OutlinedButton(
                    onClick = {
                        AppPrefs.requestImmediateScan()
                        statusNotice = "Ciclo reiniciado para probar próxima oferta en simulador."
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = theme.primaryAccent)
                    Spacer(Modifier.width(6.dp))
                    Text("Reiniciar ciclo de prueba ahora", color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Bloque 3: Restricción oficial vs paquetes externos
        Card(
            colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.5.dp, theme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Apps, contentDescription = null, tint = theme.primaryAccent)
                    Text("Control de Paquetes Permitidos", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                Text(
                    text = "App oficial siempre activa: com.doordash.driverapp",
                    color = Color(0xFF4ADE80),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Permitir paquetes fuera de DoorDash",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (externalPackagesOn) "Abierto a simuladores / paquetes configurados" else "Solo app oficial de DoorDash",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = externalPackagesOn,
                        onCheckedChange = {
                            externalPackagesOn = it
                            savePackagesConfig()
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = theme.primaryAccent)
                    )
                }

                OutlinedTextField(
                    value = extraPackagesText,
                    onValueChange = { extraPackagesText = it },
                    label = { Text("Paquetes extra (separados por coma)", fontSize = 11.sp) },
                    singleLine = true,
                    enabled = externalPackagesOn,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = theme.textPrimary,
                        unfocusedTextColor = theme.textPrimary,
                        disabledTextColor = Color(0xFF6B7280),
                        focusedBorderColor = theme.primaryAccent,
                        unfocusedBorderColor = theme.borderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = { savePackagesConfig() },
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                ) {
                    Text("Guardar y aplicar paquetes", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                if (statusNotice.isNotBlank()) {
                    Text(statusNotice, color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
