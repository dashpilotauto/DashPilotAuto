package com.dashpilotauto.app.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class DelicateAlertResult(
    val matchedKeywords: List<String>,
    val categorySummary: String,
    val shouldAlert: Boolean
)

data class CrossAppMutexState(
    val enabled: Boolean = true,
    val allowSameAppAddOn: Boolean = true,
    val activePackage: String = "",
    val activePlatformLabel: String = "",
    val lockedSinceMs: Long = 0L,
    val lastConflictWarning: String = "",
    val lastConflictAtMs: Long = 0L
)

data class WatchdogHealthState(
    val manufacturer: String = Build.MANUFACTURER ?: "Android",
    val isSamsungOneUi: Boolean = (Build.MANUFACTURER ?: "").contains("samsung", ignoreCase = true),
    val lastEventAtMs: Long = 0L,
    val lastPackage: String = "",
    val batteryUnrestricted: Boolean = true,
    val staleThresholdSec: Int = 180
) {
    fun isHeartbeatStale(nowMs: Long = System.currentTimeMillis()): Boolean {
        return lastEventAtMs > 0L && (nowMs - lastEventAtMs) > staleThresholdSec * 1000L
    }
}

object DelicateItemsAlertEngine {
    private const val PREFS = "dp_street_protection_218"
    private const val KEY_ENABLED = "delicate_enabled"
    private const val KEY_VOICE = "delicate_voice"
    private const val KEY_KEYWORDS = "delicate_keywords"
    private const val DEDUPE_MS = 30_000L

    val DEFAULT_KEYWORDS = listOf(
        "drink", "drinks", "bebida", "bebidas", "soda", "cup", "shake", "smoothie",
        "coffee", "cafe", "café", "soup", "sopa", "broth", "caldo", "ramen",
        "pizza", "helado", "ice cream", "fragile", "frágil", "cake", "pastel"
    )

    @Volatile private var lastAlertSig: String = ""
    @Volatile private var lastAlertAtMs: Long = 0L

    private val _lastAlertText = MutableStateFlow("")
    val lastAlertText: StateFlow<String> = _lastAlertText.asStateFlow()

    fun isEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun isVoiceEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_VOICE, true)

    fun setVoiceEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_VOICE, enabled).apply()
    }

    fun getKeywords(context: Context): List<String> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_KEYWORDS, null)
        if (raw.isNullOrBlank()) return DEFAULT_KEYWORDS
        return raw.split(",").map { it.trim().lowercase(Locale.US) }.filter { it.length >= 2 }.distinct().ifEmpty { DEFAULT_KEYWORDS }
    }

    fun saveKeywords(context: Context, rawCsv: String): List<String> {
        val clean = rawCsv.split(",", "\n").map { it.trim().lowercase(Locale.US) }.filter { it.length >= 2 }.distinct()
        val finalList = clean.ifEmpty { DEFAULT_KEYWORDS }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_KEYWORDS, finalList.joinToString(",")).apply()
        return finalList
    }

    fun evaluateTexts(
        texts: List<String>,
        keywords: List<String> = DEFAULT_KEYWORDS,
        nowMs: Long = System.currentTimeMillis()
    ): DelicateAlertResult {
        if (texts.isEmpty() || keywords.isEmpty()) return DelicateAlertResult(emptyList(), "", false)
        val joined = texts.joinToString(" ").lowercase(Locale.US)
        val hits = keywords.filter { kw ->
            val escaped = Regex.escape(kw)
            Regex("\\b$escaped\\b").containsMatchIn(joined)
        }.distinct()
        if (hits.isEmpty()) return DelicateAlertResult(emptyList(), "", false)
        val sig = hits.sorted().joinToString("|")
        val dup = (sig == lastAlertSig) && (nowMs - lastAlertAtMs < DEDUPE_MS)
        if (!dup) {
            lastAlertSig = sig
            lastAlertAtMs = nowMs
        }
        val label = "Revisa: ${hits.take(3).joinToString(", ")} (portavasos / bolsa térmica)"
        return DelicateAlertResult(hits, label, !dup)
    }

    fun resetDedupeForTest() {
        lastAlertSig = ""
        lastAlertAtMs = 0L
    }

    fun notifyPickupIfMatched(context: Context, texts: List<String>) {
        if (!isEnabled(context)) return
        val res = evaluateTexts(texts, getKeywords(context))
        if (!res.shouldAlert) return
        _lastAlertText.value = res.categorySummary
        if (isVoiceEnabled(context)) {
            runCatching {
                com.dashpilotauto.app.data.DashPilotStateHolder.speak("Atención en recogida: ${res.categorySummary}")
            }
        }
        runCatching {
            Toast.makeText(context.applicationContext, res.categorySummary, Toast.LENGTH_LONG).show()
        }
    }
}

object CrossAppMutex {
    private const val PREFS = "dp_street_protection_218"
    private const val KEY_ENABLED = "mutex_enabled"
    private const val KEY_ALLOW_SAME = "mutex_allow_same_addon"
    private const val AUTO_RELEASE_MS = 90 * 60_000L

