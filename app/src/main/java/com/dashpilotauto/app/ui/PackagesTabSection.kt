package com.dashpilotauto.app.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Warning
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

    var externalPackagesOn by remember { mutableStateOf(AppPrefs.isExternalPackagesEnabled(context)) }
    var dasherSimProOn by remember { mutableStateOf(AppPrefs.isDasherSimProEnabled(context)) }
    var extraPackagesText by remember { mutableStateOf(AppPrefs.getExtraPackages(context)) }

    fun savePackagesConfig() {
        AppPrefs.setExternalPackagesEnabled(context, externalPackagesOn)
        AppPrefs.setDasherSimProEnabled(context, dasherSimProOn)
        AppPrefs.setExtraPackages(context, extraPackagesText)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Estado del servicio de accesibilidad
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
                        text = if (serviceActive) "Accesibilidad Activa" else "Verificar Servicio de Accesibilidad",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                }
                Text(
                    text = if (serviceActive) {
                        "DashPilotAccessibilityService está habilitado en el sistema."
                    } else {
                        "Activa DashPilotAuto en Accesibilidad para leer pantallas y ejecutar el autoclick."
                    },
                    color = theme.textSecondary,
                    fontSize = 12.sp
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

        // Paquetes monitoreados y Dasher Sim Pro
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
                    Text("Origen de Órdenes y Simuladores", color = theme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                Text(
                    text = "App oficial monitoreada siempre: com.doordash.driverapp",
                    color = theme.secondaryAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Detectar órdenes fuera de DoorDash",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (externalPackagesOn) "Permitido (simuladores / paquetes habilitados)" else "Restringido solo a la app oficial de DoorDash",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = externalPackagesOn,
                        onCheckedChange = { externalPackagesOn = it; savePackagesConfig() },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                    )
                }

                HorizontalDivider(color = theme.borderColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Incluir Dasher Sim Pro (com.dashersim.pro)",
                            color = theme.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Permite probar el autoclick con tu app simuladora externa",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    Switch(
                        checked = dasherSimProOn && externalPackagesOn,
                        enabled = externalPackagesOn,
                        onCheckedChange = { dasherSimProOn = it; savePackagesConfig() },
                        colors = SwitchDefaults.colors(checkedTrackColor = theme.primaryAccent)
                    )
                }

                OutlinedTextField(
                    value = extraPackagesText,
                    onValueChange = { extraPackagesText = it },
                    label = { Text("Otros paquetes opcionales (separados por coma)", fontSize = 11.sp) },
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
                    Text("Guardar configuración de paquetes", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}
