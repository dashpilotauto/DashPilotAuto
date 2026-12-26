package com.dashpilotauto.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.AppThemeStyle

@Composable
fun ThemedSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    theme: AppThemeStyle,
    modifier: Modifier = Modifier
) {
    val isCyber = theme.switchStyle == "CYBER_TACTICAL"
    val isIos = theme.switchStyle == "IOS_PLATINUM"

    val trackShape = when {
        isCyber -> RoundedCornerShape(6.dp)
        isIos -> CircleShape
        else -> RoundedCornerShape(14.dp)
    }
    val thumbShape = when {
        isCyber -> RoundedCornerShape(4.dp)
        else -> CircleShape
    }

    val trackColor by animateColorAsState(
        targetValue = when {
            checked && isIos -> Color(0xFF34C759)
            checked && isCyber -> theme.secondaryAccent.copy(alpha = 0.35f)
            checked -> theme.primaryAccent
            isIos -> Color(0xFFCBD5E1)
            else -> theme.elevatedSurface
        },
        label = "themedSwitchTrack"
    )

    val borderColor = when {
        isCyber -> if (checked) theme.secondaryAccent else theme.borderColor
        else -> theme.borderColor.copy(alpha = 0.6f)
    }

    val thumbColor = when {
        isCyber && checked -> theme.secondaryAccent
        else -> Color.White
    }

    Box(
        modifier = modifier
            .width(if (isCyber) 50.dp else 48.dp)
            .height(if (isCyber) 26.dp else 28.dp)
            .clip(trackShape)
            .background(trackColor)
            .border(if (isCyber) 1.5.dp else 1.dp, borderColor, trackShape)
            .semantics {
                role = Role.Switch
                stateDescription = if (checked) "Activado" else "Desactivado"
            }
            .clickable { onCheckedChange(!checked) }
            .padding(3.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(if (isCyber) 18.dp else 20.dp)
                .clip(thumbShape)
                .background(thumbColor)
        )
    }
}
