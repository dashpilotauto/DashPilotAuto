package com.dashpilotauto.app.update

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            DownloadManager.ACTION_DOWNLOAD_COMPLETE -> {
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id != -1L) {
                    AppUpdateManager.onDownloadCompleted(context.applicationContext, id)
                }
            }
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_BOOT_COMPLETED -> {
                AppUpdateManager.cleanupDownloadedApks(context.applicationContext)
                AppUpdateManager.startBackgroundMonitor(context.applicationContext)
            }
        }
    }
}
