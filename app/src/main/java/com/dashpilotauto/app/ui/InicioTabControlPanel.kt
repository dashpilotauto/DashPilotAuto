package com.dashpilotauto.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun InicioTabControlPanel(
    allTabs: List<String>,
    autoAcceptEnabled: Boolean,
    onToggleAutoAccept: (Boolean) -> Unit,
    autoRejectEnabled: Boolean,
    onToggleAutoReject: (Boolean) -> Unit,
    bubbleVisible: Boolean,
    onToggleBubbleVisible: (Boolean) -> Unit,
    onOpenPermissionsTab: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { TabVisibilityManager.init(context) }

    val hiddenTabs by TabVisibilityManager.hiddenTabs.collectAsState()
    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xE61C1C1E)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    var showVisibilitySelector by remember { mutableStateOf(true) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Centro de Control • Inicio",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )
        Text(
            text = "Administra funciones, interruptores principales y decide qué pestañas se muestran u ocultan. Los permisos del sistema están en 'Permisos'.",
            fontSize = 12.sp,
            color = subColor
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Interruptores Principales",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Burbuja Flotante", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = titleColor)
                        Text("Mostrar u ocultar burbuja sobre pantalla", fontSize = 12.sp, color = subColor)
                    }
                    Switch(checked = bubbleVisible, onCheckedChange = onToggleBubbleVisible)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Aceptar Ofertas", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = titleColor)
                        Text("Acepta según filtros configurados", fontSize = 12.sp, color = subColor)
                    }
                    Switch(checked = autoAcceptEnabled, onCheckedChange = onToggleAutoAccept)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Rechazar Ofertas", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = titleColor)
                        Text("Rechaza fuera de margen o lista negra", fontSize = 12.sp, color = subColor)
                    }
                    Switch(checked = autoRejectEnabled, onCheckedChange = onToggleAutoReject)
                }

                OutlinedButton(
                    onClick = onOpenPermissionsTab,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Ir a Permisos y Comandos del Sistema", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Visibilidad de Pestañas y Apartados",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = titleColor,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { showVisibilitySelector = !showVisibilitySelector }) {
                        Text(if (showVisibilitySelector) "Ocultar" else "Mostrar", color = Color(0xFF0A84FF))
                    }
                }

                if (showVisibilitySelector) {
                    val configurableTabs = allTabs.filter {
                        !it.equals("Inicio", ignoreCase = true) && !it.equals("Permisos", ignoreCase = true)
                    }
                    configurableTabs.forEach { tabName ->
                        val isVisible = !hiddenTabs.contains(tabName)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = tabName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = titleColor
                            )
                            Switch(
                                checked = isVisible,
                                onCheckedChange = { checked ->
                                    TabVisibilityManager.setTabVisible(context, tabName, checked)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
