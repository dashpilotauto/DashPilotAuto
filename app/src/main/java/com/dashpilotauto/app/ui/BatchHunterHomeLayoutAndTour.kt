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
import com.dashpilotauto.app.engine.OfferEvaluationEngine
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

    val audit = remember(context) { auditDashPilotSystemPermissions(context) }

    var showTour by remember { mutableStateOf(false) }
    var tourStepIndex by remember { mutableIntStateOf(0) }

    val tourSteps = remember {
        listOf(
            TourStepSpec(
                title = "Iniciar y detener",
                description = "Tu interruptor principal. Una vez configurado tu filtro en Filtros y AR, pulsa Iniciar para monitorizar ofertas de DoorDash y mostrar la burbuja.",
                keywordTag = "ESTADO • INICIAR / DETENER"
            ),
            TourStepSpec(
                title = "Permisos",
                description = "DashPilotAuto necesita Accesibilidad (para leer las ofertas en pantalla) y Superposición (para la burbuja flotante).",
                keywordTag = "PERMISOS • ACCESIBILIDAD & BURBUJA"
            ),
            TourStepSpec(
                title = "Filtros y AR unificados",
                description = "Configura Pago mínimo, Distancia máx., $/milla, $/hora, paradas y zona en Filtros y AR sin duplicar reglas ni chocar con otros filtros.",
                keywordTag = "FILTROS Y AR • SIN CHOQUES"
            )
        )
    }

    val statusCardBg = if (isRunning) Color(0xFFDCEEE2) else Color(0xFFF3F4F6)
    val statusBorderColor = if (isRunning) Color(0xFF1B7F3A) else Color(0xFFD1D5DB)
    val greenAction = Color(0xFF1B7F3A)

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
                            text = if (isRunning) "Burbuja y reglas listas para DoorDash" else "Pulsa Iniciar para empezar a monitorizar",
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
                    text = "Ver recorrido guiado",
                    color = greenAction,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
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

// Rejilla combinada y sincronizada exclusivamente dentro de Filtros y AR para evitar choques
@Composable
fun UnifiedFiltersAndArKeywordGridSection() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterStyleDoorDashEngine.init(context)
        com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val bhCfg by BatchHunterStyleDoorDashEngine.config.collectAsState()
    val tuningCfg by com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine.config.collectAsState()

    val primaryRule = tuningCfg.priorityRules.firstOrNull { it.enabled }
    val effectivePay = bhCfg.minPayDollars
    val effectiveMaxMiles = primaryRule?.maxMiles ?: bhCfg.maxDistanceMiles
    val effectiveMinDpm = primaryRule?.minDollarsPerMile ?: 1.75
    val effectiveMinDph = 22.0
    val effectiveMaxMins = 40 + tuningCfg.travelTimeAdjustMinutes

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
                        text = if (bhCfg.multiFilterMatchOr) "Coincidencia O entre los filtros activos" else "Coincidencia Y (sincronizado con Filtros y AR)",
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
                text = "PARÁMETROS UNIFICADOS • FILTROS Y AR",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.bodyColor
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "PAGO MÍNIMO",
                    valueText = String.format(Locale.US, "$%.2f+", effectivePay),
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "DISTANCIA MÁX.",
                    valueText = String.format(Locale.US, "%.1f mi", effectiveMaxMiles),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "MÍN. $/MILLA",
                    valueText = String.format(Locale.US, "$%.2f/mi", effectiveMinDpm),
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "MÍN. $/HORA",
                    valueText = String.format(Locale.US, "$%.0f/h", effectiveMinDph),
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
                    keyword = "TIEMPO MÁX.",
                    valueText = "${effectiveMaxMins} min",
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
