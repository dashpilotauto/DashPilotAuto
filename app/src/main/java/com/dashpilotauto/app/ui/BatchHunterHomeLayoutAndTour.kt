package com.dashpilotauto.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dashpilotauto.app.engine.BatchHunterStyleDoorDashEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

private data class TourStepSpec(
    val title: String,
    val description: String,
    val keywordTag: String
)

@Composable
fun BatchHunterHomeStructureSection(
    isRunning: Boolean,
    onToggleRunning: () -> Unit,
    onOpenPermissionsTab: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterStyleDoorDashEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val bhCfg by BatchHunterStyleDoorDashEngine.config.collectAsState()
    val audit = remember(context) { auditDashPilotSystemPermissions(context) }

    var showTour by remember { mutableStateOf(false) }
    var tourStepIndex by remember { mutableIntStateOf(0) }

    val tourSteps = remember {
        listOf(
            TourStepSpec(
                title = "Iniciar y detener",
                description = "Tu interruptor principal. Una vez definido un filtro, pulsa Iniciar y DashPilotAuto revisará las ofertas de DoorDash y actuará sobre las que coincidan.",
                keywordTag = "ESTADO • INICIAR / DETENER"
            ),
            TourStepSpec(
                title = "Permisos",
                description = "DashPilotAuto necesita Accesibilidad (para leer las ofertas en pantalla) y Superposición (para la burbuja flotante). Actívalos para operar sin cortes.",
                keywordTag = "PERMISOS • ACCESIBILIDAD & BURBUJA"
            ),
            TourStepSpec(
                title = "Un filtro o varios",
                description = "Activa Varios filtros para usar coincidencia O entre los filtros activos (cualquier regla que cumpla dispara la acción) o déjalo desactivado para regla estricta.",
                keywordTag = "LÓGICA • COINCIDENCIA O / Y"
            ),
            TourStepSpec(
                title = "Pago mínimo",
                description = "Omite cualquier oferta de DoorDash que pague menos que el monto mínimo configurado (propinas incluidas).",
                keywordTag = "FILTRO • PAGO MÍNIMO ($)"
            ),
            TourStepSpec(
                title = "Distancia máxima",
                description = "Filtra por millas totales de la entrega. Las ofertas que superen el límite de millas se omiten o rechazan según tu regla.",
                keywordTag = "FILTRO • DISTANCIA MÁX. (MI)"
            ),
            TourStepSpec(
                title = "Máx. unidades y Máx. artículos",
                description = "Controla el volumen de ítems/unidades del pedido para evitar órdenes pesadas o de demasiados artículos.",
                keywordTag = "FILTRO • ÍTEMS / UNIDADES"
            ),
            TourStepSpec(
                title = "Máx. paradas / clientes y Zona/Dirección",
                description = "Limita órdenes múltiples/stacks y enfoca las entregas en zonas o direcciones clave del área (ej. Plano, Dallas, Garland, Richardson).",
                keywordTag = "FILTRO • PARADAS & ZONA DFW"
            ),
            TourStepSpec(
                title = "Listo: pulsa Iniciar",
                description = "Con tus filtros y permisos configurados, pulsa Iniciar para vigilar las ofertas de DoorDash.",
                keywordTag = "EJECUCIÓN • LISTO"
            )
        )
    }

    val statusCardBg = if (isRunning) Color(0xFFDCEEE2) else Color(0xFFF3F4F6)
    val statusBorderColor = if (isRunning) Color(0xFF1B7F3A) else Color(0xFFD1D5DB)
    val greenAction = Color(0xFF1B7F3A)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Tarjeta principal de estado estilo Batch Hunter (Servicio activo/detenido + Iniciar/Detener + Permisos)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = statusCardBg,
            border = BorderStroke(1.2.dp, statusBorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isRunning) greenAction.copy(alpha = 0.18f) else Color(0xFFE5E7EB),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isRunning) Icons.Default.PlayArrow else Icons.Default.Stop,
                                    contentDescription = null,
                                    tint = if (isRunning) greenAction else Color(0xFF4B5563)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = if (isRunning) "DashPilotAuto activo" else "Servicio detenido",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp,
                                color = Color(0xFF111827),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isRunning) "Revisando ofertas de DoorDash..." else "Pulsa Iniciar para empezar a monitorizar",
                                fontSize = 12.sp,
                                color = Color(0xFF374151),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Button(
                        onClick = onToggleRunning,
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) Color(0xFFD93025) else greenAction,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (isRunning) "Detener" else "Iniciar",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                // Píldoras de estado de permisos (Accesibilidad y Superposición)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PermissionPillBadge(
                        label = "Accesibilidad",
                        active = audit.accessibilityEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        }
                    )
                    PermissionPillBadge(
                        label = "Superposición",
                        active = audit.overlayEnabled,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                )
                            } else {
                                onOpenPermissionsTab()
                            }
                        }
                    )
                }

                OutlinedButton(
                    onClick = {
                        tourStepIndex = 0
                        showTour = true
                    },
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, greenAction.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Ver recorrido guiado de filtros y funciones",
                        color = greenAction,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 2. Varios filtros (Coincidencia O entre los filtros activos) + Rejilla de palabras clave
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Varios filtros",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = tokens.titleColor
                        )
                        Text(
                            text = "Coincidencia O entre los filtros activos",
                            fontSize = 12.sp,
                            color = tokens.bodyColor
                        )
                    }
                    Switch(
                        checked = bhCfg.multiFilterMatchOr,
                        onCheckedChange = { BatchHunterStyleDoorDashEngine.update(context, multiFilterMatchOr = it) }
                    )
                }

                Text(
                    text = "FILTROS • PALABRAS CLAVE DOORDASH",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.bodyColor
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeywordFilterCard(
                        keyword = "PAGO MÍNIMO",
                        valueText = String.format(Locale.US, "$%.2f+", bhCfg.minPayDollars),
                        modifier = Modifier.weight(1f)
                    )
                    KeywordFilterCard(
                        keyword = "DISTANCIA MÁX.",
                        valueText = String.format(Locale.US, "%.1f mi", bhCfg.maxDistanceMiles),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeywordFilterCard(
                        keyword = "MÁX. UNIDADES",
                        valueText = "Cualquiera >",
                        modifier = Modifier.weight(1f)
                    )
                    KeywordFilterCard(
                        keyword = "MÁX. ARTÍCULOS",
                        valueText = "Cualquiera >",
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    KeywordFilterCard(
                        keyword = "MÁX. PARADAS",
                        valueText = "${bhCfg.maxStopsOrCustomers} entregas",
                        modifier = Modifier.weight(1f)
                    )
                    KeywordFilterCard(
                        keyword = "MÁX. CLIENTES",
                        valueText = "Cualquiera >",
                        modifier = Modifier.weight(1f)
                    )
                }

                KeywordFilterCard(
                    keyword = "ZONA / DIRECCIÓN TIENDA",
                    valueText = bhCfg.zoneFilterText,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showTour) {
        val step = tourSteps[tourStepIndex.coerceIn(0, tourSteps.lastIndex)]
        Dialog(onDismissRequest = { showTour = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = step.keywordTag,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = greenAction
                    )
                    Text(
                        text = step.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                    Text(
                        text = step.description,
                        fontSize = 13.sp,
                        color = Color(0xFF374151)
                    )

                    // Indicador de progreso de pasos
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        tourSteps.indices.forEach { idx ->
                            val active = idx == tourStepIndex
                            Box(
                                modifier = Modifier
                                    .height(6.dp)
                                    .weight(if (active) 2f else 1f)
                                    .background(
                                        color = if (active) greenAction else Color(0xFFD1D5DB),
                                        shape = RoundedCornerShape(50)
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showTour = false }) {
                            Text("Omitir recorrido", color = Color(0xFF4B5563), fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (tourStepIndex > 0) {
                                TextButton(onClick = { tourStepIndex -= 1 }) {
                                    Text("Atrás", color = Color(0xFF111827), fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Button(
                                onClick = {
                                    if (tourStepIndex < tourSteps.lastIndex) {
                                        tourStepIndex += 1
                                    } else {
                                        showTour = false
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = greenAction)
                            ) {
                                Text(
                                    text = if (tourStepIndex < tourSteps.lastIndex) "Siguiente" else "Hecho",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionPillBadge(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val fg = if (active) Color(0xFF1B7F3A) else Color(0xFFD93025)
    val bg = if (active) Color(0xFFE8F5E9) else Color(0xFFFDECEC)
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (active) Icons.Default.CheckCircle else Icons.Default.Error,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = fg,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun KeywordFilterCard(
    keyword: String,
    valueText: String,
    modifier: Modifier = Modifier
) {
    val tokens = DesignSystemThemeEngine.rememberTokens()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.screenBackground.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = keyword,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.titleColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                fontSize = 12.sp,
                color = tokens.bodyColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
