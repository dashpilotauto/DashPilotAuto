package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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

data class MenuSectionIconSpec(
    val index: Int,
    val title: String,
    val icon: ImageVector,
    val accent: Color
)

object DashPilotIconMenuCatalog {
    val sections: List<MenuSectionIconSpec> = listOf(
        MenuSectionIconSpec(0, "Inicio", Icons.Outlined.Home, PopFlatPalette.VibrantOrange),
        MenuSectionIconSpec(1, "Filtros y AR", Icons.Outlined.Tune, PopFlatPalette.CyanElectric),
        MenuSectionIconSpec(2, "Simulador DD", Icons.Outlined.Explore, PopFlatPalette.CoralPink),
        MenuSectionIconSpec(3, "Burbuja y Diseño", Icons.Outlined.RadioButtonChecked, PopFlatPalette.VibrantOrange),
        MenuSectionIconSpec(4, "Mensajes y Portones", Icons.Outlined.Key, PopFlatPalette.IndigoRoyal),
        MenuSectionIconSpec(5, "Estadísticas", Icons.Outlined.Insights, PopFlatPalette.CyanElectric),
        MenuSectionIconSpec(11, "Actualización", Icons.Outlined.SystemUpdate, PopFlatPalette.CoralPink),
        MenuSectionIconSpec(12, "Permisos", Icons.Outlined.VerifiedUser, PopFlatPalette.IndigoRoyal),
        MenuSectionIconSpec(13, "Comando de Voz", Icons.Outlined.Mic, PopFlatPalette.CyanElectric),
        MenuSectionIconSpec(14, "Contacto", Icons.Outlined.SupportAgent, PopFlatPalette.VibrantOrange)
    )

    fun specForTab(tabIndex: Int): MenuSectionIconSpec {
        return sections.firstOrNull { it.index == tabIndex }
            ?: MenuSectionIconSpec(tabIndex, "Configuración", Icons.Outlined.Settings, PopFlatPalette.IndigoRoyal)
    }
}

@Composable
fun AllScreensPopFlatHeader(tabIndex: Int) {
    val spec = DashPilotIconMenuCatalog.specForTab(tabIndex)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PopFlatSpeedBannerHeader(
            title = spec.title,
            subtitle = "DASHPILOT • CONFIGURACIÓN Y AUTOMATIZACIÓN",
            bannerColor = PopFlatPalette.CarbonBlack
        )

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = spec.accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, spec.accent.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = spec.title,
                    tint = spec.accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "${spec.title} • Ajustes y Controles Activos",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = PopFlatPalette.InkDark,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun IconLabeledConfigMenuRow(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val rowBg = if (selected) accentColor.copy(alpha = 0.16f) else Color.White
    val borderCol = if (selected) accentColor else Color(0xFFE5E7EB)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = rowBg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderCol),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .background(accentColor.copy(alpha = 0.18f), RoundedCornerShape(8.dp))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = PopFlatPalette.InkDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = PopFlatPalette.InkMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
