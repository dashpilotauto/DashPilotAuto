package com.dashpilotauto.app.billing

import android.content.Context
import android.content.pm.PackageManager
import java.io.File

object AntiCheatGuard {
    @Volatile
    private var lastCheckMs: Long = 0L

    private val SUSPICIOUS_PACKAGES = listOf(
        "com.chelpus.lackypatch",
        "com.dimonvideo.luckypatcher",
        "com.forpda.lp",
        "com.android.vending.billing.InAppBillingService.LUCK",
        "com.android.vending.billing.InAppBillingService.CLON",
        "catch_.me_.if_.you_.can_",
        "de.robv.android.xposed.installer",
        "org.lsposed.manager",
        "com.topjohnwu.magisk"
    )

    private val SU_PATHS = listOf(
        "/system/app/Superuser.apk",
        "/sbin/su",
        "/system/bin/su",
        "/system/xbin/su",
        "/data/local/xbin/su",
        "/data/local/bin/su",
        "/system/sd/xbin/su"
    )

    fun runCheck(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastCheckMs < 120_000L) return
        lastCheckMs = now

        val findings = mutableListOf<String>()

        // 1. Detectar binarios su
        if (SU_PATHS.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            findings.add("ROOT_SU_BINARY")
        }

        // 2. Detectar apps de parcheo / hooking
        val pm = context.packageManager
        for (pkg in SUSPICIOUS_PACKAGES) {
            val installed = runCatching {
                pm.getPackageInfo(pkg, 0)
                true
            }.getOrDefault(false)
            if (installed) {
                findings.add("PKG:$pkg")
            }
        }

        if (findings.isNotEmpty()) {
            val details = findings.joinToString(", ")
            AuthManager.reportSecurityAlert(
                context = context,
                alertType = "ANTI_CHEAT_DEVICE",
                severity = "HIGH",
                details = details,
                autoBlock = false
            )
        }
    }
}
