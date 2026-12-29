package com.dashpilotauto.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.WalletManager220
import com.dashpilotauto.app.billing.WalletMath220
import com.dashpilotauto.app.data.AppThemeStyle

@Composable
fun HomeWalletStripCard(
    theme: AppThemeStyle,
    onOpenWallet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    val ui by WalletManager220.state.collectAsState()

    LaunchedEffect(auth.isLoggedIn) {
        WalletManager220.refreshAll(context)
    }

    val storedPasses = ui.passes.count { it.status == "stored" }
    val totalCredit = ui.account.usdCents + ui.account.promoCents

    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.5f)),
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(listOf(Color(0xFF0D1E1B), Color(0xFF10192D))),
                RoundedCornerShape(16.dp)
            )
            .clickable { onOpenWallet() }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                Text("👛 Wallet & Tienda PRO", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                Text(
                    "${WalletMath220.formatUsdCents(totalCredit)} • ${ui.account.dpTokens} 🪙 • $storedPasses pases",
                    color = Color(0xFF86EFAC),
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp
                )
            }
            Text("Abrir →", color = Color(0xFF38BDF8), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
        }
    }
}
