package com.dashpilotauto.app.data

import android.content.Context
import com.dashpilotauto.app.engine.RealOperationConfig
import com.dashpilotauto.app.engine.RealRouteReservationPolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.util.UUID

object RealOperationSettings {
    private val _state = MutableStateFlow(RealOperationConfig())
    val state = _state.asStateFlow()
    private val _history = MutableStateFlow<List<String>>(emptyList())
    val history = _history.asStateFlow()
    private var initialized = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("real_operation_v120", Context.MODE_PRIVATE)

    @Synchronized fun init(context: Context) {
        if (initialized) return
        val p = prefs(context)
        _state.value = RealOperationConfig(
            master = p.getBoolean("master", false),
            route = p.getBoolean("route", false),
            messagesRequested = p.getBoolean("messages_requested", false),
            simulatorEnabled = p.getBoolean("simulator_enabled", false),
            offersRequested = p.getBoolean("offers_requested", false),
            fullAdapterOptIn = p.getBoolean("full_adapter_opt_in", false)
        )
        _history.value = p.getString("history", "").orEmpty().lines().filter { it.isNotBlank() }.takeLast(40)
        initialized = true
    }

    @Synchronized fun setOptions(context: Context, master: Boolean, route: Boolean, messages: Boolean) {
        init(context)
        val saved = prefs(context).edit().putBoolean("master", master)
            .putBoolean("route", route).putBoolean("messages_requested", messages)
            .putBoolean("resume_authorized", false).commit()
        if (!saved) {
            _state.value = _state.value.copy(armed = false)
            return
        }
        _state.value = _state.value.copy(master = master, route = route, messagesRequested = messages, armed = false)
    }

    @Synchronized fun setSimulator(context: Context, enabled: Boolean) {
        init(context)
        // Pause the real route opt-in when choosing the simulator.
        val saved = prefs(context).edit().putBoolean("simulator_enabled", enabled).putBoolean("resume_authorized", false).commit()
        _state.value = _state.value.copy(simulatorEnabled = saved && enabled, armed = false)
    }

    @Synchronized fun prepareReadOnly(context: Context): Boolean {
        init(context)
        _state.value = _state.value.copy(armed = false, simulatorEnabled = false)
        return prefs(context).edit().putBoolean("simulator_enabled", false).putBoolean("resume_authorized", false).commit()
    }

    @Synchronized fun setOffersRequested(context: Context, enabled: Boolean) {
        init(context)
        val saved = prefs(context).edit().putBoolean("offers_requested", enabled).putBoolean("resume_authorized", false).commit()
        _state.value = _state.value.copy(armed = false, offersRequested = saved && enabled)
    }

    @Synchronized fun enableAllReal(context: Context): Boolean {
        init(context)
        _state.value = _state.value.copy(armed = false)
        val saved = prefs(context).edit()
            .putBoolean("master", true).putBoolean("route", true)
            .putBoolean("messages_requested", true).putBoolean("offers_requested", true)
            .putBoolean("full_adapter_opt_in", true).putBoolean("simulator_enabled", false)
            .putBoolean("resume_authorized", true).commit()
        if (saved) _state.value = RealOperationConfig(
            master = true, route = true, messagesRequested = true, armed = true,
            simulatorEnabled = false, offersRequested = true, fullAdapterOptIn = true
        )
        return saved
    }

