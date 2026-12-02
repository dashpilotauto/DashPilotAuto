package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.ui.theme.*

enum class NavRoute { HOME, SIMULATOR, GATES, SETTINGS }

@Composable
fun DashPilotRoot() {
    var currentRoute by remember { mutableStateOf(NavRoute.HOME) }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceDark,
                contentColor = TextSecondary,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = currentRoute == NavRoute.HOME,
                    onClick = { currentRoute = NavRoute.HOME },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = "Inicio") },
                    label = { Text("Inicio", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentBlue, selectedTextColor = AccentBlue, indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = currentRoute == NavRoute.SIMULATOR,
                    onClick = { currentRoute = NavRoute.SIMULATOR },
                    icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = "Simulador") },
                    label = { Text("Simulador", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentGreen, selectedTextColor = AccentGreen, indicatorColor = Color.Transparent)
                )
                NavigationBarItem(
                    selected = currentRoute == NavRoute.GATES,
                    onClick = { currentRoute = NavRoute.GATES },
                    icon = { Icon(Icons.Rounded.VpnKey, contentDescription = "Portones") },
                    label = { Text("Portones", fontWeight = FontWeight.SemiBold) },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = AccentAmber, selectedTextColor = AccentAmber, indicatorColor = Color.Transparent)
                )
            }
        },
        containerColor = BgDark
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (currentRoute) {
                NavRoute.HOME -> DashboardScreen(onNavigate = { currentRoute = it })
                NavRoute.SIMULATOR -> WebStyleDasherSimulatorTab()
                NavRoute.GATES -> PlaceholderScreen("Gestión de Portones (v1.2.2)")
                NavRoute.SETTINGS -> PlaceholderScreen("Ajustes")
            }
        }
    }
}

@Composable
fun DashboardScreen(onNavigate: (NavRoute) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(text = "DashPilot Auto", fontSize = 28.sp, fontWeight = FontWeight.Black, color = TextPrimary)
        Text(text = "v1.2.2 • Rediseño Maestro", fontSize = 14.sp, color = AccentBlue, fontWeight = FontWeight.Bold)

        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ganancias Hoy (Simuladas)", color = TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("$165.50", color = AccentGreen, fontSize = 36.sp, fontWeight = FontWeight.Black)
            }
        }

        Button(
            onClick = { onNavigate(NavRoute.SIMULATOR) },
            modifier = Modifier.fillMaxWidth().height(80.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(32.dp))
                Column {
                    Text("Abrir Simulador Web", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Prueba órdenes de Dallas/Plano", fontSize = 12.sp, color = Color.White.copy(alpha=0.8f))
                }
            }
        }

        Button(
            onClick = { onNavigate(NavRoute.GATES) },
            modifier = Modifier.fillMaxWidth().height(80.dp),
            shape = RoundedCornerShape(20.dp),
            colors = ButtonDefaults.buttonColors(containerColor = SurfaceDark)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(Icons.Rounded.VpnKey, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(32.dp))
                Column {
                    Text("Códigos de Portones", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Gestiona tus accesos", fontSize = 12.sp, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
fun PlaceholderScreen(title: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(title, color = TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}
