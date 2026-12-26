package com.dashpilotauto.app.service

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.engine.MasterConfigAndBackupEngine
import java.util.Locale

class CarBluetoothAutoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED &&
            action != BluetoothDevice.ACTION_ACL_DISCONNECTED
        ) return

        val appCtx = context.applicationContext
        MasterConfigAndBackupEngine.init(appCtx)
        val cfg = MasterConfigAndBackupEngine.state.value
        if (!cfg.carBluetoothAutoEnabled) return

        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

        val devName = runCatching { device?.name.orEmpty() }.getOrDefault("")
        val targetName = cfg.carBluetoothName.trim()
        val matchesCar = targetName.isBlank() ||
            devName.isBlank() ||
            devName.lowercase(Locale.US).contains(targetName.lowercase(Locale.US))
        if (!matchesCar) return

        AppPrefs.init(appCtx)
        if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            runCatching {
                val svc = Intent(appCtx, FloatingOfferBubbleService::class.java)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(svc)
                } else {
                    appCtx.startService(svc)
                }
            }
        }
    }
}
