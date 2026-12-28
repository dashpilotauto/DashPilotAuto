package com.dashpilotauto.app.service

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.DashPilotHealthRuntime
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collect

class DriverRadarTile : TileService() {
    private var watcher: Job? = null
    override fun onStartListening() {
        super.onStartListening()
        AppPrefs.init(this)
        watcher?.cancel()
        refresh()
        watcher = CoroutineScope(Dispatchers.Main.immediate).launch {
            combine(AppPrefs.botPausedFlow, AppPrefs.masterAppActiveFlow, DashPilotHealthRuntime.state) { _, _, _ -> Unit }
                .collect { refresh() }
        }
    }
    override fun onStopListening() { watcher?.cancel(); watcher = null; super.onStopListening() }
    override fun onDestroy() { watcher?.cancel(); super.onDestroy() }
    private fun refresh() {
        val tile = qsTile ?: return
        val active = AppPrefs.isMasterAppActive(this)
        val connected = DashPilotHealthRuntime.state.value.accessibilityConnected
        val paused = AppPrefs.isBotPaused(this)
        tile.label = "DashPilot Radar"
        tile.state = if (!active || !connected) Tile.STATE_UNAVAILABLE else if (paused) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }
    override fun onClick() {
        super.onClick()
        if (!isLocked && AppPrefs.isMasterAppActive(this) &&
            DashPilotHealthRuntime.state.value.accessibilityConnected) {
            DriverQuickActions.setPaused(this, !AppPrefs.isBotPaused(this))
        }
        refresh()
    }
}
