package com.dashpilotauto.app.service

import android.graphics.Rect
import android.os.SystemClock

object BubbleExclusionZone {
    @Volatile private var rect: Rect? = null
    @Volatile private var updatedAtMs: Long = 0L

    fun update(left: Int, top: Int, right: Int, bottom: Int, padPx: Int = 36) {
        if (right <= left || bottom <= top) return
        rect = Rect(
            (left - padPx).coerceAtLeast(0),
            (top - padPx).coerceAtLeast(0),
            right + padPx,
            bottom + padPx
        )
        updatedAtMs = SystemClock.elapsedRealtime()
    }

    fun clear() {
        rect = null
    }

    fun contains(x: Float, y: Float, maxAgeMs: Long = 4000L): Boolean {
        val r = rect ?: return false
        if ((SystemClock.elapsedRealtime() - updatedAtMs) > maxAgeMs) return false
        return r.contains(x.toInt(), y.toInt())
    }
}
