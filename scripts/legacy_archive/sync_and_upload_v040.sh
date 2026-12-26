#!/usr/bin/env bash
set -euo pipefail

ESC=$(printf '\033')
GREEN="${ESC}[1;32m"
RESET="${ESC}[0m"

exec > >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }')
exec 2> >(awk -v g="$GREEN" -v r="$RESET" '{ print g $0 r; fflush() }' >&2)
trap 'printf "%s" "$RESET"' EXIT

TARGET_ROOT="app/src/main/java/com/dashpilotauto/app"
PKG="com.dashpilotauto.app"

echo "=================================================================="
echo " SINCRONIZANDO PAQUETE com.dashpilotauto.app, COMPILANDO Y SUBIENDO"
echo "=================================================================="

rm -rf "app/src/main/java/com/dashfilter2/app/ui/command" \
       "app/src/main/java/com/dashfilter2/app/domain/intelligence"

mkdir -p "$TARGET_ROOT/ui/command" "$TARGET_ROOT/domain/intelligence"

python3 - <<'PY'
from pathlib import Path

root = Path("app/src/main/java/com/dashpilotauto/app")
pkg = "com.dashpilotauto.app"

engine_code = f"""package {pkg}.domain.intelligence

import kotlin.math.max
import kotlin.math.roundToInt

enum class UiDesignEngine(val displayName: String, val subtitle: String) {{
    ONE_UI_9("Samsung One UI 9.0", "Ergonomía a una mano, squircles y paneles inferiores"),
    IOS_27("iOS 27 Spatial Glass", "Cristal translúcido, cápsula dinámica y bordes especulares"),
    ANDROID_EXPRESSIVE("Android Expressive", "Material de alto contraste y tarjetas tonales")
}}

data class DailyFinancialTelemetry(
    val grossEarnings: Double = 0.0,
    val totalMiles: Double = 0.0,
    val activeMinutes: Int = 0,
    val acceptedCount: Int = 0,
    val rejectedCount: Int = 0,
    val dailyGoal: Double = 200.0,
    val fuelCostPerMile: Double = 0.14,
    val irsDeductionRate: Double = 0.70
) {{
    val estimatedFuelExpense: Double get() = totalMiles * fuelCostPerMile
    val trueNetProfit: Double get() = max(0.0, grossEarnings - estimatedFuelExpense)
    val irsTaxDeductionSaved: Double get() = totalMiles * irsDeductionRate
    val realHourlyRate: Double get() = if (activeMinutes > 0) (trueNetProfit / (activeMinutes / 60.0)) else 0.0
    val dollarsPerMile: Double get() = if (totalMiles > 0.0) (grossEarnings / totalMiles) else 0.0
    val goalProgress: Float get() = if (dailyGoal > 0.0) (grossEarnings / dailyGoal).toFloat().coerceIn(0f, 1f) else 0f
}}

data class GateCodeVaultItem(
    val id: String,
    val complexName: String,
    val code: String,
    val notes: String,
    val distanceMeters: Int
)

object CommandCenterEngine {{
    fun evaluateSmartOffer(
        payout: Double,
        miles: Double,
        estimatedMinutes: Int,
        storeName: String,
        minDollarsPerMile: Double,
        minHourlyRate: Double,
        blacklistedStores: Set<String>,
        boomerangActive: Boolean,
        headsTowardBase: Boolean
    ): Pair<Boolean, String> {{
        if (blacklistedStores.any {{ storeName.contains(it, ignoreCase = true) }}) {{
            return false to "Bloqueado: comercio en lista negra ($storeName)"
        }}
        if (boomerangActive && !headsTowardBase) {{
            return false to "Modo Boomerang activo: aleja de tu zona base"
        }}
        val dpm = if (miles > 0.0) payout / miles else payout
        val effectiveHours = max(estimatedMinutes, 8) / 60.0
        val projectedHourly = payout / effectiveHours

        if (dpm < minDollarsPerMile) {{
            return false to String.format("Bajo $/mi: $%.2f/mi (mínimo $%.2f)", dpm, minDollarsPerMile)
        }}
        if (projectedHourly < minHourlyRate) {{
            return false to String.format("Bajo $/hr real: $%.2f/hr (mínimo $%.2f)", projectedHourly, minHourlyRate)
        }}
        return true to String.format("Aprobada: $%.2f/mi • $%.2f/hr proyectado", dpm, projectedHourly)
    }}

    fun buildWhatsAppContactUrl(
        phoneDigits: String = "16826831558",
        senderName: String,
        category: String,
        messageBody: String,
        deviceId: String
    ): String {{
        val rawText = buildString {{
            append("Hola Josue (DashPilotAuto v0.4.0)\\n")
            append("• Nombre: ${{senderName.ifBlank {{ "Conductor" }}}}\\n")
            append("• Motivo: $category\\n")
            append("• ID Equipo: $deviceId\\n")
            append("• Mensaje: $messageBody")
        }}
        val encoded = java.net.URLEncoder.encode(rawText, "UTF-8")
        return "https://wa.me/$phoneDigits?text=$encoded"
    }}

    fun formatPercent(progress: Float): Int = (progress * 100f).roundToInt()
}}
"""

