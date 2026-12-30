package com.dashpilotauto.app.engine

import java.security.MessageDigest

/** A durable write must return true before an automatic action can be requested. */
interface LabHistoryBackend {
    fun read(key: String): String?
    fun commit(key: String, value: String): Boolean
}

enum class LabHistoryEvent {
    RESERVED, OBSERVED, SUPPRESSED, VISIBLE, RETURNED, UNCERTAIN, NAVIGATION_VISIBLE
}

data class LabHistorySnapshot(
    val messageAttempts: Set<AutoMessageProStage>,
    val routeAttempts: Set<String>,
    val customerNavigation: Boolean
)

/** Synthetic order audit only. No addresses, customer names, message bodies or access codes stored. */
class LabPersistentHistory(private val backend: LabHistoryBackend) {
    private val stages = AutoMessageProStage.values()
    private val legs = setOf("TO_STORE", "TO_CUSTOMER")

    private fun digest(identity: LabOrderIdentity): String {
        // Length prefixes make the binding unambiguous even if names contain punctuation.
        val material = listOf(identity.orderId, identity.recipient, identity.store)
            .joinToString("") { "${it.length}:$it" }
        return MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun identityKey(identity: LabOrderIdentity) = "${identity.orderId}.identity"
    private fun key(identity: LabOrderIdentity, action: String) = "${identity.orderId}.$action"
    fun messageAction(stage: AutoMessageProStage) = "message.${stage.name}"
    fun routeAction(leg: String) = "route.$leg"

    private fun validIdentity(identity: LabOrderIdentity): Boolean =
        Regex("""DD-\d{5}""").matches(identity.orderId) &&
            identity.recipient.isNotBlank() && identity.store.isNotBlank()

    private fun validAction(action: String): Boolean =
        stages.any { messageAction(it) == action } || legs.any { routeAction(it) == action }

    private fun events(raw: String?): List<LabHistoryEvent> {
        if (raw == null) return emptyList()
        require(raw.isNotEmpty())
        return raw.split(";").map { entry ->
            val fields = entry.split("@")
            require(fields.size == 2 && (fields[1].toLongOrNull() ?: -1L) > 0L)
            LabHistoryEvent.valueOf(fields[0])
        }
    }

    private fun permitted(action: String, previous: LabHistoryEvent?, event: LabHistoryEvent): Boolean {
        val route = action.startsWith("route.")
        return when (previous) {
            null -> event == LabHistoryEvent.RESERVED ||
                (!route && event in setOf(LabHistoryEvent.OBSERVED, LabHistoryEvent.SUPPRESSED))
            LabHistoryEvent.RESERVED -> event == LabHistoryEvent.UNCERTAIN ||
                (route && event == LabHistoryEvent.NAVIGATION_VISIBLE) ||
                (!route && event == LabHistoryEvent.VISIBLE)
            LabHistoryEvent.VISIBLE -> !route && event == LabHistoryEvent.RETURNED
            else -> false
        }
    }

    private fun validatedEvents(action: String, raw: String?): List<LabHistoryEvent> {
        val parsed = events(raw)
        var previous: LabHistoryEvent? = null
        for (event in parsed) {
            require(permitted(action, previous, event))
            previous = event
        }
        return parsed
    }

    fun open(identity: LabOrderIdentity): LabHistorySnapshot? = runCatching {
        require(validIdentity(identity))
        val binding = digest(identity)
        val saved = backend.read(identityKey(identity))
        if (saved == null) {
            // A missing binding with old action records is inconsistent, not a new order.
            require(stages.none { backend.read(key(identity, messageAction(it))) != null })
            require(legs.none { backend.read(key(identity, routeAction(it))) != null })
            require(backend.commit(identityKey(identity), binding))
        } else require(saved == binding)
        val messages = stages.filter {
            val action = messageAction(it)
            validatedEvents(action, backend.read(key(identity, action))).isNotEmpty()
        }.toSet()
        val routes = legs.associateWith {
            val action = routeAction(it)
            validatedEvents(action, backend.read(key(identity, action)))
        }
        LabHistorySnapshot(messages, routes.filterValues { it.isNotEmpty() }.keys,
            LabHistoryEvent.NAVIGATION_VISIBLE in routes.getValue("TO_CUSTOMER"))
    }.getOrNull()

    @Synchronized
    fun record(identity: LabOrderIdentity, action: String, event: LabHistoryEvent, nowMs: Long): Boolean =
        runCatching {
            require(validIdentity(identity) && validAction(action) && nowMs > 0L)
            require(backend.read(identityKey(identity)) == digest(identity))
            val key = key(identity, action)
            val raw = backend.read(key)
            val previous = validatedEvents(action, raw).lastOrNull()
            require(permitted(action, previous, event))
            val next = listOfNotNull(raw, "${event.name}@$nowMs").joinToString(";")
            backend.commit(key, next)
        }.getOrDefault(false)

    private fun stopPrefix(identity: LabOrderIdentity) =
        "${identity.orderId}.${digest(identity).take(12)}"

    private fun stopIdentityKey(identity: LabOrderIdentity) =
        "${stopPrefix(identity)}.identity"

    private fun stopKey(identity: LabOrderIdentity, action: String) =
        "${stopPrefix(identity)}.$action"

    /**
     * Historial persistente por parada individual (orderId + cliente + tienda).
     * Permite stacks con 2+ tiendas y 2+ clientes bajo el mismo DD-xxxxx sin colisionar
     * ni duplicar rutas o mensajes en la misma parada.
     */
    fun openStop(identity: LabOrderIdentity): LabHistorySnapshot? = runCatching {
        require(validIdentity(identity))
        val binding = digest(identity)
        val idKey = stopIdentityKey(identity)
        val saved = backend.read(idKey)
        if (saved == null) {
            require(stages.none { backend.read(stopKey(identity, messageAction(it))) != null })
            require(legs.none { backend.read(stopKey(identity, routeAction(it))) != null })
            require(backend.commit(idKey, binding))
        } else require(saved == binding)
        val messages = stages.filter {
            val action = messageAction(it)
            validatedEvents(action, backend.read(stopKey(identity, action))).isNotEmpty()
        }.toSet()
        val routes = legs.associateWith {
            val action = routeAction(it)
            validatedEvents(action, backend.read(stopKey(identity, action)))
        }
        LabHistorySnapshot(
            messages,
            routes.filterValues { it.isNotEmpty() }.keys,
            LabHistoryEvent.NAVIGATION_VISIBLE in routes.getValue("TO_CUSTOMER")
        )
    }.getOrNull()

    @Synchronized
    fun recordStop(identity: LabOrderIdentity, action: String, event: LabHistoryEvent, nowMs: Long): Boolean =
        runCatching {
            require(validIdentity(identity) && validAction(action) && nowMs > 0L)
            require(backend.read(stopIdentityKey(identity)) == digest(identity))
            val k = stopKey(identity, action)
            val raw = backend.read(k)
            val previous = validatedEvents(action, raw).lastOrNull()
            require(permitted(action, previous, event))
            val next = listOfNotNull(raw, "${event.name}@$nowMs").joinToString(";")
            backend.commit(k, next)
        }.getOrDefault(false)
}
