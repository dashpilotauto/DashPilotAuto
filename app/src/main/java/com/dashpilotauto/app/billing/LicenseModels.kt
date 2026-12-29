package com.dashpilotauto.app.billing

enum class LicenseTier(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val features: List<String>
) {
    NONE(
        id = "none",
        displayName = "Sin licencia",
        subtitle = "Activa tu prueba de 3 días o elige un plan",
        features = emptyList()
    ),
    BASIC(
        id = "basic",
        displayName = "Básico HUD",
        subtitle = "Burbuja flotante + filtros + ganancia neta",
        features = listOf(
            "Burbuja flotante y métricas en vivo",
            "Filtros de pago/milla y lista negra",
            "Cálculo de ganancia neta y millas"
        )
    ),
    PRO(
        id = "pro",
        displayName = "PRO Autoclick",
        subtitle = "Automatización completa en ruta",
        features = listOf(
            "Todo lo del plan Básico",
            "Autoclick inteligente (Aceptar/Rechazar)",
            "Mensajes automáticos y cuenta regresiva",
            "Auto-pausa estratégica y modo stack"
        )
    ),
    ELITE(
        id = "elite",
        displayName = "Élite Total",
        subtitle = "Todas las funciones sin límites",
        features = listOf(
            "Todo lo del plan PRO",
            "Sincronización Multi-App y Auto-Scroll",
            "Radar de propinas ocultas y Regreso a casa",
            "Comandos de voz, Macros y Widgets PRO"
        )
    );

    fun includes(required: LicenseTier): Boolean = this.ordinal >= required.ordinal

    companion object {
        fun fromId(id: String?): LicenseTier =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NONE
    }
}

enum class BillingDuration(
    val id: String,
    val label: String,
    val durationHours: Long
) {
    HOURLY("hourly", "Por Hora", 1L),
    DAILY("daily", "Por Día", 24L),
    WEEKLY("weekly", "Semanal", 24L * 7L),
    MONTHLY("monthly", "Mensual", 24L * 30L),
    ANNUAL("annual", "Anual", 24L * 365L)
}

data class BillingPlanOption(
    val planId: String,
    val tier: LicenseTier,
    val duration: BillingDuration,
    val priceUsd: String,
    val badge: String = "",
    val customLabel: String = "",
    val customDurationHours: Int = 0,
    val icon: String = ""
) {
    val displayLabel: String get() = customLabel.ifBlank { duration.label }
    val effectiveHours: Int get() = if (customDurationHours > 0) customDurationHours else duration.durationHours.toInt()
}

object BillingCatalog {
    val allPlans: List<BillingPlanOption> = listOf(
        // BÁSICO
        BillingPlanOption("basic_hourly", LicenseTier.BASIC, BillingDuration.HOURLY, "$1.49"),
        BillingPlanOption("basic_daily", LicenseTier.BASIC, BillingDuration.DAILY, "$3.99"),
        BillingPlanOption("basic_weekly", LicenseTier.BASIC, BillingDuration.WEEKLY, "$12.99"),
        BillingPlanOption("basic_monthly", LicenseTier.BASIC, BillingDuration.MONTHLY, "$29.99", "Popular"),
        BillingPlanOption("basic_annual", LicenseTier.BASIC, BillingDuration.ANNUAL, "$249.99", "Ahorra 30%"),

        // PRO AUTOCLICK
        BillingPlanOption("pro_hourly", LicenseTier.PRO, BillingDuration.HOURLY, "$2.49"),
        BillingPlanOption("pro_daily", LicenseTier.PRO, BillingDuration.DAILY, "$5.99"),
        BillingPlanOption("pro_weekly", LicenseTier.PRO, BillingDuration.WEEKLY, "$19.99"),
        BillingPlanOption("pro_monthly", LicenseTier.PRO, BillingDuration.MONTHLY, "$49.99", "Más vendido"),
        BillingPlanOption("pro_annual", LicenseTier.PRO, BillingDuration.ANNUAL, "$399.99", "Ahorra 33%"),

        // ÉLITE TOTAL
        BillingPlanOption("elite_hourly", LicenseTier.ELITE, BillingDuration.HOURLY, "$3.49"),
        BillingPlanOption("elite_daily", LicenseTier.ELITE, BillingDuration.DAILY, "$7.99"),
        BillingPlanOption("elite_weekly", LicenseTier.ELITE, BillingDuration.WEEKLY, "$24.99"),
        BillingPlanOption("elite_monthly", LicenseTier.ELITE, BillingDuration.MONTHLY, "$64.99", "Full"),
        BillingPlanOption("elite_annual", LicenseTier.ELITE, BillingDuration.ANNUAL, "$499.99", "Mejor valor")
    )

    fun plansFor(tier: LicenseTier): List<BillingPlanOption> = allPlans.filter { it.tier == tier }
}

data class LicenseUiState(
    val deviceId: String = "",
    val isOwner: Boolean = false,
    val activeTier: LicenseTier = LicenseTier.NONE,
    val isTrialActive: Boolean = false,
    val trialAlreadyUsed: Boolean = false,
    val expiresAtMs: Long = 0L,
    val isLoading: Boolean = false,
    val statusMessage: String = "",
    val errorMessage: String = ""
) {
    val isUnlocked: Boolean
        get() = isOwner || (activeTier != LicenseTier.NONE && (expiresAtMs == 0L || expiresAtMs > System.currentTimeMillis()))
}
