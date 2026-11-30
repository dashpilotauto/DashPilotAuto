package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object PopFlatPalette {
    val CyanElectric = Color(0xFF00C6D7)
    val CoralPink = Color(0xFFF25C78)
    val VibrantOrange = Color(0xFFF38B2B)
    val IndigoRoyal = Color(0xFF5A62D6)
    val CarbonBlack = Color(0xFF141414)
    val PureWhite = Color(0xFFFFFFFF)
    val SoftCanvas = Color(0xFFF5F6F8)
    val InkDark = Color(0xFF1A1D24)
    val InkMuted = Color(0xFF5A6070)
}

@Composable
fun PopFlatSpeedBannerHeader(
    title: String,
    subtitle: String = "v0.6.6 • DOORDASH AUTOMATION",
    bannerColor: Color = PopFlatPalette.CarbonBlack
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bannerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Líneas laterales tipo velocidad (izquierda)
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.95f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
                Box(Modifier.fillMaxWidth(0.75f).height(2.dp).background(Color.White.copy(alpha = 0.65f)))
                Box(Modifier.fillMaxWidth(0.90f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title.uppercase(),
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    letterSpacing = 1.4.sp,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = subtitle,
                    color = PopFlatPalette.CyanElectric,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Líneas laterales tipo velocidad (derecha)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(Modifier.fillMaxWidth(0.95f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
                Box(Modifier.fillMaxWidth(0.75f).height(2.dp).background(Color.White.copy(alpha = 0.65f)))
                Box(Modifier.fillMaxWidth(0.90f).height(2.dp).background(Color.White.copy(alpha = 0.85f)))
            }
        }
    }
}

@Composable
fun PopFlatCategoryStripButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    backgroundColor: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = backgroundColor,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(32.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
fun PopFlatHomeCommandDeck(
    onNavigateToTab: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        PopFlatSpeedBannerHeader(
            title = "DASHPILOT",
            subtitle = "PANEL DE CONTROL • DOORDASH"
        )

        // 4 franjas horizontales idénticas a la estructura de la pantalla central de referencia
        PopFlatCategoryStripButton(
            title = "Filtros y AR",
            subtitle = "Pago mín, Millas, Tiempo y Stacks",
            icon = Icons.Outlined.Tune,
            backgroundColor = PopFlatPalette.CyanElectric,
            onClick = { onNavigateToTab(1) }
        )

        PopFlatCategoryStripButton(
            title = "Simulador DoorDash",
            subtitle = "Pruebas de ofertas y rutas en vivo",
            icon = Icons.Outlined.Explore,
            backgroundColor = PopFlatPalette.CoralPink,
            onClick = { onNavigateToTab(2) }
        )

        PopFlatCategoryStripButton(
            title = "Burbuja y Diseño",
            subtitle = "Controles flotantes y apariencia",
            icon = Icons.Outlined.RadioButtonChecked,
            backgroundColor = PopFlatPalette.VibrantOrange,
            onClick = { onNavigateToTab(3) }
        )

        PopFlatCategoryStripButton(
            title = "Permisos y Voz",
            subtitle = "Accesibilidad, Superposición y Audio",
            icon = Icons.Outlined.SettingsSuggest,
            backgroundColor = PopFlatPalette.IndigoRoyal,
            onClick = { onNavigateToTab(12) }
        )
    }
}

@Composable
fun PopFlatBottomQuickDock(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onCenterActionClick: () -> Unit
) {
    Surface(
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E6EE)),
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onSelectTab(0) }) {
                Icon(
                    imageVector = Icons.Outlined.Home,
                    contentDescription = "Inicio",
                    tint = if (selectedTab == 0) PopFlatPalette.VibrantOrange else PopFlatPalette.InkDark,
                    modifier = Modifier.size(26.dp)
                )
            }
            IconButton(onClick = { onSelectTab(1) }) {
                Icon(
                    imageVector = Icons.Outlined.StarBorder,
                    contentDescription = "Filtros y AR",
                    tint = if (selectedTab == 1) PopFlatPalette.CyanElectric else PopFlatPalette.InkDark,
                    modifier = Modifier.size(26.dp)
                )
            }

            // Botón central circular naranja (+) idéntico a la barra de la imagen
            Surface(
                shape = CircleShape,
                color = PopFlatPalette.VibrantOrange,
                modifier = Modifier
                    .size(48.dp)
                    .clickable(onClick = onCenterActionClick)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Acción Rápida",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            IconButton(onClick = { onSelectTab(2) }) {
                Icon(
                    imageVector = Icons.Outlined.AccountBalanceWallet,
                    contentDescription = "Simulador y Ganancias",
                    tint = if (selectedTab == 2) PopFlatPalette.CoralPink else PopFlatPalette.InkDark,
                    modifier = Modifier.size(25.dp)
                )
            }
            IconButton(onClick = { onSelectTab(12) }) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Permisos y Ajustes",
                    tint = if (selectedTab >= 12) PopFlatPalette.IndigoRoyal else PopFlatPalette.InkDark,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}
