package com.dashpilotauto.app.overlay

import android.content.Context
import android.graphics.Color
import android.os.SystemClock
import com.dashpilotauto.app.widget.WidgetEnhancementManager

object BubbleEnhancements {
    enum class BubbleRingVerdict(val colorInt: Int, val label: String) {
        IDLE(Color.parseColor("#2563EB"), "En espera"),
        EVALUATING(Color.parseColor("#F59E0B"), "Evaluando"),
        ACCEPT_READY(Color.parseColor("#16A34A"), "Rentable"),
        REJECT_READY(Color.parseColor("#DC2626"), "Rechazar"),
        PAUSED(Color.parseColor("#6B7280"), "Pausado")
    }

    data class BubbleOuterBadges(
        val verdict: BubbleRingVerdict = BubbleRingVerdict.IDLE,
        val hasMatchingGateCode: Boolean = false,
        val stackCount: Int = 1
    )

    data class BubbleInnerDiagnosis(
        val offerSummary: String = "Sin oferta activa",
        val decisionReason: String = "Listo para evaluar órdenes de DoorDash"
    )

    @Volatile
    var outerBadges: BubbleOuterBadges = BubbleOuterBadges()

    @Volatile
    var innerDiagnosis: BubbleInnerDiagnosis = BubbleInnerDiagnosis()

    @Volatile
    private var lastTapMs: Long = 0L

    fun onBubbleSingleOrDoubleTap(
        nowMs: Long = SystemClock.elapsedRealtime(),
        onDoubleTapTogglePause: () -> Unit,
        onSingleTapToggleExpand: () -> Unit
    ) {
        if (nowMs - lastTapMs in 60L..320L) {
            lastTapMs = 0L
            onDoubleTapTogglePause()
        } else {
            lastTapMs = nowMs
            onSingleTapToggleExpand()
        }
    }

    fun onBubbleLongPressCopyGate(context: Context): String {
        return WidgetEnhancementManager.copyLatestGateCodeFromWidget(context)
    }

    fun updateLiveOfferDiagnosis(
        amount: Double,
        miles: Double,
        minutes: Int,
        stops: Int,
        accepted: Boolean,
        reason: String,
        hasGateCode: Boolean = false
    ) {
        val formatted = String.format("$%.2f • %.1f mi • %d min • %d par.", amount, miles, minutes, stops)
        innerDiagnosis = BubbleInnerDiagnosis(
            offerSummary = formatted,
            decisionReason = reason
        )
        outerBadges = BubbleOuterBadges(
            verdict = if (accepted) BubbleRingVerdict.ACCEPT_READY else BubbleRingVerdict.REJECT_READY,
            hasMatchingGateCode = hasGateCode,
            stackCount = stops.coerceAtLeast(1)
        )
    }
}
