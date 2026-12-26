package com.dashpilotauto.app.engine

data class RealScopedOffer(val lines: List<String>, val probe: RealOfferMetricProbe,
    val source: String)

/**
 * Card candidates are supplied ONLY by the Android adapter, from the ancestry
 * of the unique enabled Accept control, excluding the whole window.
 * No cached amount, ranking, coordinate guess, or largest/smallest price rule.
 */
object RealOfferScopeEngine {
    private val separateEarningsLabels = setOf("este dash", "this dash", "ganancias de hoy",
        "today's earnings", "ganancias de este dash", "dash earnings", "earnings this dash")
    private val offerLabels = setOf("esta oferta", "this offer", "pago de la oferta", "offer pay",
        "pago total", "total pay")
    fun isSeparateEarningsLabel(text: String) =
        RouteLaunchProEngine.normalize(text).trimEnd(':') in separateEarningsLabels

    // A distinct earnings group may be excluded only when it contains
    // a labeled amount, no offer controls, no distance/time and no offer label.
    fun isSeparateEarningsGroup(lines: List<String>): Boolean {
        if (!lines.any(::isSeparateEarningsLabel)) return false
        if (lines.any { RealButtonSemantics.isAccept(it) || RealButtonSemantics.isDecline(it) ||
                RouteLaunchProEngine.normalize(it).trimEnd(':') in offerLabels }) return false
        val probe = RealOfferReadOnlyEngine.inspect(lines)
        return probe.payCount == 1 && probe.milesCount == 0 && probe.minutesCount == 0
    }

    fun select(full: List<String>, acceptAncestors: List<List<String>>): RealScopedOffer {
        val global = RealOfferReadOnlyEngine.inspect(full)
        // Conflicting route metrics cannot be resolved by a payout scope.
        if (global.milesCount == 1 && global.minutesCount == 1) {
            for (card in acceptAncestors) {
                // The actual Accept control must be in the same branch.
                if (!card.any(RealButtonSemantics::isAccept)) continue
                val local = RealOfferReadOnlyEngine.inspect(card)
                val metrics = local.metrics ?: continue
                if (global.metrics != null && global.metrics != metrics) continue
                // Do not use a narrower card to rescue inconsistent zero/missing
                // totals. Only one global total or multiple possible totals are valid.
                if (global.payCount < 1) continue
                return RealScopedOffer(card, local, "ACCEPT_CARD")
            }
        }
        return RealScopedOffer(full, global, "WINDOW")
    }
}
