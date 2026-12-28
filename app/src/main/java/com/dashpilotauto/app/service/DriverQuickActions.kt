package com.dashpilotauto.app.service

import android.content.Context
import com.dashpilotauto.app.data.AppPrefs

object DriverQuickActions {
    fun setPaused(context: Context, paused: Boolean): Boolean {
        if (!paused && !AppPrefs.isMasterAppActive(context)) return false
        AppPrefs.setBotPaused(context, paused)
        return true
    }
    fun setReadingVoice(context: Context, enabled: Boolean) = AppPrefs.setAutoReadVoiceEnabled(context, enabled)
}