ui_code = f"""package {pkg}.ui.command

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import {pkg}.domain.intelligence.*

@Composable
fun CommandCenterHomeScreen(
    allPermissionsGranted: Boolean = true,
    isAutoPilotActive: Boolean = false,
    isBubbleVisible: Boolean = false,
    boomerangModeActive: Boolean = false,
    selectedEngine: UiDesignEngine = UiDesignEngine.ONE_UI_9,
    telemetry: DailyFinancialTelemetry = DailyFinancialTelemetry(),
    nearbyGateCode: GateCodeVaultItem? = null,
    isProUnlocked: Boolean = false,
    onRequestMissingPermissions: () -> Unit = {{}},
    onToggleAutoPilot: (Boolean) -> Unit = {{}},
    onToggleBubble: () -> Unit = {{}},
    onToggleBoomerang: (Boolean) -> Unit = {{}},
    onSelectEngine: (UiDesignEngine) -> Unit = {{}},
    onOpenTab: (String) -> Unit = {{}}
) {{
    val context = LocalContext.current
    val cardCorner: Dp = when (selectedEngine) {{
        UiDesignEngine.ONE_UI_9 -> 28.dp
        UiDesignEngine.IOS_27 -> 22.dp
        UiDesignEngine.ANDROID_EXPRESSIVE -> 16.dp
    }}
    val cardBorder: BorderStroke? = when (selectedEngine) {{
        UiDesignEngine.IOS_27 -> BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
        UiDesignEngine.ONE_UI_9 -> BorderStroke(1.dp, Color(0xFF00E5FF).copy(alpha = 0.18f))
        UiDesignEngine.ANDROID_EXPRESSIVE -> null
    }}
    val surfaceBg = when (selectedEngine) {{
        UiDesignEngine.IOS_27 -> Color(0xFF121826).copy(alpha = 0.82f)
        UiDesignEngine.ONE_UI_9 -> Color(0xFF10151E)
        UiDesignEngine.ANDROID_EXPRESSIVE -> Color(0xFF161B22)
    }}
    val animatedProgress by animateFloatAsState(targetValue = telemetry.goalProgress, label = "goal")

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090D14))
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp)
    ) {{
        if (selectedEngine == UiDesignEngine.ONE_UI_9) {{
            item {{
                Column(modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) {{
                    Text("Centro de Mando", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("v0.4.0 (Build 40) • ${{selectedEngine.displayName}}", color = Color(0xFF00E5FF), fontSize = 13.sp)
                }}
            }}
        }}

        item {{
            if (!allPermissionsGranted) {{
                Surface(
                    shape = RoundedCornerShape(cardCorner),
                    color = Color(0xFF2B1810),
                    border = BorderStroke(1.dp, Color(0xFFFF6D00))
                ) {{
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {{
                        Column(modifier = Modifier.weight(1f)) {{
                            Text("Permisos incompletos", color = Color(0xFFFFAB40), fontWeight = FontWeight.Bold)
                            Text("Activa accesibilidad y burbuja para operar.", color = Color.White.copy(0.8f), fontSize = 12.sp)
                        }}
                        Button(
                            onClick = onRequestMissingPermissions,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF6D00))
                        ) {{
                            Text("Activar", color = Color.Black, fontWeight = FontWeight.Bold)
                        }}
                    }}
                }}
            }} else {{
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {{
                    Row(verticalAlignment = Alignment.CenterVertically) {{
                        Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF00E676)))
                        Spacer(Modifier.width(8.dp))
                        Text("Sensores y Accesibilidad Activos", color = Color(0xFF00E676), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }}
                    Text(
                        text = if (isProUnlocked) "PRO VITALICIO" else "MODO BASE",
                        color = if (isProUnlocked) Color(0xFFFFD740) else Color(0xFF90A4AE),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }}
            }}
        }}

        item {{
            Surface(shape = RoundedCornerShape(cardCorner), color = surfaceBg, border = cardBorder) {{
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF0F2027), Color(0xFF162436))))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {{
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {{
                        Column {{
                            Text("GANANCIA NETA REAL HOY", color = Color(0xFF90CAF9), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text(String.format("$%.2f", telemetry.trueNetProfit), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                String.format("Bruto: $%.2f • Gas est.: -$%.2f", telemetry.grossEarnings, telemetry.estimatedFuelExpense),
                                color = Color.White.copy(0.68f),
                                fontSize = 12.sp
                            )
                        }}
                        Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF00E676).copy(alpha = 0.16f)) {{
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalAlignment = Alignment.End) {{
                                Text("RITMO REAL", color = Color(0xFF00E676), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                Text(String.format("$%.2f/hr", telemetry.realHourlyRate), color = Color(0xFF00E676), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }}
                        }}
                    }}

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {{
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {{
                            Text("Meta diaria: $${{telemetry.dailyGoal.toInt()}}", color = Color.White.copy(0.8f), fontSize = 12.sp)
                            Text("${{CommandCenterEngine.formatPercent(telemetry.goalProgress)}}%", color = Color(0xFF00E5FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }}
                        LinearProgressIndicator(
                            progress = {{ animatedProgress }},
                            modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape),
                            color = Color(0xFF00E5FF),
                            trackColor = Color.White.copy(0.12f)
                        )
                    }}

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {{
                        MiniMetricPill("Millas Hoy", String.format("%.1f mi", telemetry.totalMiles), Color.White)
                        MiniMetricPill("Ahorro IRS", String.format("$%.2f", telemetry.irsTaxDeductionSaved), Color(0xFFFFD740))
                        MiniMetricPill("Promedio", String.format("$%.2f/mi", telemetry.dollarsPerMile), Color(0xFF00E5FF))
                    }}
                }}
            }}
        }}

        item {{
            Surface(shape = RoundedCornerShape(cardCorner), color = surfaceBg, border = cardBorder) {{
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {{
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {{
                        Row(verticalAlignment = Alignment.CenterVertically) {{
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFF00E5FF))
                            Spacer(Modifier.width(10.dp))
                            Column {{
                                Text("Piloto Automático Inteligente", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(if (isAutoPilotActive) "Analizando ofertas en tiempo real" else "En pausa (solo monitoreo)", color = Color.White.copy(0.65f), fontSize = 12.sp)
                            }}
                        }}
                        Switch(checked = isAutoPilotActive, onCheckedChange = onToggleAutoPilot)
                    }}

                    HorizontalDivider(color = Color.White.copy(0.08f))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {{
                        Row(verticalAlignment = Alignment.CenterVertically) {{
                            Icon(Icons.Rounded.Explore, contentDescription = null, tint = Color(0xFFFFAB40))
                            Spacer(Modifier.width(10.dp))
                            Column {{
                                Text("Modo Boomerang (Volver a Base)", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text("Prioriza pedidos rumbo a casa al cerrar turno", color = Color.White.copy(0.65f), fontSize = 12.sp)
                            }}
                        }}
                        Switch(checked = boomerangModeActive, onCheckedChange = onToggleBoomerang)
                    }}

                    Button(
                        onClick = onToggleBubble,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isBubbleVisible) Color(0xFF1E293B) else Color(0xFF00E5FF)
                        )
                    ) {{
                        Icon(
                            imageVector = if (isBubbleVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Radar,
                            contentDescription = null,
                            tint = if (isBubbleVisible) Color.White else Color.Black
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isBubbleVisible) "Ocultar Burbuja Flotante" else "Lanzar Burbuja Flotante HUD",
                            color = if (isBubbleVisible) Color.White else Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }}
                }}
            }}
        }}

        item {{
            AnimatedVisibility(visible = nearbyGateCode != null) {{
                nearbyGateCode?.let {{ gate ->
                    Surface(
                        shape = RoundedCornerShape(cardCorner),
                        color = Color(0xFF132A1E),
                        border = BorderStroke(1.dp, Color(0xFF00E676))
                    ) {{
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {{
                            Column(modifier = Modifier.weight(1f)) {{
                                Text("PORTÓN DETECTADO A ${{gate.distanceMeters}}m", color = Color(0xFF00E676), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(gate.complexName, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("Código: ${{gate.code}} • ${{gate.notes}}", color = Color.White.copy(0.8f), fontSize = 13.sp)
                            }}
                            Button(
                                onClick = {{
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("GateCode", gate.code))
                                    Toast.makeText(context, "Código ${{gate.code}} copiado", Toast.LENGTH_SHORT).show()
                                }},
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                            ) {{
                                Text("Copiar", color = Color.Black, fontWeight = FontWeight.Bold)
                            }}
                        }}
                    }}
                }}
            }}
        }}

        item {{
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {{
                Text("Módulos Operativos", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {{
                    ModuleQuickTile("Filtros & Radar", "$/mi, $/hr y Stacks", Icons.Rounded.Tune, Color(0xFF00E5FF), cardCorner, Modifier.weight(1f)) {{ onOpenTab("Filtros y AR") }}
                    ModuleQuickTile("Inteligencia Tiendas", "Tiempos y rentabilidad", Icons.Rounded.Storefront, Color(0xFFFFD740), cardCorner, Modifier.weight(1f)) {{ onOpenTab("Diario") }}
                }}
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {{
                    ModuleQuickTile("Bóveda Portones", "Códigos GPS 1-toque", Icons.Rounded.LockOpen, Color(0xFF00E676), cardCorner, Modifier.weight(1f)) {{ onOpenTab("Portones") }}
                    ModuleQuickTile("Soporte & Licencia", "WhatsApp +1 682 683 1558", Icons.Rounded.SupportAgent, Color(0xFFE040FB), cardCorner, Modifier.weight(1f)) {{ onOpenTab("Contacto") }}
                }}
            }}
        }}

        item {{
            Surface(shape = RoundedCornerShape(cardCorner), color = surfaceBg, border = cardBorder) {{
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {{
                    Text("Motor Visual Activo", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    UiDesignEngine.entries.forEach {{ engine ->
                        val active = engine == selectedEngine
                        Surface(
                            modifier = Modifier.fillMaxWidth().clickable {{ onSelectEngine(engine) }},
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) Color(0xFF00E5FF).copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f),
                            border = if (active) BorderStroke(1.dp, Color(0xFF00E5FF)) else null
                        ) {{
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {{
                                Column(modifier = Modifier.weight(1f)) {{
                                    Text(engine.displayName, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(engine.subtitle, color = Color.White.copy(0.65f), fontSize = 11.sp)
                                }}
                                RadioButton(selected = active, onClick = {{ onSelectEngine(engine) }})
                            }}
                        }}
                    }}
                }}
            }}
        }}
    }}
}}

@Composable
private fun MiniMetricPill(label: String, value: String, valueColor: Color) {{
    Column {{
        Text(label, color = Color.White.copy(0.6f), fontSize = 11.sp)
        Text(value, color = valueColor, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }}
}}

@Composable
private fun ModuleQuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    corner: Dp,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {{
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(corner),
        color = Color(0xFF121822),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f))
    ) {{
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {{
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(subtitle, color = Color.White.copy(0.65f), fontSize = 11.sp)
        }}
    }}
}}

@Composable
fun ContactAndMonetizationScreen(
    deviceId: String = Settings.Secure.getString(LocalContext.current.contentResolver, Settings.Secure.ANDROID_ID) ?: "DEVICE",
    isProUnlocked: Boolean = false,
    cashTag: String = "\\$elgoldomarquez",
    onActivateLicenseKey: (String) -> Boolean = {{ it.isNotBlank() }}
) {{
    val context = LocalContext.current
    var senderName by remember {{ mutableStateOf("") }}
    val category = "Solicitar Licencia Pro (Cash App)"
    var messageBody by remember {{ mutableStateOf("") }}
    var licenseInput by remember {{ mutableStateOf("") }}
    val cleanTag = cashTag.removePrefix("$")

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color(0xFF090D14)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {{
        item {{
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF121824),
                border = BorderStroke(1.dp, Color(0xFF00E5FF).copy(0.3f))
            ) {{
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {{
                    Text("Creador & Soporte Oficial", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Josue Andrade • DashPilotAuto", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text("WhatsApp Directo: +1 682 683 1558", color = Color(0xFF00E676), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {{
                        Button(
                            onClick = {{
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558"))
                                context.startActivity(intent)
                            }},
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E676))
                        ) {{
                            Text("Abrir WhatsApp", color = Color.Black, fontWeight = FontWeight.Bold)
                        }}
                        OutlinedButton(onClick = {{
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("WhatsApp", "+1 682 683 1558"))
                            Toast.makeText(context, "Número copiado", Toast.LENGTH_SHORT).show()
                        }}) {{
                            Text("Copiar Número", color = Color.White)
                        }}
                    }}
                }}
            }}
        }}

        item {{
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF141D18),
                border = BorderStroke(1.dp, Color(0xFFFFD740).copy(0.45f))
            ) {{
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {{
                    Text(
                        text = if (isProUnlocked) "LICENCIA PRO ACTIVA EN ESTE EQUIPO" else "DESBLOQUEO PRO VITALICIO (PAGO ÚNICO)",
                        color = Color(0xFFFFD740),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "Desbloquea Auto-Aceptar/Rechazar completo, Modo Boomerang y motores One UI 9.0 / iOS 27 con un solo pago por Cash App ($$cleanTag).",
                        color = Color.White.copy(0.85f),
                        fontSize = 13.sp
                    )
                    Text("ID Único de tu Equipo: $deviceId", color = Color(0xFF00E5FF), fontSize = 12.sp, fontWeight = FontWeight.Bold)

                    OutlinedTextField(
                        value = licenseInput,
                        onValueChange = {{ licenseInput = it }},
                        label = {{ Text("Ingresa tu Clave de Activación") }},
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {{
                        Button(
                            onClick = {{
                                val ok = onActivateLicenseKey(licenseInput.trim())
                                Toast.makeText(
                                    context,
                                    if (ok) "Licencia Pro Activada" else "Clave inválida para este ID",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }},
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD740))
                        ) {{
                            Text("Activar Clave", color = Color.Black, fontWeight = FontWeight.Bold)
                        }}
                        OutlinedButton(onClick = {{
                            val url = CommandCenterEngine.buildWhatsAppContactUrl(
                                senderName = senderName,
                                category = "Comprobante Pago Único Cash App",
                                messageBody = "Acabo de realizar mi pago único por Cash App ($$cleanTag). Solicito mi clave para el ID $deviceId.",
                                deviceId = deviceId
                            )
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }}) {{
                            Text("Enviar Comprobante", color = Color(0xFF00E676))
                        }}
                    }}
                }}
            }}
        }}

        item {{
            Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF121824)) {{
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {{
                    Text("Bandeja Directa a WhatsApp", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    OutlinedTextField(
                        value = senderName,
                        onValueChange = {{ senderName = it }},
                        label = {{ Text("Tu Nombre") }},
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = messageBody,
                        onValueChange = {{ messageBody = it }},
                        label = {{ Text("Escribe tu mensaje, reporte o consulta") }},
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 3
                    )
                    Button(
                        onClick = {{
                            val url = CommandCenterEngine.buildWhatsAppContactUrl(
                                senderName = senderName,
                                category = category,
                                messageBody = messageBody,
                                deviceId = deviceId
                            )
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }},
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF))
                    ) {{
                        Text("Enviar Directo al WhatsApp (+1 682 683 1558)", color = Color.Black, fontWeight = FontWeight.Bold)
                    }}
                }}
            }}
        }}
    }}
}}
"""

