package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun IosInicioActionsDeck(
    bubbleVisible: Boolean,
    isPaused: Boolean,
    onToggleBubble: () -> Unit,
    onTogglePause: () -> Unit,
    onExpandBubble: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dark = isSystemInDarkTheme()
    val glassSurface = if (dark) {
        Brush.verticalGradient(
            colors = listOf(Color(0xFF282A30), Color(0xFF1B1C20))
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(Color(0xFFFDFEFE), Color(0xFFF1F4F9))
        )
    }
    val borderColor = if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFF0A84FF).copy(alpha = 0.18f)
    val secondaryText = if (dark) Color.White else Color(0xE61C1C1E)
    val secondaryBg = if (dark) Color(0xFF2C2C2E).copy(alpha = 0.92f) else Color.White.copy(alpha = 0.94f)

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(999.dp),
                ambientColor = Color(0xFF0A84FF).copy(alpha = 0.14f),
                spotColor = Color.Black.copy(alpha = 0.16f)
            )
    ) {
        Column(
            modifier = Modifier
                .background(glassSurface, RoundedCornerShape(999.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onExpandBubble,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0A84FF),
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(vertical = 13.dp, horizontal = 16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Expandir Burbuja",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onToggleBubble,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = secondaryBg,
                        contentColor = if (bubbleVisible) Color(0xFF34C759) else secondaryText
                    ),
                    contentPadding = PaddingValues(vertical = 11.dp, horizontal = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (bubbleVisible) "Burbuja • On" else "Burbuja • Off",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onTogglePause,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, borderColor),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = secondaryBg,
                        contentColor = if (isPaused) Color(0xFFFF9F0A) else secondaryText
                    ),
                    contentPadding = PaddingValues(vertical = 11.dp, horizontal = 12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (isPaused) "Reanudar (▶)" else "Pausar (⏸)",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
