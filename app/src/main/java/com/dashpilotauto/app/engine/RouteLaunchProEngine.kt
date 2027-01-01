package com.dashpilotauto.app.engine

import java.text.Normalizer
import java.util.Locale
import java.security.MessageDigest

enum class RouteLegPro {
    TO_STORE,
    TO_CUSTOMER
}

data class RouteLaunchPlan(
    val leg: RouteLegPro,
    val destinationKey: String
)

object RouteLaunchProEngine {

    private val directionLabels = setOf(
        "indicaciones",
        "direcciones",
        "directions",
        "navegar",
        "navigate",
        "empezar la ruta",
        "start route",
        "start navigation", "iniciar navegacion", "iniciar ruta", "obtener indicaciones",
        "get directions", "iniciar indicaciones", "como llegar", "open directions", "start directions", "indicaciones, boton", "directions, button"
    )

    private val offerLabels = setOf(
        "aceptar",
        "accept",
        "rechazar",
        "decline",
        "rechazar oferta",
        "confirmar rechazo",
        "decline offer"
    )

    private val addressPattern = Regex(
        """^\d{1,7}\s+[\p{L}\d][\p{L}\d .'-]{1,90}\s+(?:avenue|ave|street|st|road|rd|drive|dr|lane|ln|boulevard|blvd|court|ct|way|parkway|pkwy|place|pl|circle|cir|terrace|ter|highway|hwy|trail|trl|loop)\.?(?:\s+(?:n|s|e|w|ne|nw|se|sw))?(?:\s*,.*)?$""",
        RegexOption.IGNORE_CASE
    )

    private val marks2129 = Regex("\\p{M}+")
    private val spaces2129 = Regex("\\s+")
    fun normalize(value: String): String {
        if (value.isEmpty()) return ""

        return Normalizer.normalize(
            value,
            Normalizer.Form.NFD
        )
            .replace(marks2129, "")
            .lowercase(Locale.ROOT)
            .trim()
            .replace(spaces2129, " ")
    }

    fun isDirectionsLabel(value: String): Boolean {
        return DoorDashLabels.clean(value) in directionLabels
    }

    fun createPlan(
        stage: String,
        texts: List<String>,
        ambiguous: Boolean = false
    ): RouteLaunchPlan? {

        if (ambiguous) return null

        val leg = when (stage) {

            "TO_STORE" ->
                RouteLegPro.TO_STORE

            "DELIVERY_CONTEXT" ->
                RouteLegPro.TO_CUSTOMER

            else -> return null
        }

        val lines = texts
            .flatMap { it.lines() }
            .map { normalize(it) }
            .filter { it.isNotBlank() }

        if (lines.any { it in offerLabels }) {
            return null
        }

        if (lines.none { isDirectionsLabel(it) }) {
            return null
        }

        if (
            lines.any {
                it in setOf(
                    "ruta iniciada",
                    "route started",
                    "navegacion activa",
                    "navigation active",
                    "llegando pronto",
                    "arriving soon"
                )
            }
        ) {
            return null
        }

        val addresses = lines
            .filter {
                addressPattern.matches(it)
            }
            .map {
                it.substringBefore(",")
                    .trim()
                    .trimEnd('.')
            }
            .distinct()

        // A generic label or an ambiguous destination is not a verified address.
        val address = addresses.singleOrNull() ?: return null

        val identity = "${leg.name}|$address"

        val hash = MessageDigest
            .getInstance("SHA-256")
            .digest(identity.toByteArray(Charsets.UTF_8))
            .joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }

        return RouteLaunchPlan(
            leg = leg,
            destinationKey = hash
        )
    }

    /**
     * Plan de ruta adaptado a pantallas reales de DoorDash (ES/EN):
     * usa createPlan() estricto primero y, si DoorDash muestra tienda/cliente sin sufijo de calle,
     * extrae la identidad desde "Recoger desde ..." / "Entregar a ..." bloqueando navegación activa.
     */
    fun createRealDoorDashPlan(
        stage: String,
        texts: List<String>,
        ambiguous: Boolean = false
    ): RouteLaunchPlan? {
        if (ambiguous) return null
        val lines = texts.flatMap { it.lines() }.map { it.trim() }.filter { it.isNotBlank() }
        val normalized = lines.map { normalize(it) }
        if (normalized.any { it in offerLabels }) return null
        val joined = normalized.joinToString(" ")
        if ((joined.contains("salir") || joined.contains("exit")) &&
            (joined.contains("mph") || joined.contains("km/h") || joined.contains("hacia ") || joined.contains("gira "))) {
            return null
        }
        createPlan(stage, texts, ambiguous = false)?.let { return it }
        if (lines.none { isDirectionsLabel(it) }) return null
        val skipLabels = setOf(
            "indicaciones", "directions", "llamar", "call", "mensaje", "message",
            "continuar", "continue", "llegue a la tienda", "arrived at store",
            "salir", "exit", "este dash", "la orden incluye"
        )
        fun extractAfterPrefixes(prefixes: List<String>): String? {
            for (i in lines.indices) {
                val n = normalized[i]
                for (pref in prefixes) {
                    if (n == pref) {
                        for (offset in 1..2) {
                            val cand = lines.getOrNull(i + offset)?.trim().orEmpty()
                            val cn = normalize(cand)
                            if (cand.length in 2..80 && !isDirectionsLabel(cn) && cn !in skipLabels && !cn.startsWith("lab pedido:") && !cn.startsWith("antes de")) {
                                return cn
                            }
                        }
                    } else if (n.startsWith("$pref ")) {
                        val rest = n.removePrefix("$pref ").trim()
                        if (rest.length in 2..80 && !isDirectionsLabel(rest) && rest !in skipLabels) return rest
                    }
                }
            }
            return null
        }

        val leg = when (stage) {
            "TO_STORE" -> RouteLegPro.TO_STORE
            "DELIVERY_CONTEXT", "PICKED_UP", "EN_ROUTE" -> RouteLegPro.TO_CUSTOMER
            else -> when {
                normalized.any { it == "recoger desde" || it.startsWith("recoger desde ") || it == "pick up from" || it.startsWith("pick up from ") || it == "pickup from" || it.startsWith("pickup from ") || it == "recoger en" || it.startsWith("recoger en ") } ->
                    RouteLegPro.TO_STORE
                normalized.any { it == "entregar a" || it.startsWith("entregar a ") || it == "entrega para" || it.startsWith("entrega para ") || it == "deliver to" || it.startsWith("deliver to ") } ->
                    RouteLegPro.TO_CUSTOMER
                else -> return null
            }
        }
        val dest = if (leg == RouteLegPro.TO_STORE) {
            extractAfterPrefixes(listOf("recoger desde", "pick up from", "pickup from", "recoger en"))
        } else {
            extractAfterPrefixes(listOf("entregar a", "entrega para", "entrega a", "deliver to"))
        } ?: return null
        return RouteLaunchPlan(leg = leg, destinationKey = "${leg.name}|$dest")
    }
}
