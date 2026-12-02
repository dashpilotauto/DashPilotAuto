package com.dashpilotauto.app.ui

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
import com.dashpilotauto.app.ui.theme.*
import com.dashpilotauto.app.data.AppPrefs

enum class NavRoute { HOME, SIMULATOR, GATES }

@Composable
fun DashPilotRoot() {
    var currentRoute by remember { mutableStateOf(NavRoute.HOME) }
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = SurfaceDark, contentColor = TextSecondary, tonalElevation = 8.dp) {
                NavigationBarItem(selected = currentRoute == NavRoute.HOME, onClick = { currentRoute = NavRoute.HOME }, icon = { Icon(Icons.Rounded.Home, "Inicio") }, label = { Text("Inicio") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentBlue, selectedTextColor = AccentBlue, indicatorColor = Color.Transparent))
                NavigationBarItem(selected = currentRoute == NavRoute.SIMULATOR, onClick = { currentRoute = NavRoute.SIMULATOR }, icon = { Icon(Icons.Rounded.PlayArrow, "Simulador") }, label = { Text("Simulador") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentGreen, selectedTextColor = AccentGreen, indicatorColor = Color.Transparent))
                NavigationBarItem(selected = currentRoute == NavRoute.GATES, onClick = { currentRoute = NavRoute.GATES }, icon = { Icon(Icons.Rounded.VpnKey, "Portones") }, label = { Text("Portones") }, colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentAmber, selectedTextColor = AccentAmber, indicatorColor = Color.Transparent))
            }
        },
        containerColor = BgDark
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (currentRoute) {
                NavRoute.HOME -> DashboardScreen()
                NavRoute.SIMULATOR -> WebStyleDasherSimulatorTab()
                NavRoute.GATES -> PlaceholderScreen("Gestión de Portones (v2.1.0)")
            }
        }
    }
}

@Composable
fun DashboardScreen() {
    val context = LocalContext.current
    var autoClick by remember { mutableStateOf(AppPrefs.isAutoClickEnabled(context)) }
    var minPayout by remember { mutableStateOf(AppPrefs.getMinPayout(context)) }
    var minDpm by remember { mutableStateOf(AppPrefs.getMinDpm(context)) }
    var maxMiles by remember { mutableStateOf(AppPrefs.getMaxMiles(context)) }

    LaunchedEffect(autoClick, minPayout, minDpm, maxMiles) {
        AppPrefs.setAutoClickEnabled(context, autoClick)
        AppPrefs.setMinPayout(context, minPayout)
        AppPrefs.setMinDpm(context, minDpm)
        AppPrefs.setMaxMiles(context, maxMiles)
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("DashPilot Auto", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TextPrimary)
        
        // Tarjeta de Control Principal
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Auto-Clicker & Navegación", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(if(autoClick) "Escáner ACTIVO" else "Pausado", color = if(autoClick) AccentGreen else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Switch(checked = autoClick, onCheckedChange = { autoClick = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AccentGreen))
                }
            }
        }

        // Tarjeta de Filtros
        Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = SurfaceDark), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Reglas de Aceptación", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                
                FilterSliderRow("Pago Mínimo", "$%.2f".format(minPayout), minPayout, 3f..20f) { minPayout = (it * 4).toInt() / 4f }
                FilterSliderRow("Mínimo $/Milla", "$%.2f/mi".format(minDpm), minDpm, 0.5f..4f) { minDpm = (it * 4).toInt() / 4f }
                FilterSliderRow("Millas Máximas", "%.1f mi".format(maxMiles), maxMiles, 1f..15f) { maxMiles = (it * 2).toInt() / 2f }
                
                Text("Nota: Se aplicará Escudo Anti-Trampas (-\$3.00) en tiendas lentas.", color = AccentAmber, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
fun FilterSliderRow(label: String, valueStr: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 13.sp)
            Text(valueStr, color = AccentBlue, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = AccentBlue, activeTrackColor = AccentBlue))
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(title, color = TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
}
