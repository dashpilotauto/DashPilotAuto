package com.dashpilotauto.app.engine

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import com.dashpilotauto.app.data.AppPrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object CountdownEffectsManager {
    private const val PREFS_NAME = "dashpilot_countdown_prefs"
    private const val KEY_DURATION_SEC = "countdown_duration_seconds"
    private const val KEY_START_SOUND = "countdown_start_sound_enabled"
    private const val KEY_FINISH_SOUND = "countdown_finish_sound_enabled"
    private const val DEFAULT_DURATION_SEC = 600 // 10 min

    // Reading timer duration must not initialize Android audio/Looper in JVM tests.
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val _durationSecondsFlow = MutableStateFlow(DEFAULT_DURATION_SEC)
    val durationSecondsFlow: StateFlow<Int> = _durationSecondsFlow.asStateFlow()

    @Volatile
    var currentDurationSeconds: Int = DEFAULT_DURATION_SEC
        private set

    fun currentDurationMs(): Long = currentDurationSeconds.coerceAtLeast(10) * 1000L

    fun init(context: Context) {
        val sec = getDurationSeconds(context.applicationContext)
        currentDurationSeconds = sec
        _durationSecondsFlow.value = sec
    }

    fun getDurationSeconds(context: Context): Int {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sec = prefs.getInt(KEY_DURATION_SEC, DEFAULT_DURATION_SEC).coerceIn(10, 7200)
        currentDurationSeconds = sec
        _durationSecondsFlow.value = sec
        return sec
    }

    fun setDurationSeconds(context: Context, seconds: Int) {
        val safeSec = seconds.coerceIn(10, 7200)
        currentDurationSeconds = safeSec
        _durationSecondsFlow.value = safeSec
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DURATION_SEC, safeSec)
            .apply()
        // Reiniciar el temporizador para que tome el nuevo tiempo al instante
        runCatching { AppPrefs.resetTenMinuteTimer(context.applicationContext) }
    }

    fun isStartSoundEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_START_SOUND, true)

    fun setStartSoundEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_START_SOUND, enabled)
            .apply()
    }

    fun isFinishSoundEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FINISH_SOUND, true)

    fun setFinishSoundEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FINISH_SOUND, enabled)
            .apply()
    }

    fun formatDurationLabel(seconds: Int): String {
        val m = seconds / 60
        val s = seconds % 60
        return if (s == 0) "${m} min" else "${m}m ${s}s"
    }

    fun playStartSound(context: Context) {
        if (!isStartSoundEnabled(context)) return
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 95)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 180)
            mainHandler.postDelayed({ runCatching { tg.release() } }, 350)
        }
    }

    fun playFinishSound(context: Context) {
        if (!isFinishSoundEnabled(context)) return
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_ALARM, 100)
            tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 350)
            mainHandler.postDelayed({
                runCatching { tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 350) }
            }, 420)
            mainHandler.postDelayed({
                runCatching { tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 480) }
            }, 840)
            mainHandler.postDelayed({ runCatching { tg.release() } }, 1600)
        }
    }
}
