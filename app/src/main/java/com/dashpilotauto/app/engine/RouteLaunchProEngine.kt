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
        "start navigation"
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

    fun normalize(value: String): String {

        return Normalizer.normalize(
            value,
            Normalizer.Form.NFD
        )
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    fun isDirectionsLabel(value: String): Boolean {
        return normalize(value) in directionLabels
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

        if (lines.none { it in directionLabels }) {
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
        createPlan(stage, texts, ambiguous)?.let { return it }
        if (ambiguous) return null
        val leg = when (stage) {
            "TO_STORE" -> RouteLegPro.TO_STORE
            "DELIVERY_CONTEXT" -> RouteLegPro.TO_CUSTOMER
            else -> return null
        }
        val lines = texts.flatMap { it.lines() }.map { normalize(it) }.filter { it.isNotBlank() }
        if (lines.any { it in offerLabels }) return null
        if (lines.none { it in directionLabels }) return null
        val joined = lines.joinToString(" ")
        if ((joined.contains("salir") || joined.contains("exit")) &&
            (joined.contains("mph") || joined.contains("km/h") || joined.contains("hacia ") || joined.contains("gira "))) {
            return null
        }
        val headerPrefixes = if (leg == RouteLegPro.TO_STORE) {
            listOf("recoger desde ", "recoger en ", "pick up from ", "pickup from ")
        } else {
            listOf("entregar a ", "entrega para ", "entrega a ", "deliver to ")
        }
        val anchor = lines.firstOrNull { line -> headerPrefixes.any { line.startsWith(it) && line.length > it.length + 1 } }
            ?: return null
        val hash = MessageDigest.getInstance("SHA-256")
            .digest("${leg.name}|$anchor".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return RouteLaunchPlan(leg = leg, destinationKey = hash)
    }
}