(root / "domain/intelligence/CommandCenterEngine.kt").write_text(engine_code, encoding="utf-8")
(root / "ui/command/CommandCenterHomeScreen.kt").write_text(ui_code, encoding="utf-8")
print("Archivos escritos en com.dashpilotauto.app correctamente.")
PY

echo "[1/4] Compilando APK v0.4.0..."
chmod +x ./gradlew
./gradlew assembleDebug --no-daemon

APK_PATH=$(find app/build/outputs/apk -name "*.apk" | head -n 1)
if [ -z "$APK_PATH" ] || [ ! -s "$APK_PATH" ]; then
    echo "ERROR: No se encontro un APK valido tras la compilacion."
    exit 1
fi

mkdir -p release_out
cp "$APK_PATH" "release_out/DashPilotAuto-v0.4.0.apk"

cat <<'EOFJSON' > version.json
{
  "versionCode": 40,
  "versionName": "0.4.0",
  "apkUrl": "https://github.com/elgoldomarquez/DashPilotAuto/releases/download/v0.4.0/DashPilotAuto-v0.4.0.apk",
  "changelog": "v0.4.0 Command Center: Inicio limpio sin botones redundantes, Ganancia Neta Real, Deduccion Fiscal IRS, Modo Boomerang, Boveda de Portones GPS, Contacto WhatsApp directo y Licencia Pro."
}
EOFJSON
cp version.json release_out/version.json

