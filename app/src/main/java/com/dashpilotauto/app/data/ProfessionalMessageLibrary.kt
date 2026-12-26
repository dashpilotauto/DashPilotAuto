package com.dashpilotauto.app.data

enum class StudioLanguage(val label: String) {
    ENGLISH("English"),
    SPANISH("Español")
}

data class ProfessionalMessage(
    val title: String,
    val english: String,
    val spanish: String,
    val instruction: String
) {
    fun body(language: StudioLanguage): String =
        if (language == StudioLanguage.ENGLISH) {
            english
        } else {
            spanish
        }
}

object ProfessionalMessageLibrary {

    val messages = listOf(

        ProfessionalMessage(
            "Llegada al restaurante",

            "Hi! I've arrived at the restaurant and am waiting " +
                "for your order. I'll let you know when I'm on my way.",

            "¡Hola! Ya llegué al restaurante y estoy esperando " +
                "tu pedido. Te avisaré cuando esté en camino.",

            "Utiliza este mensaje después de llegar al restaurante."
        ),

        ProfessionalMessage(
            "Pedido recogido",

            "Hi! I've picked up your order and I'm on my way " +
                "to your location. Thank you!",

            "¡Hola! Ya recogí tu pedido y voy en camino hacia " +
                "tu ubicación. ¡Gracias!",

            "Confirma que tienes el pedido antes de utilizarlo."
        ),

        ProfessionalMessage(
            "Demora en restaurante",

            "Hi! Your order is still being prepared. " +
                "Thank you for your patience and understanding.",

            "¡Hola! Tu pedido todavía está en preparación. " +
                "Muchas gracias por tu paciencia y comprensión.",

            "Utiliza este mensaje si el restaurante confirmó la demora."
        ),

        ProfessionalMessage(
            "Código de acceso",

            "Hi! Could you please confirm the access code " +
                "or entry instructions? Thank you!",

            "¡Hola! ¿Podrías confirmarme el código de acceso " +
                "o las instrucciones de entrada? ¡Gracias!",

            "Solicita únicamente la información necesaria para entregar."
        ),

        ProfessionalMessage(
            "Problema de ubicación",

            "Hi! Could you please confirm the delivery location " +
                "or provide an additional reference?",

            "¡Hola! ¿Podrías confirmarme la ubicación de entrega " +
                "o proporcionar una referencia adicional?",

            "Utiliza cuando necesites aclarar la ubicación."
        ),

        ProfessionalMessage(
            "Artículo no disponible",

            "Hi! An item in your order appears to be unavailable. " +
                "Could you please confirm your preferred alternative?",

            "¡Hola! Parece que un artículo de tu pedido no está " +
                "disponible. ¿Podrías confirmar tu alternativa preferida?",

            "Verifica la disponibilidad y las opciones en la aplicación."
        ),

        ProfessionalMessage(
            "Confirmar instrucciones",

            "Hi! Could you please confirm your preferred " +
                "delivery instructions? Thank you!",

            "¡Hola! ¿Podrías confirmarme tus instrucciones " +
                "de entrega preferidas? ¡Gracias!",

            "Utiliza si las instrucciones no están claras."
        ),

        ProfessionalMessage(
            "Retraso durante el trayecto",

            "Hi! I'm experiencing a delay on the way. " +
                "Thank you for your patience.",

            "¡Hola! Estoy experimentando una demora en el trayecto. " +
                "Gracias por tu paciencia.",

            "No prometas una hora de llegada que no puedas confirmar."
        ),

        ProfessionalMessage(
            "Entrega completada",

            "Your order has been delivered. " +
                "Thank you, and have a wonderful day!",

            "Tu pedido ha sido entregado. " +
                "¡Muchas gracias y que tengas un excelente día!",

            "Utiliza solamente después de completar la entrega."
        )
    )
}
