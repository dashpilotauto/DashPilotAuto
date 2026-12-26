package com.dashpilotauto.app.engine

import java.util.Locale

data class MessageStudioValidation(
    val errors: List<String>,
    val hasVariables: Boolean
) {
    val valid: Boolean
        get() = errors.isEmpty()
}

object MessageStudioEngine {

    const val MAX_TITLE = 60
    const val MAX_BODY = 500

    private val variables =
        Regex("""\{([^{}]+)\}""")

    private val supportedVariables =
        setOf("cliente", "tienda")

    fun normalize(value: String): String =
        value.trim()
            .replace(Regex("""\s+"""), " ")
            .lowercase(Locale.ROOT)

    fun validate(
        title: String,
        body: String
    ): MessageStudioValidation {

        val errors = mutableListOf<String>()

        if (title.isBlank()) {
            errors.add("Escribe un título.")
        }

        if (title.length > MAX_TITLE) {
            errors.add("Título demasiado largo.")
        }

        if (body.isBlank()) {
            errors.add("El mensaje está vacío.")
        }

        if (body.length > MAX_BODY) {
            errors.add("Máximo 500 caracteres por mensaje.")
        }

        if (body.any {
            it.isISOControl() &&
                it != '\n' && it != '\r' && it != '\t'
        }) {
            errors.add("El mensaje contiene caracteres inválidos.")
        }

        val matches = variables.findAll(body).toList()

        val unknown = matches.map {
            it.groupValues[1].lowercase(Locale.ROOT)
        }.filterNot {
            it in supportedVariables
        }.distinct()

        if (unknown.isNotEmpty()) {
            errors.add(
                "Variables no compatibles: " +
                    unknown.joinToString(", ")
            )
        }

        val leftovers = variables.replace(body, "")

        if ('{' in leftovers || '}' in leftovers) {
            errors.add("Hay una variable mal escrita.")
        }

        return MessageStudioValidation(
            errors = errors,
            hasVariables = matches.isNotEmpty()
        )
    }

    fun preview(body: String): String {

        // Datos ficticios usados exclusivamente en la vista previa.
        return variables.replace(body) { match ->

            when (match.groupValues[1].lowercase(Locale.ROOT)) {
                "cliente" -> "Alex"
                "tienda" -> "Panda Express"
                else -> match.value
            }
        }.trim()
    }

    fun isDuplicate(
        title: String,
        body: String,
        existing: List<Pair<String, String>>
    ): Boolean {

        val cleanTitle = normalize(title)
        val cleanBody = normalize(body)

        return existing.any {
            (oldTitle, oldBody) ->

            normalize(oldTitle) == cleanTitle ||
                normalize(oldBody) == cleanBody
        }
    }
}