echo "[2/4] APK generado en: release_out/DashPilotAuto-v0.4.0.apk"

echo "[3/4] Subiendo cambios a Git..."
if [ -d ".git" ]; then
    git add -A
    git commit -m "Release v0.4.0 Command Center: paquete com.dashpilotauto.app sincronizado" || echo "Sin cambios nuevos para commit."
    CURRENT_BRANCH=$(git rev-parse --abbrev-ref HEAD)
    git push origin "$CURRENT_BRANCH" || echo "Aviso: revisa credenciales de git push si aplica."
fi

echo "[4/4] Subiendo APK y version.json al Release v0.4.0 en GitHub..."
if command -v gh >/dev/null 2>&1; then
    if ! gh auth status >/dev/null 2>&1; then
        gh auth login
    fi
    if gh release view "v0.4.0" >/dev/null 2>&1; then
        gh release upload "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" --clobber
    else
        gh release create "v0.4.0" "release_out/DashPilotAuto-v0.4.0.apk" "release_out/version.json" \
            --title "DashPilotAuto v0.4.0 - Command Center" \
            --notes "Actualizacion mayor v0.4.0: Inicio limpio sin botones redundantes, Ganancia Neta Real, Deduccion Fiscal IRS, Modo Boomerang, Boveda de Portones GPS, pestaña Contacto WhatsApp (+1 682 683 1558) y desbloqueo Pro."
    fi
    echo "Release v0.4.0 subido exitosamente a GitHub."
else
    echo "Aviso: gh CLI no instalado. APK listo en release_out/DashPilotAuto-v0.4.0.apk"
fi

echo "=================================================================="
echo " PROCESO COMPLETADO - DASHPILOTAUTO v0.4.0"
echo "=================================================================="
