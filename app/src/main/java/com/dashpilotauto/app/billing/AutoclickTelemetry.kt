package com.dashpilotauto.app.billing

import android.content.Context

object AutoclickTelemetry {
    private const val PREFS = "dashpilot_ac_telemetry"
    private const val K_ACCEPT = "pending_accept"
    private const val K_REJECT = "pending_reject"
    private const val K_NAV = "pending_nav"
    private const val K_MSG = "pending_msg"

    data class PendingDeltas(val accept: Int, val reject: Int, val nav: Int, val msg: Int)

    @Synchronized
    fun recordAccept(context: Context) = inc(context, K_ACCEPT)

    @Synchronized
    fun recordReject(context: Context) = inc(context, K_REJECT)

    @Synchronized
    fun recordNav(context: Context) = inc(context, K_NAV)

    @Synchronized
    fun recordMsg(context: Context) = inc(context, K_MSG)

    private fun inc(context: Context, key: String) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit().putInt(key, p.getInt(key, 0) + 1).apply()
    }

    @Synchronized
    fun peekPending(context: Context): PendingDeltas {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return PendingDeltas(
            accept = p.getInt(K_ACCEPT, 0),
            reject = p.getInt(K_REJECT, 0),
            nav = p.getInt(K_NAV, 0),
            msg = p.getInt(K_MSG, 0)
        )
    }

    @Synchronized
    fun commitSent(context: Context, sent: PendingDeltas) {
        if (sent.accept == 0 && sent.reject == 0 && sent.nav == 0 && sent.msg == 0) return
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        p.edit()
            .putInt(K_ACCEPT, (p.getInt(K_ACCEPT, 0) - sent.accept).coerceAtLeast(0))
            .putInt(K_REJECT, (p.getInt(K_REJECT, 0) - sent.reject).coerceAtLeast(0))
            .putInt(K_NAV, (p.getInt(K_NAV, 0) - sent.nav).coerceAtLeast(0))
            .putInt(K_MSG, (p.getInt(K_MSG, 0) - sent.msg).coerceAtLeast(0))
            .apply()
    }
}
