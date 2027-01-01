package com.dashpilotauto.app.billing

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppThemeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WalletHubScreen(
    theme: AppThemeStyle,
    onOpenPayments: () -> Unit = {},
    onOpenRanked: () -> Unit = {}
) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val ui by WalletManager220.state.collectAsState()

    var subTab by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf("") }
    var feedbackErr by remember { mutableStateOf(false) }

    // Recarga, Regalos y PIN
    var selectedTopupCents by remember { mutableIntStateOf(2500) }
    var customUsdInput by remember { mutableStateOf("") }
    var giftCodeInput by remember { mutableStateOf("") }
    var currentPinInput by remember { mutableStateOf("") }
    var newPinInput by remember { mutableStateOf("") }

    // Tienda
    var storeFilter by remember { mutableStateOf("all") }

    // P2P
    var recipientQuery by remember { mutableStateOf("") }
    var recipientPreview by remember { mutableStateOf<WalletRecipientPreview?>(null) }
    var p2pAsset by remember { mutableStateOf("dp_tokens") }
    var p2pAmountInput by remember { mutableStateOf("50") }
    var p2pPassId by remember { mutableIntStateOf(0) }
    var p2pNoteInput by remember { mutableStateOf("") }
    var p2pPinInput by remember { mutableStateOf("") }

    LaunchedEffect(auth.isLoggedIn) {
        WalletManager220.refreshAll(context)
    }
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner, auth.isLoggedIn) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, ev ->
            if (ev == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                WalletManager220.refreshAll(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val cyan = Color(0xFF38BDF8)
    val emerald = Color(0xFF22C55E)
    val amber = Color(0xFFF59E0B)
    val purple = Color(0xFFA855F7)
    val coral = Color(0xFFF87171)

    val acct = ui.account
    val pol = ui.policy
    val storedPasses = remember(ui.passes) { ui.passes.filter { it.status == "stored" } }
    val activatedPasses = remember(ui.passes) { ui.passes.filter { it.status != "stored" } }
    val vipDisc = WalletMath220.vipDiscountPct(acct.vipLevel)

    fun showResult(ok: Boolean, msg: String) {
        feedbackErr = !ok
        feedback = msg
        android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        // HERO MULTI-ACTIVO
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, if (acct.isFrozen) coral else cyan.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(listOf(Color(0xFF10192D), Color(0xFF1A102B), Color(0xFF0E1B22))),
                    RoundedCornerShape(20.dp)
                )
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("👛 DashPilot Wallet PRO", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
                        Text(
                            "VIP ${acct.vipLevel}" + (if (vipDisc > 0) " (-$vipDisc% en tienda)" else "") + " • Cashback ${pol.cashbackPct}%",
                            color = Color(0xFFFDE68A),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (ui.isLoading) {
                            CircularProgressIndicator(color = cyan, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        }
                        TextButton(
                            onClick = { WalletManager220.refreshAll(context) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("↻ Actualizar", color = cyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                if (acct.isFrozen) {
                    Text(
                        "⚠️ Tu billetera está congelada por administración. Contacta soporte.",
                        color = coral,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }

                // Grid 2x2 de balances
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WalletBalancePill("Saldo USD", WalletMath220.formatUsdCents(acct.usdCents), emerald, Modifier.weight(1f))
                    WalletBalancePill("Bono Promo", WalletMath220.formatUsdCents(acct.promoCents), cyan, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WalletBalancePill("DP Tokens", "${acct.dpTokens} 🪙", amber, Modifier.weight(1f))
                    WalletBalancePill("Diamantes", "${acct.diamonds} 💎", purple, Modifier.weight(1f))
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0A1220))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Bóveda: ${storedPasses.size} pases • DashPass PRO: ${if (acct.dashPassProUnlocked) "ACTIVO ✓" else "Disponible"}",
                        color = Color(0xFFE2E8F0),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onOpenRanked,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Text("Ver Pase →", color = amber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (!auth.isLoggedIn) {
            Surface(
                color = theme.cardSurface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, amber.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Inicia sesión para usar tu Wallet", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Puedes explorar la Tienda abajo, pero necesitas iniciar sesión en Mi Cuenta para recargar, guardar pases o enviar DP Tokens.", color = theme.textSecondary, fontSize = 12.sp)
                }
            }
        }

        if (feedback.isNotBlank()) {
            Surface(
                color = if (feedbackErr) Color(0xFF2B1114) else Color(0xFF0B291E),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (feedbackErr) coral else emerald),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    feedback,
                    color = if (feedbackErr) Color(0xFFFCA5A5) else Color(0xFF86EFAC),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }

        // SUB-PESTANAS WALLET
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0F172A), RoundedCornerShape(14.dp))
                .border(1.dp, Color(0xFF1E293B), RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Recargar", "Tienda", "Pases (${storedPasses.size})", "Enviar P2P").forEachIndexed { idx, label ->
                val sel = subTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) cyan else Color.Transparent)
                        .clickable { subTab = idx }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        color = if (sel) Color(0xFF04111F) else Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        when (subTab) {
            0 -> {
                // RECARGA STRIPE + GIFT DROP + PIN
                val customCents = ((customUsdInput.toDoubleOrNull() ?: 0.0) * 100.0).toInt()
                val effectiveTopupCents = if (customCents in 500..25000) customCents else selectedTopupCents
                val (promoPreview, tokPreview) = WalletMath220.computeTopupPreview(effectiveTopupCents, pol)

                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, emerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("💳 Agregar Dinero a tu Wallet (Stripe)", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Text(
                            "Recarga crédito cerrado y compra DashPass, Pases o Tienda en 1 toque. Bono actual: +${pol.topupBonusPct}% promo y +${pol.topupTokensPerUsd} DP Tokens por cada $1.",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val displayPacks = pol.topupPacks.ifEmpty {
                                pol.topupTiersCents.mapIndexed { idx, c -> WalletTopupPack(idx + 1, "", "💵", "", c) }
                            }
                            displayPacks.forEach { pk ->
                                val active = customUsdInput.isBlank() && selectedTopupCents == pk.amountCents
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (active) emerald else Color(0xFF0B1220))
                                        .border(1.dp, if (active) emerald else Color(0xFF334155), RoundedCornerShape(12.dp))
                                        .clickable {
                                            customUsdInput = ""
                                            selectedTopupCents = pk.amountCents
                                        }
                                        .padding(horizontal = 13.dp, vertical = 9.dp)
                                ) {
                                    Text(
                                        "${pk.icon} ${WalletMath220.formatUsdCents(pk.amountCents)}",
                                        color = if (active) Color(0xFF041D0B) else Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    if (pk.badge.isNotBlank()) {
                                        Text(
                                            pk.badge,
                                            color = if (active) Color(0xFF041D0B) else amber,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = customUsdInput,
                            onValueChange = { customUsdInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(6) },
                            label = { Text("O escribe otro monto ($5 – $250 USD)", fontSize = 11.sp) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            "Recibirás: ${WalletMath220.formatUsdCents(effectiveTopupCents)} saldo" +
                                (if (promoPreview > 0) " + ${WalletMath220.formatUsdCents(promoPreview)} bono" else "") +
                                (if (tokPreview > 0) " + $tokPreview DP Tokens" else ""),
                            color = emerald,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )

                        Button(
                            enabled = !busy && auth.isLoggedIn && !acct.isFrozen,
                            onClick = {
                                busy = true
                                WalletManager220.startTopupCheckout(context, effectiveTopupCents) { ok, msg ->
                                    busy = false
                                    showResult(ok, msg)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = emerald),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                if (busy) "Abriendo Stripe..." else "Recargar ${WalletMath220.formatUsdCents(effectiveTopupCents)} con Stripe",
                                color = Color(0xFF041D0B),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // CANJEAR GIFT DROP / GIFT PASS
                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, purple.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("🎁 Canjear Código de Regalo / Gift Drop", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = giftCodeInput,
                                onValueChange = { giftCodeInput = it.uppercase(Locale.US).replace(" ", "").take(22) },
                                label = { Text("Ej. GIFT-ABCD12", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = !busy && auth.isLoggedIn && giftCodeInput.length >= 3,
                                onClick = {
                                    busy = true
                                    WalletManager220.redeemGiftCode(context, giftCodeInput) { ok, msg ->
                                        busy = false
                                        if (ok) giftCodeInput = ""
                                        showResult(ok, msg)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = purple),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Canjear", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // PIN DE SEGURIDAD WALLET
                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, cyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (acct.hasPin) "🔐 PIN de Seguridad Wallet (Activo ✓)" else "🔐 Configurar PIN de Wallet (requerido para P2P)",
                            color = theme.textPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                        if (acct.hasPin) {
                            OutlinedTextField(
                                value = currentPinInput,
                                onValueChange = { currentPinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("PIN actual", fontSize = 11.sp) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newPinInput,
                                onValueChange = { newPinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                                label = { Text("Nuevo PIN (4–6 dígitos)", fontSize = 11.sp) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = !busy && auth.isLoggedIn && WalletMath220.isValidWalletPin(newPinInput),
                                onClick = {
                                    busy = true
                                    WalletManager220.setWalletPin(newPinInput, currentPinInput) { ok, msg ->
                                        busy = false
                                        if (ok) {
                                            currentPinInput = ""
                                            newPinInput = ""
                                        }
                                        showResult(ok, msg)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = cyan),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Guardar", color = Color(0xFF04111F), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            1 -> {
                // TIENDA DE DASHPASS, PASES, BUNDLES, TOKENS Y ESTILOS
                val cats = listOf(
                    "all" to "Todo",
                    "dashpass" to "DashPass",
                    "pass" to "Pases",
                    "bundle" to "Bundles",
                    "tokens" to "Tokens",
                    "style" to "Estilos"
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cats.forEach { (key, lbl) ->
                        val sel = storeFilter == key
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (sel) amber else Color(0xFF0F172A))
                                .border(1.dp, if (sel) amber else Color(0xFF334155), RoundedCornerShape(999.dp))
                                .clickable { storeFilter = key }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(lbl, color = if (sel) Color(0xFF111827) else Color(0xFFCBD5E1), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                val filtered = remember(ui.catalog, storeFilter) {
                    ui.catalog.filter { item ->
                        when (storeFilter) {
                            "all" -> true
                            "style" -> item.category in listOf("theme", "title_effect", "cosmetic")
                            else -> item.category == storeFilter
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    Text("No hay artículos en esta categoría.", color = theme.textSecondary, fontSize = 12.sp)
                } else {
                    filtered.forEach { item ->
                        val isCosmetic = item.category in listOf("theme", "title_effect", "cosmetic")
                        val owned = item.itemKey in ui.ownedKeys || (item.category == "dashpass" && acct.dashPassProUnlocked)
                        val equipped = (item.category == "theme" && acct.equippedTheme == item.itemKey) ||
                            (item.category == "title_effect" && acct.equippedTitleFx == item.itemKey)
                        val effUsd = WalletMath220.effectiveUsdPriceCents(item.priceUsdCents, acct.vipLevel)

                        Surface(
                            color = theme.cardSurface,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, if (owned) emerald.copy(alpha = 0.6f) else Color(0xFF263147)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Text(item.icon, fontSize = 22.sp)
                                        Spacer(Modifier.width(8.dp))
                                        Column {
                                            Text(item.title, color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                            Text(item.description, color = theme.textSecondary, fontSize = 11.sp)
                                        }
                                    }
                                    if (item.badge.isNotBlank()) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(amber.copy(alpha = 0.2f))
                                                .border(1.dp, amber.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Text(item.badge, color = amber, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }

                                if (owned && isCosmetic) {
                                    val equipKind = if (item.category == "title_effect") "title_effect" else "theme"
                                    Button(
                                        enabled = !busy && !equipped,
                                        onClick = {
                                            busy = true
                                            WalletManager220.equipStoreItem(equipKind, item.itemKey) { ok, msg ->
                                                // El tema recién equipado manda sobre la paleta elegida antes.
                                                if (ok && equipKind == "theme") com.dashpilotauto.app.ui.VisualDesignPrefs222.setLocalVipTheme(context, "")
                                                busy = false
                                                showResult(ok, msg)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = if (equipped) Color(0xFF0B291E) else cyan),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            if (equipped) "Equipado ✓" else "Equipar ahora",
                                            color = if (equipped) emerald else Color(0xFF04111F),
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp
                                        )
                                    }
                                } else if (owned && item.category == "dashpass") {
                                    Text("✓ Ya tienes DashPass PRO desbloqueado esta temporada.", color = emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (effUsd > 0) {
                                            val hasWalletFunds = (acct.usdCents + acct.promoCents) >= effUsd
                                            Button(
                                                enabled = !busy && auth.isLoggedIn && !acct.isFrozen,
                                                onClick = {
                                                    busy = true
                                                    if (hasWalletFunds) {
                                                        WalletManager220.buyStoreItem(context, item.itemKey, "usd") { ok, msg ->
                                                            busy = false
                                                            showResult(ok, msg)
                                                        }
                                                    } else {
                                                        WalletManager220.startDirectStoreCheckout(context, item.itemKey) { ok, msg ->
                                                            busy = false
                                                            showResult(ok, msg)
                                                        }
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = if (hasWalletFunds) emerald else cyan),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text(
                                                    (if (hasWalletFunds) "" else "💳 ") + WalletMath220.formatUsdCents(effUsd),
                                                    color = Color(0xFF04111F),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }
                                        if (item.priceTokens > 0) {
                                            Button(
                                                enabled = !busy && auth.isLoggedIn && !acct.isFrozen,
                                                onClick = {
                                                    busy = true
                                                    WalletManager220.buyStoreItem(context, item.itemKey, "tokens") { ok, msg ->
                                                        busy = false
                                                        showResult(ok, msg)
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = amber),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("${item.priceTokens} 🪙", color = Color(0xFF111827), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                            }
                                        }
                                        if (item.priceDiamonds > 0) {
                                            Button(
                                                enabled = !busy && auth.isLoggedIn && !acct.isFrozen,
                                                onClick = {
                                                    busy = true
                                                    WalletManager220.buyStoreItem(context, item.itemKey, "diamonds") { ok, msg ->
                                                        busy = false
                                                        showResult(ok, msg)
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = purple),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Text("${item.priceDiamonds} 💎", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // BOVEDA DE PASES CONSUMIBLES
                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, amber.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("⚡ Bóveda de Pases Activables (${storedPasses.size})", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Text(
                            "Tus pases guardados no consumen tiempo hasta que tocas 'Activar ahora'. También puedes regalarlos desde Enviar P2P.",
                            color = theme.textSecondary,
                            fontSize = 11.sp
                        )
                        if (storedPasses.isEmpty()) {
                            OutlinedButton(
                                onClick = { subTab = 1; storeFilter = "pass" },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Comprar pases 12h / 48h en la Tienda →", color = cyan, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        } else {
                            storedPasses.forEach { pass ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color(0xFF0B1220))
                                        .border(1.dp, amber.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(pass.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("+${pass.durationHours}h ${pass.tier.uppercase(Locale.US)} • Origen: ${pass.source}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                                    }
                                    Button(
                                        enabled = !busy,
                                        onClick = {
                                            busy = true
                                            WalletManager220.activatePass(context, pass.id) { ok, msg ->
                                                busy = false
                                                showResult(ok, msg)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = emerald),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Activar", color = Color(0xFF041D0B), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                if (activatedPasses.isNotEmpty()) {
                    Surface(
                        color = theme.cardSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0xFF1E293B)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Historial de Pases Activados", color = theme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                            activatedPasses.take(8).forEach { p ->
                                Text(
                                    "✓ ${p.title} (${p.durationHours}h) — ${if (p.activatedAtMs > 0) fmt.format(Date(p.activatedAtMs)) else p.status}",
                                    color = theme.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                // TRANSFERENCIAS P2P + HISTORIAL DE MOVIMIENTOS
                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, cyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text("🤝 Transferir a Otro Conductor (P2P)", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        if (!acct.hasPin) {
                            Text(
                                "Primero configura tu PIN de 4–6 dígitos en la pestaña 'Recargar' para autorizar envíos.",
                                color = amber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = recipientQuery,
                                onValueChange = { recipientQuery = it.trim() },
                                label = { Text("@usuario o DP-XXXX", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                enabled = !busy && auth.isLoggedIn && recipientQuery.length >= 2,
                                onClick = {
                                    busy = true
                                    WalletManager220.lookupRecipient(recipientQuery) { ok, prev, msg ->
                                        busy = false
                                        recipientPreview = prev
                                        showResult(ok, msg)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = cyan),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Buscar", color = Color(0xFF04111F), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                            }
                        }

                        recipientPreview?.let { rec ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0B2938))
                                    .border(1.dp, cyan, RoundedCornerShape(12.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        "${rec.username}" + (if (rec.isVerified) " ✓" else "") + " • ${rec.name}",
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                    Text("Rango ${rec.rankTier} • Nv.${rec.userLevel}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                                }
                                Text("Verificado", color = emerald, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Selector de activo a transferir
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val assetChoices = buildList {
                                add("dp_tokens" to "DP Tokens")
                                add("pass" to "Gift Pass")
                                if (pol.p2pUsdEnabled) add("usd_cents" to "Saldo USD")
                            }
                            assetChoices.forEach { (key, lbl) ->
                                val sel = p2pAsset == key
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) purple else Color(0xFF0B1220))
                                        .border(1.dp, if (sel) purple else Color(0xFF334155), RoundedCornerShape(10.dp))
                                        .clickable { p2pAsset = key }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(lbl, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (!pol.p2pUsdEnabled) {
                            Text(
                                "Envíos P2P activos para DP Tokens y Gift Passes (saldo USD configurable desde /admin).",
                                color = theme.textSecondary,
                                fontSize = 10.sp
                            )
                        }

                        if (p2pAsset == "pass") {
                            if (storedPasses.isEmpty()) {
                                Text("No tienes pases guardados en tu Bóveda para regalar.", color = amber, fontSize = 11.sp)
                            } else {
                                if (p2pPassId == 0 || storedPasses.none { it.id == p2pPassId }) {
                                    p2pPassId = storedPasses.first().id
                                }
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    storedPasses.forEach { p ->
                                        val sel = p2pPassId == p.id
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (sel) amber else Color(0xFF0B1220))
                                                .clickable { p2pPassId = p.id }
                                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                        ) {
                                            Text(p.title, color = if (sel) Color(0xFF111827) else Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = p2pAmountInput,
                                onValueChange = { p2pAmountInput = it.filter { ch -> ch.isDigit() || ch == '.' }.take(7) },
                                label = { Text(if (p2pAsset == "usd_cents") "Monto en USD (ej. 5.00)" else "Cantidad de DP Tokens (mín. 10)", fontSize = 11.sp) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = p2pNoteInput,
                            onValueChange = { p2pNoteInput = it.take(80) },
                            label = { Text("Mensaje corto (opcional)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = p2pPinInput,
                            onValueChange = { p2pPinInput = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("Tu PIN de Wallet", fontSize = 11.sp) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            enabled = !busy && auth.isLoggedIn && acct.hasPin && recipientPreview != null && WalletMath220.isValidWalletPin(p2pPinInput),
                            onClick = {
                                val target = recipientPreview ?: return@Button
                                val amountInt = when (p2pAsset) {
                                    "usd_cents" -> ((p2pAmountInput.toDoubleOrNull() ?: 0.0) * 100.0).toInt()
                                    "dp_tokens" -> p2pAmountInput.toIntOrNull() ?: 0
                                    else -> 1
                                }
                                busy = true
                                WalletManager220.transferAsset(
                                    context = context,
                                    toUsername = target.username,
                                    asset = p2pAsset,
                                    amount = amountInt,
                                    passId = if (p2pAsset == "pass") p2pPassId else 0,
                                    pin = p2pPinInput,
                                    note = p2pNoteInput
                                ) { ok, msg ->
                                    busy = false
                                    if (ok) {
                                        p2pPinInput = ""
                                        p2pNoteInput = ""
                                    }
                                    showResult(ok, msg)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = emerald),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (busy) "Enviando..." else "Confirmar Envío P2P", color = Color(0xFF041D0B), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                    }
                }

                // HISTORIAL INMUTABLE DE MOVIMIENTOS
                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("📒 Últimos Movimientos del Ledger", color = theme.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        if (ui.transactions.isEmpty()) {
                            Text("Aún no tienes movimientos registrados en tu Wallet.", color = theme.textSecondary, fontSize = 12.sp)
                        } else {
                            val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
                            ui.transactions.take(20).forEach { tx ->
                                val pos = tx.amount >= 0
                                val amountLabel = when (tx.asset) {
                                    "usd_cents", "promo_cents" -> (if (pos) "+" else "") + WalletMath220.formatUsdCents(tx.amount)
                                    "dp_tokens" -> "${if (pos) "+" else ""}${tx.amount} 🪙"
                                    "diamonds" -> "${if (pos) "+" else ""}${tx.amount} 💎"
                                    "pro_hours" -> "+${tx.amount}h PRO"
                                    else -> "${if (pos) "+" else ""}${tx.amount} ${tx.asset}"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0B1220))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(tx.note.ifBlank { tx.kind }, color = Color(0xFFE2E8F0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(fmt.format(Date(tx.createdAtMs)), color = Color(0xFF64748B), fontSize = 10.sp)
                                    }
                                    Text(amountLabel, color = if (pos) emerald else coral, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onOpenPayments,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Ver Planes Directos y Stripe Portal (Pagos PRO)", color = cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun WalletBalancePill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(Color(0xFF0B1220))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(13.dp))
            .padding(horizontal = 11.dp, vertical = 9.dp)
    ) {
        Text(label, color = Color(0xFF94A3B8), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(2.dp))
        Text(value, color = accent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
    }
}