    private val KNOWN_PACKAGES = mapOf(
        "com.doordash.driverapp" to "DoorDash",
        "com.ubercab.driver" to "Uber Eats",
        "com.instacart.shopper" to "Instacart",
        "com.walmart.sparkdriver" to "Walmart Spark",
        "com.amazon.rabbit" to "Amazon Flex"
    )

    private val _state = MutableStateFlow(CrossAppMutexState())
    val state: StateFlow<CrossAppMutexState> = _state.asStateFlow()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _state.value = _state.value.copy(
            enabled = p.getBoolean(KEY_ENABLED, true),
            allowSameAppAddOn = p.getBoolean(KEY_ALLOW_SAME, true)
        )
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
        _state.value = _state.value.copy(enabled = enabled)
    }

    fun setAllowSameAppAddOn(context: Context, allow: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ALLOW_SAME, allow).apply()
        _state.value = _state.value.copy(allowSameAppAddOn = allow)
    }

    fun platformNameFor(pkg: String): String = KNOWN_PACKAGES[pkg] ?: pkg

    fun isKnownDeliveryApp(pkg: String): Boolean = KNOWN_PACKAGES.containsKey(pkg)

    fun evaluateAndAcquire(pkg: String, nowMs: Long = System.currentTimeMillis()): Pair<Boolean, String> {
        val cur = _state.value
        if (!cur.enabled) return true to ""
        if (cur.activePackage.isNotBlank() && (nowMs - cur.lockedSinceMs) > AUTO_RELEASE_MS) {
            release()
        }
        val fresh = _state.value
        if (fresh.activePackage.isBlank()) {
            _state.value = fresh.copy(
                activePackage = pkg,
                activePlatformLabel = platformNameFor(pkg),
                lockedSinceMs = nowMs,
                lastConflictWarning = ""
            )
            return true to ""
        }
        if (fresh.activePackage == pkg) {
            return if (fresh.allowSameAppAddOn) {
                true to ""
            } else {
                val warn = "Entrega activa en ${fresh.activePlatformLabel}: Add-On bloqueado por CrossAppMutex."
                _state.value = fresh.copy(lastConflictWarning = warn, lastConflictAtMs = nowMs)
                false to warn
            }
        }
        val incoming = platformNameFor(pkg)
        val warn = "Conflicto Multi-App: tienes orden activa en ${fresh.activePlatformLabel}. Evita doble aceptación en $incoming."
        _state.value = fresh.copy(lastConflictWarning = warn, lastConflictAtMs = nowMs)
        return false to warn
    }

    fun release() {
        _state.value = _state.value.copy(
            activePackage = "",
            activePlatformLabel = "",
            lockedSinceMs = 0L,
            lastConflictWarning = ""
        )
    }
}

object SamsungOneUiWatchdog {
    private val _health = MutableStateFlow(WatchdogHealthState())
    val health: StateFlow<WatchdogHealthState> = _health.asStateFlow()

    fun recordHeartbeat(context: Context, pkg: String?, nowMs: Long = System.currentTimeMillis()) {
        val unrestricted = isIgnoringBatteryOptimizations(context)
        _health.value = _health.value.copy(
            lastEventAtMs = nowMs,
            lastPackage = pkg.orEmpty(),
            batteryUnrestricted = unrestricted
        )
    }

    fun refreshStatus(context: Context) {
        _health.value = _health.value.copy(
            batteryUnrestricted = isIgnoringBatteryOptimizations(context)
        )
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return runCatching {
            val pm = context.applicationContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
        }.getOrDefault(true)
    }

    fun openBatterySettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            runCatching {
                val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(fallback)
            }
        }
    }

    fun openAccessibilitySettings(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

object StreetProtectionSuite218 {
    private val PICKUP_CUES = listOf("recoger", "pickup", "pick up", "confirmar recogida", "confirm pickup", "items", "artículos")
    private val COMPLETE_CUES = listOf("completar entrega", "complete delivery", "entregado", "delivered", "confirm dropoff")

    fun onAccessibilityPulse(context: Context, event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString().orEmpty()
        SamsungOneUiWatchdog.recordHeartbeat(context, pkg)

        val texts = event.text?.mapNotNull { it?.toString()?.trim() }?.filter { it.isNotBlank() }.orEmpty()
        if (texts.isEmpty()) return
        val joined = texts.joinToString(" ").lowercase(Locale.US)

        if (CrossAppMutex.isKnownDeliveryApp(pkg)) {
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_CLICKED) {
                if (joined.contains("aceptar") || joined.contains("accept")) {
                    val (allowed, warn) = CrossAppMutex.evaluateAndAcquire(pkg)
                    if (!allowed && warn.isNotBlank()) {
                        runCatching { com.dashpilotauto.app.data.DashPilotStateHolder.speak(warn) }
                        runCatching { Toast.makeText(context.applicationContext, warn, Toast.LENGTH_LONG).show() }
                    }
                } else if (COMPLETE_CUES.any { joined.contains(it) }) {
                    CrossAppMutex.release()
                }
            }
            if (PICKUP_CUES.any { joined.contains(it) } || DelicateItemsAlertEngine.getKeywords(context).any { joined.contains(it) }) {
                DelicateItemsAlertEngine.notifyPickupIfMatched(context, texts)
            }
        }
    }
}
