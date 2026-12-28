package com.dashpilotauto.app.engine

import java.security.MessageDigest
import java.util.Locale

/** Pure feature policy. UI gates are not authorization for server operations. */
object FeatureAudience {
    fun enabledValue(value: Any?): Boolean = when (value) {
        is Boolean -> value
        is Number -> value.toDouble() == 1.0
        is String -> value.equals("true", true) || value == "1"
        else -> false
    }

    fun permits(key: String, version: Int, user: String?, city: String?, platform: String?,
                min: Int = 0, max: Int = Int.MAX_VALUE, percent: Int = 100,
                users: Set<String> = emptySet(), cities: Set<String> = emptySet(),
                platforms: Set<String> = emptySet()): Boolean {
        if (min < 0 || max < min || version !in min..max || percent !in 0..100) return false
        fun matches(value: String?, targets: Set<String>): Boolean =
            targets.isEmpty() || (!value.isNullOrBlank() && value.trim().lowercase(Locale.ROOT) in targets)
        if (!matches(user,users) || !matches(city,cities) || !matches(platform,platforms)) return false
        if (percent == 100) return true
        if (percent == 0 || user.isNullOrBlank()) return false
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((key.lowercase(Locale.ROOT) + ":" + user.lowercase(Locale.ROOT)).toByteArray(Charsets.UTF_8))
        val bucket = ((digest[0].toInt() and 255) * 256 + (digest[1].toInt() and 255)) % 100
        return bucket < percent
    }
}
