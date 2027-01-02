package com.dashpilotauto.app.data

import android.content.Context
import android.os.SystemClock

/** Bounded internal journal. Callers must supply only fixed roles, counts and reasons. */
object RealDiagnosticJournal {
    private const val NAME = "real_diagnostic_v161"
    private const val LIMIT = 100
    private var last = ""
    private var lastAt = -1L

    @Synchronized fun recent(context: Context, limit: Int = 15): String = runCatching {
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("journal", "").orEmpty().lines().takeLast(limit.coerceIn(1, LIMIT)).joinToString("\n")
    }.getOrDefault("")

    /** Última descripción de botones sin reconocer; aparte para que los SCAN no la desplacen. */
    fun chatHint(context: Context): String = runCatching {
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .getString("chat_hint", "").orEmpty()
    }.getOrDefault("")

    fun setChatHint(context: Context, value: String) {
        if (value == chatHint(context)) return
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            .edit().putString("chat_hint", value.take(1500)).apply()
    }

    @Synchronized fun record(context: Context, value: String) {
        val now = SystemClock.elapsedRealtime()
        if (value == last && lastAt >= 0L && now - lastAt < 60000L) return
        last = value
        lastAt = now
        android.util.Log.i("DashPilotRealPRO", value)
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
            val rows = prefs.getString("journal", "").orEmpty().lines().filter { it.isNotBlank() }
            val row = "${System.currentTimeMillis()} " + value.replace('\n', ' ').take(1200)
            prefs.edit().putString("journal", (rows + row).takeLast(LIMIT).joinToString("\n")).apply()
        }
    }
}
