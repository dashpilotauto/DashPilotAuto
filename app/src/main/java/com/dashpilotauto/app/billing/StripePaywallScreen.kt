package com.dashpilotauto.app.billing

import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.layout.fillMaxSize


import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StripePaywallScreen(scrollable: Boolean = true) {
    val context = LocalContext.current
    val ui by LicenseManager.state.collectAsState()
    val allPlans by LicenseManager.plans.collectAsState()
    val checkoutUrl by LicenseManager.inAppCheckoutUrl.collectAsState()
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
    var selectedTier by remember { mutableStateOf(LicenseTier.PRO) }

    LaunchedEffect(Unit) {
        LicenseManager.initAndSync(context)
    }

    val plans = remember(selectedTier, allPlans) { allPlans.filter { it.tier == selectedTier } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF060B16))
            .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Encabezado de estado de licencia
        Surface(
            color = Color(0xFF0D1528),
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(
                1.2.dp,
                if (ui.isUnlocked) Color(0xFF22C55E) else Color(0xFF38BDF8)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (ui.isOwner) "👑 Licencia Dueño / Pruebas" else "💳 DashPilotAuto PRO",
                    color = Color.White,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
                Text(
                    text = if (ui.isUnlocked) "Estado: ACTIVO (${ui.activeTier.displayName})" else "Estado: BLOQUEADO — Selecciona un plan",
                    color = if (ui.isUnlocked) Color(0xFF4ADE80) else Color(0xFFFBBF24),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    text = "ID Dispositivo: ${ui.deviceId}",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.5.sp
                )
            }
        }

        // Tarjeta de 3 días gratis (1 sola vez por dispositivo)
        if (!ui.isOwner) {
            Surface(
                color = Color(0xFF0F2922),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF10B981)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "🎁 Prueba gratuita de 3 días (72 horas)",
                        color = Color(0xFF34D399),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.5.sp
                    )
                    Text(
                        text = if (ui.trialAlreadyUsed)
                            "Esta prueba gratuita ya fue utilizada en este dispositivo."
                        else
                            "Prueba todas las funciones PRO gratis por 3 días. Solo 1 vez por dispositivo.",
                        color = Color(0xFFD1FAE5),
                        fontSize = 12.sp
                    )
                    if (!ui.trialAlreadyUsed && !ui.isUnlocked) {
                        Button(
                            enabled = !ui.isLoading,
                            onClick = { LicenseManager.activateThreeDayTrial(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(44.dp)
                        ) {
                            Text("Activar 3 días gratis ahora", color = Color.Black, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }
        }

        // Selector de nivel (Básico / PRO / Élite)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(LicenseTier.BASIC, LicenseTier.PRO, LicenseTier.ELITE).forEach { tier ->
                val isSelected = selectedTier == tier
                Surface(
                    color = if (isSelected) Color(0xFF0284C7) else Color(0xFF111B30),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isSelected) Color(0xFF38BDF8) else Color(0xFF1E293B)),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedTier = tier }
                ) {
                    Text(
                        text = tier.displayName,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                    )
                }
            }
        }

        // Lista de beneficios del nivel seleccionado
        Surface(
            color = Color(0xFF0D1528),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(selectedTier.subtitle, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                selectedTier.features.forEach { feat ->
                    Text("• $feat", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                }
            }
        }

        // Opciones de duración: Hora, Día, Semanal, Mensual, Anual
        plans.forEach { plan ->
            Surface(
                color = Color(0xFF111B30),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color(0xFF1E293B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !ui.isLoading) {
                        LicenseManager.startStripeCheckout(context, plan)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(plan.displayLabel, color = Color.White, fontWeight = FontWeight.Black, fontSize = 15.sp)
                        if (plan.badge.isNotBlank()) {
                            Text(plan.badge, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                        }
                    }
                    Surface(
                        color = Color(0xFF0284C7),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "${plan.priceUsd}  →",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.5.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        if (ui.statusMessage.isNotBlank()) {
            Text(ui.statusMessage, color = Color(0xFF7DD3FC), fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
        }
        if (ui.errorMessage.isNotBlank()) {
            Text(ui.errorMessage, color = Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        }

        // Botón para restaurar compra tras reinstalar o después de pagar
        Button(
            enabled = !ui.isLoading,
            onClick = { LicenseManager.refreshFromServer(context) },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(46.dp)
        ) {
            Text("🔄 Ya pagué / Restaurar licencia", color = Color.White, fontWeight = FontWeight.Bold)
        }

        Text(
            text = "Pagos procesados de forma segura por Stripe (Tarjeta, Google Pay, Cash App Pay, Amazon Pay y Link). La licencia queda vinculada a este dispositivo.",
            color = Color(0xFF64748B),
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}


@Composable
private fun InAppStripeWebView(url: String, onClose: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0B1020))) {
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
