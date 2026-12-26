package com.dashpilotauto.app.engine

/** Informational only. No acceptance decision or execution authorization. */
enum class RealBasicReviewState { INCOMPLETE, NO_FILTERS, WITHIN_BASIC, OUTSIDE_BASIC }

data class RealBasicOfferReview(
    val state: RealBasicReviewState,
    val checked: Int = 0,
    val failed: List<String> = emptyList()
) {
    val summary: String get() = when (state) {
        RealBasicReviewState.INCOMPLETE -> "Datos insuficientes"
        RealBasicReviewState.NO_FILTERS -> "Sin filtros básicos activos"
        RealBasicReviewState.WITHIN_BASIC -> "Cumple $checked filtros básicos"
        RealBasicReviewState.OUTSIDE_BASIC -> "Fuera de filtros básicos: " + failed.joinToString(", ")
    }
}

object RealBasicOfferReviewEngine {
    fun review(offer: RealOfferReadOnly?, filters: BasicFilterSnapshot): RealBasicOfferReview {
        if (offer == null || !offer.payout.isFinite() || !offer.miles.isFinite() ||
            offer.payout <= 0 || offer.miles <= 0 || offer.minutes <= 0 ||
            !(offer.payout / offer.miles).isFinite() ||
            !(offer.minutes / offer.miles).isFinite()
        ) return RealBasicOfferReview(RealBasicReviewState.INCOMPLETE)
        val values = listOfNotNull(filters.minimumPayout, filters.minimumDpm,
            filters.maximumMiles, filters.maximumMinutes?.toDouble(), filters.maximumMinutesPerMile)
        if (values.any { !it.isFinite() || it < 0 }) return RealBasicOfferReview(RealBasicReviewState.INCOMPLETE)
        val failed = mutableListOf<String>()
        if (filters.minimumPayout?.let { offer.payout < it } == true) failed.add("pago")
        if (filters.minimumDpm?.let { offer.payout / offer.miles < it } == true) failed.add("$/mi")
        if (filters.maximumMiles?.let { offer.miles > it } == true) failed.add("millas")
        if (filters.maximumMinutes?.let { offer.minutes > it } == true) failed.add("minutos")
        if (filters.maximumMinutesPerMile?.let { offer.minutes / offer.miles > it } == true) failed.add("min/mi")
        val state = when {
            values.isEmpty() -> RealBasicReviewState.NO_FILTERS
            failed.isEmpty() -> RealBasicReviewState.WITHIN_BASIC
            else -> RealBasicReviewState.OUTSIDE_BASIC
        }
        return RealBasicOfferReview(state, values.size, failed.toList())
    }
}
