package com.dashpilotauto.app.voice

import android.content.Context
import android.speech.tts.TextToSpeech

object VoiceProPreferences {

    private const val PREFS = "dashpilot_voice_pro_v1"

    @Volatile
    private var cached = VoiceProConfig()

    fun read(context: Context): VoiceProConfig {

        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        val style = runCatching {
            VoiceProStyle.valueOf(
                prefs.getString("style", "ORIGINAL")
                    ?: "ORIGINAL"
            )
        }.getOrDefault(VoiceProStyle.ORIGINAL)

        val config = VoiceProConfig(
            style = style,

            rate = prefs.getFloat("rate", style.rate)
                .takeIf { it.isFinite() }
                ?.coerceIn(0.70f, 1.35f) ?: 1.0f,

            pitch = prefs.getFloat("pitch", style.pitch)
                .takeIf { it.isFinite() }
                ?.coerceIn(0.75f, 1.25f) ?: 1.0f,

            readPay = prefs.getBoolean("pay", true),
            readMiles = prefs.getBoolean("miles", true),
            readMinutes = prefs.getBoolean("minutes", false),
            readDpm = prefs.getBoolean("dpm", true),
            readDph = prefs.getBoolean("dph", false)
        )

        cached = config
        return config
    }

    fun save(
        context: Context,
        config: VoiceProConfig
    ) {
        val safe = config.copy(
            rate = config.rate.takeIf { it.isFinite() }
                ?.coerceIn(0.70f, 1.35f) ?: 1.0f,

            pitch = config.pitch.takeIf { it.isFinite() }
                ?.coerceIn(0.75f, 1.25f) ?: 1.0f
        )

        cached = safe

        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("style", safe.style.name)
            .putFloat("rate", safe.rate)
            .putFloat("pitch", safe.pitch)
            .putBoolean("pay", safe.readPay)
            .putBoolean("miles", safe.readMiles)
            .putBoolean("minutes", safe.readMinutes)
            .putBoolean("dpm", safe.readDpm)
            .putBoolean("dph", safe.readDph)
            .apply()
    }

    fun apply(
        context: Context?,
        engine: TextToSpeech?,
        defaultRate: Float = 1.0f
    ) {
        if (engine == null) return

        val config = context?.let { read(it) } ?: cached

        val rate = if (
            config.style == VoiceProStyle.ORIGINAL
        ) defaultRate else config.rate

        val pitch = if (
            config.style == VoiceProStyle.ORIGINAL
        ) 1.0f else config.pitch

        runCatching {
            engine.setSpeechRate(rate)
            engine.setPitch(pitch)
        }
    }
}
