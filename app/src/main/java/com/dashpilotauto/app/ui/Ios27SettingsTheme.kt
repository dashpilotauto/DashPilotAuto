package com.dashpilotauto.app.ui
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat

fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return try {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return false
        val enabled = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        enabled.any { it.resolveInfo.serviceInfo.packageName == context.packageName }
    } catch (_: Exception) {
        false
    }
}

fun areNotificationsEnabledForApp(context: Context): Boolean {
    return try {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    } catch (_: Exception) {
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
    }
}

@Composable
fun Ios27Switch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    activeColor: Color = Color(0xFF34C759)
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) activeColor else Color(0xFF787880).copy(alpha = 0.34f),
        label = "ios27Track"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "ios27Thumb"
    )

    Box(
        modifier = modifier
            .width(47.dp)
            .height(27.dp)
            .clip(RoundedCornerShape(50))
            .background(trackColor)
            .clickable { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset, y = 2.dp)
                .size(23.dp)
                .shadow(2.dp, CircleShape)
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}

@Composable
fun Ios27DropdownTabSelector(
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    hasUpdateBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val currentTitle = tabs.getOrElse(selectedIndex) { tabs.firstOrNull() ?: "Inicio" }

    Box(modifier = modifier.fillMaxWidth()) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF1C1C1E).copy(alpha = 0.96f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                .clickable { expanded = true }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (hasUpdateBadge) Color(0xFF34C759) else Color(0xFF0A84FF))
                    )
                    Text(
                        text = "Ajustes iOS 27 • $currentTitle",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp
                    )
                }
                Text(
                    text = if (expanded) "▲" else "⌄",
                    color = Color(0xFFAEAEB2),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .background(Color(0xFF1C1C1E))
        ) {
            tabs.forEachIndexed { idx, label ->
                val isSelected = idx == selectedIndex
                val isUpdateTab = label.equals("Actualización", ignoreCase = true)
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    isSelected -> Color(0xFF0A84FF)
                                    isUpdateTab && hasUpdateBadge -> Color(0xFF34C759)
                                    else -> Color.White
                                },
                                fontWeight = if (isSelected || (isUpdateTab && hasUpdateBadge)) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 14.sp
                            )
                            if (isUpdateTab && hasUpdateBadge) {
                                Text(
                                    text = "NUEVA",
                                    color = Color.Black,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .background(Color(0xFF34C759), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            } else if (isSelected) {
                                Text("✓", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectTab(idx)
                    }
                )
            }
        }
    }
}

@Composable
fun Ios27LeftSidebarDrawer(
    visible: Boolean,
    tabs: List<String>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    onDismiss: () -> Unit,
    hasUpdateBadge: Boolean = false
) {
    if (!visible) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f))
            .clickable { onDismiss() }
    ) {
        Surface(
            color = Color(0xFF161618).copy(alpha = 0.97f),
            shape = RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp),
            modifier = Modifier
                .fillMaxHeight()
                .width(275.dp)
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(topEnd = 26.dp, bottomEnd = 26.dp))
                .clickable(enabled = false) {}
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Menú iOS 27",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "✕",
                        color = Color(0xFFAEAEB2),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.10f))
                            .clickable { onDismiss() }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }

                Text(
                    text = "Navegación rápida y ajustes",
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                tabs.forEachIndexed { idx, label ->
                    val selected = idx == selectedIndex
                    val isUpdate = label.equals("Actualización", ignoreCase = true)
                    Surface(
                        color = if (selected) Color(0xFF0A84FF).copy(alpha = 0.22f) else Color(0xFF242426),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectTab(idx)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                color = when {
                                    selected -> Color(0xFF0A84FF)
                                    isUpdate && hasUpdateBadge -> Color(0xFF34C759)
                                    else -> Color.White
                                },
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 14.sp
                            )
                            if (isUpdate && hasUpdateBadge) {
                                Text(
                                    text = "NUEVA",
                                    color = Color.Black,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier
                                        .background(Color(0xFF34C759), RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            } else if (selected) {
                                Text("●", color = Color(0xFF0A84FF), fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

enum class UiPlatformStyle(val label: String) {
    ONE_UI_9("Samsung One UI 9.0"),
    IOS_27("iOS 27"),
    ANDROID_NATIVE("Android")
}

@Composable
fun HelpExampleDialog(
    title: String?,
    onDismiss: () -> Unit
) {
    val activeTitle = title ?: return
    val exampleBody = when {
        activeTitle.contains("Milla", ignoreCase = true) || activeTitle.contains("Rendimiento", ignoreCase = true) ->
            "Ejemplo real: Una oferta de $12.50 por 5.0 mi y 22 min (incl. 4 min de espera) entrega $2.50/mi y $34.09/h reales. Si sube a 11.0 mi por $13.00, baja a $1.18/mi y se rechaza."
        activeTitle.contains("AR", ignoreCase = true) || activeTitle.contains("Aceptación", ignoreCase = true) ->
            "Ejemplo real: Si tu AR actual es 26% y configuraste activar en 22% y detener en 32%, el piloto automático opera dentro de la ventana y frena al llegar a 32%."
        activeTitle.contains("Portón", ignoreCase = true) || activeTitle.contains("GPS", ignoreCase = true) ->
            "Ejemplo real: Con radio de portón en 150 m, al acercarte al complejo la app muestra o copia automáticamente el código guardado sin buscarlo manualmente."
        activeTitle.contains("Espera", ignoreCase = true) || activeTitle.contains("Stack", ignoreCase = true) ->
            "Ejemplo real: Un stack de $18.00 en 7.5 mi con 18 min de conducción + 10 min de espera en tienda toma 28 min reales ($38.57/h). Si la espera suma 25 min, cae a $25.11/h."
        else ->
            "Ejemplo real: Combina pago total, distancia en millas, minutos estimados y tiempo de espera en comercio para calcular tu ganancia neta y evitar rutas de bajo margen."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Entendido", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
            }
        },
        title = { Text(text = "Ayuda: $activeTitle", fontWeight = FontWeight.Bold) },
        text = { Text(text = exampleBody, fontSize = 14.sp) }
    )
}
