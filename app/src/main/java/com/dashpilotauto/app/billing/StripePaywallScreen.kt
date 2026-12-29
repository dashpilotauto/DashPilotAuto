package com.dashpilotauto.app.billing

import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
fun StripePaywallScreen(scrollable: Boolean = true) {
    val context = LocalContext.current
    val ui by LicenseManager.state.collectAsState()
    val auth by AuthManager.state.collectAsState()
    val allPlans by LicenseManager.plans.collectAsState()
    val checkoutUrl by LicenseManager.inAppCheckoutUrl.collectAsState()
    val appliedCoupon by LicenseManager.appliedCouponCode.collectAsState()
    val discountPct by LicenseManager.appliedDiscountPercent.collectAsState()
    val appliedCouponLabel by LicenseManager.appliedCouponLabel.collectAsState()
    val retentionOffer by AuthManager.retentionOffer.collectAsState()
    var retentionBusy by remember { mutableStateOf(false) }
    val myPayments by LicenseManager.paymentHistory.collectAsState()
    var couponInput by remember { mutableStateOf("") }
    var couponMsg by remember { mutableStateOf("") }
    var couponErr by remember { mutableStateOf(false) }

    var selectedTier by remember { mutableStateOf(LicenseTier.PRO) }

    LaunchedEffect(Unit) {
        // DashPilotScreen and AuthManager already initialize/refresh the license.
        LicenseManager.fetchMyPayments(context)
    }

    if (!checkoutUrl.isNullOrBlank()) {
        InAppStripeWebView(
            url = checkoutUrl!!,
            onClose = {
                LicenseManager.clearInAppCheckoutUrl()
                LicenseManager.refreshFromServer(context)
            }
        )
        return
    }

    val plans = remember(selectedTier, allPlans) {
        allPlans.filter { it.tier == selectedTier }
    }

    val pulse = rememberInfiniteTransition(label = "paywallPulse")
    val iconScale by pulse.animateFloat(
        initialValue = 0.95f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val bgBrush = Brush.verticalGradient(
        listOf(Color(0xFF060B17), Color(0xFF0C1528), Color(0xFF060A14))
    )
    val accent = Color(0xFF22C55E)
    val cyan = Color(0xFF38BDF8)
    val amber = Color(0xFFF59E0B)

    val features = when (selectedTier) {
        LicenseTier.BASIC -> listOf(
            "Burbuja flotante HUD inteligente en tiempo real",
            "Cálculo automático de $/milla y $/hora",
            "Historial y estadísticas de jornada"
        )
        LicenseTier.PRO -> listOf(
            "Todo lo incluido en Básico HUD",
            "Autoclick inteligente (Aceptar / Rechazar)",
            "Mensajes automáticos y cuenta regresiva",
            "Auto-pausa estratégica y modo stack"
        )
        LicenseTier.ELITE -> listOf(
            "Todo lo incluido en PRO Autoclick",
            "Prioridad en Ranked Global y doble XP",
            "Soporte VIP directo y funciones experimentales"
        )
        else -> emptyList()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (scrollable) {
        com.dashpilotauto.app.ui.ProScreenTopBanner(
            badge = "MEMBRESÍAS Y PAGOS SEGUROS",
            title = "Activa tu Plan DashPilotAuto PRO",
            subtitle = "Pago directo con Stripe · Activación automática al instante · Planes sincronizados",
            accent = Color(0xFF22C55E)
        )
        Spacer(Modifier.height(10.dp))

                    Modifier
                        .fillMaxSize()
                        .background(bgBrush)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                } else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        val activeRetention = retentionOffer?.takeIf {
            it.code.isNotBlank() && it.expiresAtMs > System.currentTimeMillis()
        }
        if (activeRetention != null) {
            val remHours = ((activeRetention.expiresAtMs - System.currentTimeMillis()).coerceAtLeast(60_000L) / 3_600_000L).coerceAtLeast(1L)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(listOf(Color(0xFF2B1C06), Color(0xFF1A1228))),
                        RoundedCornerShape(18.dp)
                    )
                    .border(1.5.dp, amber.copy(alpha = 0.85f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "OFERTA EXCLUSIVA • ${activeRetention.rewardLabel}",
                    color = amber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    activeRetention.title.ifBlank { "Beneficio especial para tu cuenta" },
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                if (activeRetention.message.isNotBlank()) {
                    Text(activeRetention.message, color = Color(0xFFE2E8F0), fontSize = 12.sp)
                }
                Text(
                    "Código: ${activeRetention.code} • Expira en ${remHours}h",
                    color = Color(0xFFFDE68A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Button(
                    enabled = !retentionBusy,
                    onClick = {
                        retentionBusy = true
                        if (activeRetention.rewardType == "time") {
                            LicenseManager.redeemTimeCoupon(context, activeRetention.code) { ok, msg ->
                                retentionBusy = false
                                couponErr = !ok
                                couponMsg = msg
                            }
                        } else {
                            couponInput = activeRetention.code
                            LicenseManager.validateCoupon(activeRetention.code) { ok, msg ->
                                retentionBusy = false
                                couponErr = !ok
                                couponMsg = msg
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = amber),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        if (retentionBusy) "Aplicando..."
                        else if (activeRetention.rewardType == "time") "Canjear ${activeRetention.rewardLabel} ahora"
                        else "Aplicar ${activeRetention.rewardLabel} al pago",
                        color = Color(0xFF111827),
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }

        // Cabecera Premium de Estado
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(listOf(Color(0xFF111C33), Color(0xFF0D2338))),
                    RoundedCornerShape(20.dp)
                )
                .border(1.5.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .scale(iconScale)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (ui.isUnlocked) listOf(accent, cyan) else listOf(amber, Color(0xFFEF4444))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (ui.isUnlocked) Icons.Rounded.Verified else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color(0xFF04111F),
                    modifier = Modifier.size(30.dp)
                )
            }

            Text(
                text = "DashPilotAuto PRO",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold
            )

            Box(
                modifier = Modifier
                    .background(
                        if (ui.isUnlocked) accent.copy(alpha = 0.16f) else amber.copy(alpha = 0.16f),
                        RoundedCornerShape(999.dp)
                    )
                    .border(
                        1.dp,
                        if (ui.isUnlocked) accent else amber,
                        RoundedCornerShape(999.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (ui.isUnlocked) {
                        "PLAN ACTIVO • ${ui.activeTier.name}"
                    } else if (ui.trialAlreadyUsed) {
                        "MEMBRESÍA EXPIRADA • ELIGE UN PLAN"
                    } else {
                        "ACTIVA TU PRUEBA GRATIS O ELIGE UN PLAN"
                    },
                    color = if (ui.isUnlocked) accent else amber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Text(
                text = "ID: ${auth.displayId}  •  Dispositivo: ${ui.deviceId.take(10)}",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
        }

        // Mensajes de estado o error
        if (ui.errorMessage.isNotBlank()) {
            Text(ui.errorMessage, color = Color(0xFFF87171), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        if (ui.statusMessage.isNotBlank()) {
            Text(ui.statusMessage, color = accent, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
        if (ui.errorMessage.isNotBlank() && !ui.isUnlocked) {
            OutlinedButton(onClick = { LicenseManager.refreshFromServer(context) },
                enabled = !ui.isLoading, modifier = Modifier.fillMaxWidth()) { Text("Verificar licencia") }
        }
        // Tarjeta de 3 días gratis (solo si aún no la usó)
        if (!ui.trialAlreadyUsed && !ui.isUnlocked) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(listOf(Color(0xFF0B291E), Color(0xFF0F3526))),
                        RoundedCornerShape(18.dp)
                    )
                    .border(1.5.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CardGiftcard, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Prueba Gratuita de 3 Días (72h)",
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp
                    )
                }
                Text(
                    "Desbloquea todas las funciones PRO sin costo por 72 horas. Disponible 1 sola vez por dispositivo.",
                    color = Color(0xFFD1FAE5),
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                Button(
                    onClick = { LicenseManager.activateThreeDayTrial(context) },
                    enabled = !ui.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (ui.isLoading) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Activar 3 días gratis ahora", color = Color.Black, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    }
                }
            }
        }

        // Selector de Nivel (Básico / PRO / Élite)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                LicenseTier.BASIC to "Básico",
                LicenseTier.PRO to "PRO",
                LicenseTier.ELITE to "Élite"
            ).forEach { (tier, label) ->
                val selected = selectedTier == tier
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) cyan else Color.Transparent)
                        .clickable { selectedTier = tier }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) Color(0xFF04111F) else Color(0xFF94A3B8),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        // Beneficios del plan seleccionado
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(16.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = cyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Incluye en ${selectedTier.name}:",
                    color = cyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
            features.forEach { feat ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(feat, color = Color(0xFFE2E8F0), fontSize = 13.sp)
                }
            }
        }


        val flashOffer by LicenseManager.flashEvent.collectAsState()
        val abandonedOffer by LicenseManager.abandonedOffer.collectAsState()
        var useSubscription by remember { mutableStateOf(false) }
        var portalBusy by remember { mutableStateOf(false) }
        var portalMsg by remember { mutableStateOf("") }
        LaunchedEffect(Unit) { LicenseManager.fetchCommercialOffers218(context) }

        flashOffer?.let { fl ->
            val remH = ((fl.endsAtMs - System.currentTimeMillis()).coerceAtLeast(3_600_000L) / 3_600_000L)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0xFF3B0764), Color(0xFF1E1B4B))), RoundedCornerShape(16.dp))
                    .border(1.5.dp, Color(0xFFC084FC), RoundedCornerShape(16.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("⚡ ${fl.badge} • ${fl.title}", color = Color(0xFFE9D5FF), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                Text(
                    "Beneficio activo: ${if (fl.discountPercent > 0) "-${fl.discountPercent}% en planes · " else ""}XP x${fl.xpMultiplier}${if (fl.diamondsBonus > 0) " · +${fl.diamondsBonus} 💎" else ""} (quedan ${remH}h)",
                    color = Color.White,
                    fontSize = 11.sp
                )
            }
        }

        abandonedOffer?.let { ab ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1F1607), RoundedCornerShape(14.dp))
                    .border(1.dp, amber.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("${ab.title} (${ab.amountUsd})", color = amber, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(ab.message, color = Color(0xFFE2E8F0), fontSize = 11.sp)
            }
        }

        // Selector Pago Único vs Suscripción Automática (Semanal/Mensual)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(false to "Pago único", true to "Suscripción auto (Sem/Mes)").forEach { (isSub, lbl) ->
                val sel = useSubscription == isSub
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) cyan else Color.Transparent)
                        .clickable { useSubscription = isSub }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(lbl, color = if (sel) Color(0xFF04111F) else Color(0xFF94A3B8), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                }
            }
        }

        // Caja de Cupón de Descuento
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(16.dp))
                .border(1.dp, if (appliedCoupon.isNotBlank()) accent else Color(0xFF1E293B), RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = couponInput,
                    onValueChange = { couponInput = it.uppercase().replace(" ", "") },
                    label = { Text("Cupón de descuento", fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        LicenseManager.validateCoupon(couponInput) { ok, msg ->
                            couponErr = !ok
                            couponMsg = msg
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cyan),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Aplicar", color = Color(0xFF04111F), fontWeight = FontWeight.Bold)
                }
            }
            if (appliedCoupon.isNotBlank()) {
                val activeLbl = appliedCouponLabel.ifBlank { if (discountPct > 0) "-$discountPct%" else "descuento" }
                Text("Cupón $appliedCoupon activo ($activeLbl) aplicado al pagar.", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            } else if (couponMsg.isNotBlank()) {
                Text(couponMsg, color = if (couponErr) Color(0xFFF87171) else accent, fontSize = 12.sp)
            }
        }

        // Lista de Planes y Precios Dinámicos
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            plans.forEach { plan ->
                val isFeatured = plan.badge.isNotBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isFeatured) Color(0xFF13223D) else Color(0xFF0F172A))
                        .border(
                            width = if (isFeatured) 1.5.dp else 1.dp,
                            color = if (isFeatured) cyan else Color(0xFF1E293B),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(enabled = !ui.isLoading) {
                            val canRecur = plan.planId.endsWith("_weekly") || plan.planId.endsWith("_monthly")
                            LicenseManager.startStripeCheckout(context, plan, if (useSubscription && canRecur) "subscription" else "payment")
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = (if (plan.icon.isNotBlank()) "${plan.icon} " else "") + plan.displayLabel,
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 16.sp
                        )
                        if (plan.badge.isNotBlank()) {
                            Text(
                                text = plan.badge,
                                color = cyan,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .background(Brush.horizontalGradient(listOf(cyan, accent)), RoundedCornerShape(12.dp))
                            .padding(horizontal = 16.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = "${plan.priceUsd} →",
                            color = Color(0xFF04111F),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                }
            }
        }

        OutlinedButton(
            enabled = !portalBusy,
            onClick = {
                portalBusy = true
                portalMsg = ""
                LicenseManager.openStripeCustomerPortal(context) { _, msg ->
                    portalBusy = false
                    portalMsg = msg
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (portalBusy) "Abriendo Portal Stripe..." else "Administrar suscripción y facturas (Stripe Portal)",
                color = cyan,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
        }
        if (portalMsg.isNotBlank()) {
            Text(portalMsg, color = Color(0xFFCBD5E1), fontSize = 11.sp)
        }




        if (myPayments.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), RoundedCornerShape(16.dp))
                    .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Mis Pagos Recientes", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                myPayments.take(5).forEach { pay ->
                    val dateStr = java.text.SimpleDateFormat("dd/MM/yy HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(pay.createdAtMs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${pay.tier.uppercase()} • ${pay.durationHours}h", color = Color(0xFFE2E8F0), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(dateStr, color = Color(0xFF94A3B8), fontSize = 11.sp)
                        }
                        Text(
                            String.format(java.util.Locale.US, "$%.2f", pay.amountCents / 100.0),
                            color = accent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        // Acciones inferiores: Verificar pago, WhatsApp y Cerrar sesión
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { LicenseManager.refreshFromServer(context) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = cyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Verificar pago", color = cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { AuthManager.logout(context) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Logout, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Cerrar sesión", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        OutlinedButton(
            onClick = {
                val msg = Uri.encode("Hola, necesito ayuda con mi membresía o pago en DashPilotAuto PRO (ID: ${auth.displayId}).")
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558?text=$msg")))
            },
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = Color(0xFF25D366), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("¿Dudas con el pago? Ayuda WhatsApp", color = Color(0xFF25D366), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@Composable
private fun InAppStripeWebView(url: String, onClose: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1020))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF111827))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Pago seguro Stripe", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            OutlinedButton(onClick = onClose) {
                Text("Cerrar / Verificar", color = Color(0xFF38BDF8), fontSize = 12.sp)
            }
        }
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val target = request?.url?.toString().orEmpty()
                            if (target.contains("pago-exitoso") || target.contains("pago-cancelado")) {
                                onClose()
                                return true
                            }
                            return false
                        }
                    }
                    loadUrl(url)
                }
            }
        )
    }
}
