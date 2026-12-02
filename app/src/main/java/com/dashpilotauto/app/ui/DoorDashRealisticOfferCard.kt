package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonPinCircle
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun DoorDashRealisticOfferOverlayCard(
    payoutDollars: Double,
    stopsCount: Int,
    distanceMiles: Double,
    durationMinutes: Int,
    merchantName: String,
    merchantAddress: String,
    countdownSeconds: Int,
    tierBadgeText: String = "Pago elevado para Platinum",
    onAcceptClick: () -> Unit,
    onRejectClick: () -> Unit
) {
    val ddRed = Color(0xFFEB1700)
    val ddRedDark = Color(0xFFB81200)
    val platinumBlue = Color(0xFF1E40AF)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFE9EDF2), RoundedCornerShape(999.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Fila superior con botón flotante "Rechazar" estilo DoorDash (Pantalla 6 y 7)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            Surface(
                onClick = onRejectClick,
                shape = CircleShape,
                color = Color.White,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, Color(0xFFE5E7EB))
            ) {
                Text(
                    text = "Rechazar",
                    color = Color(0xE61C1C1E),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Tarjeta blanca inferior idéntica a Pantalla 6 y Pantalla 7 de DoorDash
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color.White,
            shadowElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Indicador superior de arrastre
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .background(Color(0xFFD1D5DB), CircleShape)
                )

                // Etiqueta "Pago elevado para Platinum"
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = platinumBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = tierBadgeText,
                        color = platinumBlue,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }

                // Monto principal grande en azul + "incl. propinas"
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = String.format(Locale.US, "$%.2f", payoutDollars),
                        color = platinumBlue,
                        fontWeight = FontWeight.Black,
                        fontSize = 34.sp,
                        lineHeight = 36.sp
                    )
                    Text(
                        text = "incl. propinas",
                        color = Color(0xFF4B5563),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                // Línea de paradas, millas y minutos: "2 paradas (8.1 mi) • 30 min"
                Text(
                    text = String.format(
                        Locale.US,
                        "%d paradas (%.1f mi) • %d min",
                        stopsCount.coerceAtLeast(1),
                        distanceMiles,
                        durationMinutes
                    ),
                    color = Color(0xFF1F2937),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                HorizontalDivider(color = Color(0xFFE5E7EB))

                // Comercio y dirección exacta
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Storefront,
                        contentDescription = null,
                        tint = ddRed,
                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                    )
                    Column {
                        Text(
                            text = merchantName,
                            color = Color(0xE61C1C1E),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = merchantAddress,
                            color = Color(0xFF374151),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Punto de entrega al cliente
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PersonPinCircle,
                        contentDescription = null,
                        tint = Color(0xFF374151),
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Punto de entrega al cliente",
                        color = Color(0xFF1F2937),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Botón rojo ancho "Aceptar" con contador regresivo a la derecha (0:42)
                Surface(
                    onClick = onAcceptClick,
                    shape = CircleShape,
                    color = ddRed,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Aceptar",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 18.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .background(ddRedDark)
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = String.format(Locale.US, "0:%02d", countdownSeconds.coerceIn(0, 59)),
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
