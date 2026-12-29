package com.dashpilotauto.app.bloque2

import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.roundToInt

enum class CouponKind { PERCENT_OFF, FIXED_CENTS, TWO_FOR_ONE_PASS }
enum class ChestTier(val label: String, val tokenCost: Int, val diamondCost: Int) {
    BRONZE("Cofre Bronce", 100, 40),
    GOLD("Cofre Oro", 250, 100),
    COSMIC("Cofre Cósmico", 600, 240)
}

data class ProratedUpgradeQuote(
    val remainingHours: Double,
    val creditCents: Int,
    val targetPriceCents: Int,
    val finalPayableCents: Int
)

data class HybridPaymentSplit(
    val totalCents: Int,
    val walletUsedCents: Int,
    val tokensUsed: Int,
    val tokensValueCents: Int,
    val stripeRemainderCents: Int
)

data class LicensePauseState(
    val isPaused: Boolean = false,
    val pausedRemainingMs: Long = 0L,
    val pausesUsedThisMonth: Int = 0,
    val maxPausesPerMonth: Int = 2
)

data class StoredPassItem(
    val id: String,
    val title: String,
    val durationHours: Int
)

data class SmartCouponRule(
    val code: String,
    val kind: CouponKind,
    val value: Int,
    val newUsersOnly: Boolean = false,
    val weekendOnly: Boolean = false,
    val minSpendCents: Int = 0
)

data class CouponEvalResult(
    val valid: Boolean,
    val discountCents: Int,
    val finalCents: Int,
    val reason: String
)

data class GiftCardPayload(
    val code: String,
    val itemTitle: String,
    val valueCents: Int,
    val shareLink: String
)

data class ReferralTierReward(
    val tierName: String,
    val minReferrals: Int,
    val bonusHours: Int,
    val tokenKickbackPct: Int
)

object MembershipCommerceProEngine {

    val REFERRAL_TIERS = listOf(
        ReferralTierReward("Embajador Bronce", 1, 24, 5),
        ReferralTierReward("Embajador Plata", 3, 48, 8),
        ReferralTierReward("Embajador Oro", 10, 720, 12)
    )

    // 18. Upgrade proporcional de plan
    fun quoteProratedUpgrade(
        currentPlanPriceCents: Int,
        currentPlanTotalHours: Int,
        remainingHours: Double,
        targetPlanPriceCents: Int
    ): ProratedUpgradeQuote {
        val ratio = (remainingHours.coerceAtLeast(0.0) / currentPlanTotalHours.coerceAtLeast(1)).coerceIn(0.0, 1.0)
        val credit = (currentPlanPriceCents * ratio).roundToInt().coerceAtMost(targetPlanPriceCents)
        val payable = (targetPlanPriceCents - credit).coerceAtLeast(50)
        return ProratedUpgradeQuote(remainingHours, credit, targetPlanPriceCents, payable)
    }

    // 19. Pago híbrido (Wallet + DP Tokens + Stripe)
    fun computeHybridPayment(
        totalCents: Int,
        availableWalletCents: Int,
        availableTokens: Int,
        centsPerToken: Int = 1
    ): HybridPaymentSplit {
        val cleanTotal = totalCents.coerceAtLeast(0)
        val walletUsed = availableWalletCents.coerceIn(0, cleanTotal)
        val afterWallet = cleanTotal - walletUsed
        val maxTokensNeeded = if (centsPerToken > 0) afterWallet / centsPerToken else 0
        val tokensUsed = availableTokens.coerceIn(0, maxTokensNeeded)
        val tokensValue = tokensUsed * centsPerToken.coerceAtLeast(0)
        val remainder = (afterWallet - tokensValue).coerceAtLeast(0)
        return HybridPaymentSplit(cleanTotal, walletUsed, tokensUsed, tokensValue, remainder)
    }

    // 20. Modo Pausa de Licencia (Congelar horas)
    fun pauseLicense(state: LicensePauseState, remainingMs: Long): Result<LicensePauseState> {
        if (state.isPaused) return Result.failure(IllegalStateException("La licencia ya está pausada."))
        if (remainingMs <= 0L) return Result.failure(IllegalStateException("No hay horas activas para pausar."))
        if (state.pausesUsedThisMonth >= state.maxPausesPerMonth) {
            return Result.failure(IllegalStateException("Límite mensual de pausas alcanzado (${state.maxPausesPerMonth})."))
        }
        return Result.success(
            state.copy(
                isPaused = true,
                pausedRemainingMs = remainingMs,
                pausesUsedThisMonth = state.pausesUsedThisMonth + 1
            )
        )
    }

