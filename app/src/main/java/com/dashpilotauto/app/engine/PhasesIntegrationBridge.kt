package com.dashpilotauto.app.engine

import android.accessibilityservice.AccessibilityService
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.accessibility.AccessibilityNodeInfo
import com.dashpilotauto.app.widget.DailyGoalWidget
import com.dashpilotauto.app.widget.QuickModeWidget
import com.dashpilotauto.app.widget.ShiftControlWidget

/**
 * Puente único que conecta los motores de Fases 2, 3, 4 y 5 con:
 * - DashPilotAccessibilityService (pop-ups, autoclic humano, reglas stack/auto-pausa)
 * - FloatingOfferBubbleService / MicroHudPillView (métricas netas, propina oculta)
 * - MainActivity / Widgets Samsung (acciones rápidas y refresco en vivo)
 */
object PhasesIntegrationBridge {

    data class OfferEvaluationSummary(
        val allowAutoAction: Boolean,
        val shouldPauseEngine: Boolean,
        val stackReason: String,
        val hiddenTip: HiddenTipRadar.HiddenTipResult,
        val isBlacklistedAddress: Boolean
    )

    /**
     * Llamar desde DashPilotAccessibilityService.onAccessibilityEvent()
     * para cerrar pop-ups molestos con toque humano.
     */
    fun onAccessibilityTick(
        service: AccessibilityService,
        root: AccessibilityNodeInfo?,
        autoDismissPopups: Boolean = true
    ): Boolean {
        if (!autoDismissPopups || root == null) return false
        return PopupDismissEngine.tryDismissKnownPopup(service, root)
    }

    /**
     * Ejecuta un clic sobre un botón de oferta (Aceptar / Rechazar) usando firma humana.
     */
    fun performHumanClick(
        service: AccessibilityService,
        node: AccessibilityNodeInfo,
        profile: HumanTouchEngine.HumanProfile = HumanTouchEngine.HumanProfile(),
        onDone: ((Boolean) -> Unit)? = null
    ): Boolean = HumanTouchEngine.tapNodeHuman(service, node, profile, onDone)

    /**
     * Evalúa una oferta completa combinando Fase 2 (Stack) + Fase 3 (Propina oculta + Lista negra).
     */
    fun evaluateOffer(
        shownPay: Double,
        totalMiles: Double,
        orderCount: Int = 1,
        itemCount: Int = 1,
        dropoffAddress: String = "",
        isCateringOrLarge: Boolean = false,
        ruleConfig: SmartFilterRulesEngine.EliteRuleConfig = SmartFilterRulesEngine.EliteRuleConfig()
    ): OfferEvaluationSummary {
        val stackDecision = SmartFilterRulesEngine.evaluateStackOffer(
            totalPay = shownPay,
            totalMiles = totalMiles,
            orderCount = orderCount,
            config = ruleConfig
        )
        val hiddenTip = HiddenTipRadar.analyze(
            shownPay = shownPay,
            miles = totalMiles,
            itemCount = itemCount,
            isCateringOrLarge = isCateringOrLarge
        )
        val blacklisted = dropoffAddress.isNotBlank() && GateCodeGeoEngine.isBlacklisted(dropoffAddress)

        return OfferEvaluationSummary(
            allowAutoAction = stackDecision.allowAutoAction && !blacklisted,
            shouldPauseEngine = stackDecision.shouldPauseEngine,
            stackReason = if (blacklisted) "Dirección en lista negra" else stackDecision.reason,
            hiddenTip = hiddenTip,
            isBlacklistedAddress = blacklisted
        )
    }

    /**
     * Registra aceptación o rechazo y verifica si debe activarse auto-pausa.
     */
    fun recordDecision(
        accepted: Boolean,
        ruleConfig: SmartFilterRulesEngine.EliteRuleConfig = SmartFilterRulesEngine.EliteRuleConfig()
    ): SmartFilterRulesEngine.RuleDecision {
        return if (accepted) {
            SmartFilterRulesEngine.onOrderAccepted()
            SmartFilterRulesEngine.RuleDecision(allowAutoAction = true, reason = "Orden aceptada")
        } else {
            SmartFilterRulesEngine.onOrderRejected(ruleConfig)
        }
    }

    /**
     * Refresca los 3 widgets Samsung (4x2, 2x2 y 4x1) con datos reales de NetEarningsEngine.
     */
    fun refreshAllWidgets(
        context: Context,
        grossEarned: Double,
        totalMiles: Double,
        elapsedMinutes: Double,
        dailyGoal: Double,
        isShiftActive: Boolean,
        extraExpenses: Double = 0.0
    ) {
        val manager = AppWidgetManager.getInstance(context)
        val net = NetEarningsEngine.calculateNet(
            grossPay = grossEarned,
            totalMiles = totalMiles,
            elapsedMinutes = elapsedMinutes,
            extraExpenses = extraExpenses
        )
        val status = if (isShiftActive) "ACTIVO" else "PAUSADO"
        val statsText = "$${"%.2f".format(net.netPay)} neto · ${"%.1f".format(totalMiles)} mi · $status"

        val shiftIds = manager.getAppWidgetIds(ComponentName(context, ShiftControlWidget::class.java))
        shiftIds.forEach { ShiftControlWidget.updateWidget(context, manager, it, statsText) }

        val goalIds = manager.getAppWidgetIds(ComponentName(context, DailyGoalWidget::class.java))
        goalIds.forEach { DailyGoalWidget.updateWidget(context, manager, it, net.netPay.coerceAtLeast(0.0), dailyGoal) }

        val quickIds = manager.getAppWidgetIds(ComponentName(context, QuickModeWidget::class.java))
        quickIds.forEach { QuickModeWidget.updateWidget(context, manager, it) }
    }
}