    @Synchronized fun reserveVerifiedAction(context: Context, family: String, identity: String, now: Long, ttl: Long): Boolean {
        init(context)
        val allowed = when (family) {
            "offer" -> _state.value.offersAllowed
            "message" -> _state.value.messagesAllowed
            else -> false
        }
        if (!allowed || identity.isBlank() || now <= 0L || ttl <= 0L) return false
        val p = prefs(context)
        val salt = p.getString("action_salt", null) ?: UUID.randomUUID().toString()
        val prefix = "verified_" + family + "_"
        val key = prefix + MessageDigest.getInstance("SHA-256")
            .digest((salt + "|" + identity).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        fun live(saved: Long) = saved > 0L && (now < saved || now - saved < ttl)
        if (live(p.getLong(key, 0L))) return false
        val rows = p.all.filter { it.key.startsWith(prefix) && it.value is Long }
        if (rows.count { live(it.value as Long) } >= 512) return false
        val e = p.edit().putString("action_salt", salt).putLong(key, now)
        rows.filterNot { live(it.value as Long) }.keys.filter { it != key }.forEach { e.remove(it) }
        return e.commit()
    }

    @Synchronized fun arm(context: Context) {
        init(context)
        val config = _state.value
        val allowed = config.canArm
        val saved = prefs(context).edit().putBoolean("resume_authorized", allowed).commit()
        _state.value = config.copy(armed = allowed && saved)
    }

    @Synchronized fun restoreAuthorizedSession(context: Context): Boolean {
        init(context)
        val config = _state.value
        val state = config.copy(armed = config.canArm &&
            prefs(context).getBoolean("resume_authorized", false))
        _state.value = state
        return state.armed
    }

    @Synchronized fun disarm(context: Context) {
        init(context)
        _state.value = _state.value.copy(armed = false)
    }

    @Synchronized fun stop(context: Context) {
        init(context)
        val config = _state.value
        _state.value = config.copy(master = false, armed = false, simulatorEnabled = false)
        prefs(context).edit().putBoolean("master", false).putBoolean("simulator_enabled", false)
            .putBoolean("resume_authorized", false).commit()
    }

    // Query reservations without creating them. This prevents reopening a chat
    // after an uncertain send, while still allowing recovery of a failed open.
    @Synchronized fun hasMessageReservation(context: Context, identity: String, now: Long): Boolean {
        init(context)
        val p = prefs(context)
        val salt = p.getString("action_salt", null) ?: return false
        val key = "verified_message_" + MessageDigest.getInstance("SHA-256")
            .digest((salt + "|" + identity).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        val saved = p.getLong(key, 0L)
        return saved > 0L && (now < saved || now - saved < 4 * 60 * 60 * 1000L)
    }

    private fun confirmedMessageKey(salt: String, identity: String): String =
        "confirmed_message_" + MessageDigest.getInstance("SHA-256")
            .digest((salt + "|" + identity).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }

    @Synchronized fun hasVisibleMessage(context: Context, identity: String, now: Long): Boolean {
        init(context)
        val p = prefs(context)
        val salt = p.getString("action_salt", null) ?: return false
        val at = p.getLong(confirmedMessageKey(salt, identity), 0L)
        return at > 0L && (now < at || now - at < 4 * 60 * 60 * 1000L)
    }

    // Only call after explicit outgoing evidence, never on click request.
    @Synchronized fun recordVisibleMessage(context: Context, identity: String, now: Long) {
        init(context)
        if (identity.isBlank() || now <= 0L) return
        val p = prefs(context)
        val salt = p.getString("action_salt", null) ?: UUID.randomUUID().toString()
        val key = confirmedMessageKey(salt, identity)
        val e = p.edit().putString("action_salt", salt).putLong(key, now)
        val rows = p.all.filter { it.key.startsWith("confirmed_message_") && it.value is Long }
        val expired = rows.filter { now - (it.value as Long) >= 4 * 60 * 60 * 1000L }
        expired.keys.filter { it != key }.forEach { e.remove(it) }
        // Retain recent evidence first; no unbounded preference growth.
        rows.filterKeys { it !in expired && it != key }.entries
            .sortedByDescending { it.value as Long }.drop(511).forEach { e.remove(it.key) }
        e.commit()
    }

    @Synchronized fun reserveRoute(context: Context, destinationKey: String, now: Long): Boolean {
        init(context)
        if (!_state.value.routeAllowed || destinationKey.isBlank()) return false
        val p = prefs(context)
        val existingSalt = p.getString("route_salt", null)
        val salt = existingSalt ?: UUID.randomUUID().toString()
        val key = "route_" + MessageDigest.getInstance("SHA-256")
            .digest((salt + "|" + destinationKey).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        if (RealRouteReservationPolicy.active(p.getLong(key, 0L), now)) return false
        val previous = p.all.filter { it.key.startsWith("route_") && it.value is Long }
        val activeCount = previous.count { RealRouteReservationPolicy.active(it.value as Long, now) }
        if (activeCount >= 128) return false
        val edit = p.edit().putString("route_salt", salt).putLong(key, now)
        previous.filterNot { RealRouteReservationPolicy.active(it.value as Long, now) }
            .keys.filter { it != key }.forEach { edit.remove(it) }
        return edit.commit()
    }

    // Release only the exact reservation whose semantic click explicitly returned false.
    @Synchronized fun releaseRejectedRoute(context: Context, destinationKey: String, reservedAt: Long): Boolean {
        init(context)
        val p = prefs(context)
        val salt = p.getString("route_salt", null) ?: return false
        val key = "route_" + MessageDigest.getInstance("SHA-256")
            .digest((salt + "|" + destinationKey).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        if (p.getLong(key, 0L) != reservedAt) return false
        return p.edit().remove(key).commit()
    }

    @Synchronized fun record(context: Context, leg: String, outcome: String) {
        init(context)
        if (leg !in setOf("TO_STORE", "TO_CUSTOMER") ||
            outcome !in setOf("RESERVED", "CLICK_REQUESTED", "CLICK_NOT_ACCEPTED", "UNCERTAIN", "NAVIGATION_VISIBLE", "NOT_VERIFIED")) return
        val row = "${System.currentTimeMillis()} $leg $outcome"
        val next = (_history.value + row).takeLast(40)
        _history.value = next
        prefs(context).edit().putString("history", next.joinToString("\n")).apply()
    }
}