    fun resumeLicense(state: LicensePauseState, nowMs: Long = System.currentTimeMillis()): Pair<LicensePauseState, Long> {
        if (!state.isPaused) return state to nowMs
        val newExpiry = nowMs + state.pausedRemainingMs.coerceAtLeast(0L)
        return state.copy(isPaused = false, pausedRemainingMs = 0L) to newExpiry
    }

    // 21. Auto-activación inteligente de Pases de la Bóveda
    fun selectAutoActivatePass(isShiftActive: Boolean, licenseExpired: Boolean, vaultPasses: List<StoredPassItem>): StoredPassItem? {
        if (!isShiftActive || !licenseExpired || vaultPasses.isEmpty()) return null
        return vaultPasses.minByOrNull { it.durationHours }
    }

    // 22. Generador de Tarjeta de Regalo (Gift Card)
    fun buildGiftCard(code: String, itemTitle: String, valueCents: Int): GiftCardPayload {
        val cleanCode = code.trim().uppercase(Locale.US).replace(Regex("[^A-Z0-9-]"), "")
        return GiftCardPayload(
            code = cleanCode,
            itemTitle = itemTitle,
            valueCents = valueCents,
            shareLink = "https://dashpilotauto.com/gift?code=$cleanCode"
        )
    }

    // 23. Cupones inteligentes con condiciones
    fun evaluateCoupon(
        rule: SmartCouponRule,
        subtotalCents: Int,
        isNewUser: Boolean,
        isWeekend: Boolean,
        isPassCategory: Boolean = false
    ): CouponEvalResult {
        if (rule.newUsersOnly && !isNewUser) {
            return CouponEvalResult(false, 0, subtotalCents, "Cupón exclusivo para cuentas nuevas.")
        }
        if (rule.weekendOnly && !isWeekend) {
            return CouponEvalResult(false, 0, subtotalCents, "Cupón válido solo fines de semana.")
        }
        if (subtotalCents < rule.minSpendCents) {
            return CouponEvalResult(false, 0, subtotalCents, "Compra mínima requerida no alcanzada.")
        }
        val discount = when (rule.kind) {
            CouponKind.PERCENT_OFF -> ((subtotalCents * rule.value.coerceIn(1, 90)) / 100.0).roundToInt()
            CouponKind.FIXED_CENTS -> rule.value.coerceIn(0, subtotalCents)
            CouponKind.TWO_FOR_ONE_PASS -> if (isPassCategory) subtotalCents / 2 else 0
        }
        if (rule.kind == CouponKind.TWO_FOR_ONE_PASS && !isPassCategory) {
            return CouponEvalResult(false, 0, subtotalCents, "Cupón 2x1 aplicable solo a pases.")
        }
        val finalCents = (subtotalCents - discount).coerceAtLeast(0)
        return CouponEvalResult(true, discount, finalCents, "Cupón ${rule.code} aplicado.")
    }

    // 25. Nivel de referidos
    fun resolveReferralTier(activeReferrals: Int): ReferralTierReward? =
        REFERRAL_TIERS.lastOrNull { activeReferrals >= it.minReferrals }

    // 26. Recibo descargable en PDF
    fun exportReceiptPdf(outFile: File, receiptId: String, itemTitle: String, paidCents: Int, methodLabel: String): Boolean = runCatching {
        val doc = PdfDocument()
        val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 420, 1).create())
        val c = page.canvas
        val h1 = Paint().apply { textSize = 17f; isFakeBoldText = true }
        val body = Paint().apply { textSize = 13f }
        c.drawText("DashPilotAuto — Recibo Oficial #$receiptId", 36f, 52f, h1)
        c.drawText("Concepto: $itemTitle", 36f, 92f, body)
        c.drawText("Total pagado: $${String.format(Locale.US, "%.2f", paidCents / 100.0)} USD", 36f, 118f, body)
        c.drawText("Método: $methodLabel", 36f, 144f, body)
        doc.finishPage(page)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()
        true
    }.getOrDefault(false)
}
