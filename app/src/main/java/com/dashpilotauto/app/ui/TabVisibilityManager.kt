package com.dashpilotauto.app.ui

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object TabVisibilityManager {
    private const val PREFS_NAME = "dashpilot_tab_visibility_prefs"
    private const val KEY_HIDDEN_TABS = "hidden_tabs_csv"

    private val _hiddenTabs = MutableStateFlow<Set<String>>(emptySet())
    val hiddenTabs: StateFlow<Set<String>> = _hiddenTabs

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HIDDEN_TABS, "") ?: ""
        _hiddenTabs.value = raw.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Inicio", ignoreCase = true) && !it.equals("Permisos", ignoreCase = true) }
            .toSet()
    }

    fun isTabVisible(tabName: String): Boolean {
        if (tabName.equals("Inicio", ignoreCase = true) || tabName.equals("Permisos", ignoreCase = true)) {
            return true
        }
        return !_hiddenTabs.value.contains(tabName)
    }

    fun setTabVisible(context: Context, tabName: String, visible: Boolean) {
        if (tabName.equals("Inicio", ignoreCase = true) || tabName.equals("Permisos", ignoreCase = true)) return
        val next = _hiddenTabs.value.toMutableSet()
        if (visible) next.remove(tabName) else next.add(tabName)
        _hiddenTabs.value = next
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HIDDEN_TABS, next.joinToString(","))
            .apply()
    }
}
