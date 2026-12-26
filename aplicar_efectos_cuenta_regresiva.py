from pathlib import Path
import re

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

# 1. Actualizar CountdownEffectsManager.kt con StateFlow y acceso directo sin Context
mgr_path = base / "engine/CountdownEffectsManager.kt"
mgr_path.write_text('''package com.dashpilotauto.app.engine

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object CountdownEffectsManager {
    private const val PREFS_NAME = "dashpilot_countdown_prefs"
    private const val KEY_DURATION_SEC = "countdown_duration_seconds"
    private const val KEY_START_SOUND = "countdown_start_sound_enabled"
    private const val KEY_FINISH_SOUND = "countdown_finish_sound_enabled"
    private const val DEFAULT_DURATION_SEC = 600 // 10 min

    private val mainHandler = Handler(Looper.getMainLooper())
    private val _durationSecondsFlow = MutableStateFlow(DEFAULT_DURATION_SEC)
    val durationSecondsFlow: StateFlow<Int> = _durationSecondsFlow.asStateFlow()

    @Volatile
    var currentDurationSeconds: Int = DEFAULT_DURATION_SEC
        private set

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
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 88)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP2, 170)
            mainHandler.postDelayed({ runCatching { tg.release() } }, 320)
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
                runCatching { tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 450) }
            }, 840)
            mainHandler.postDelayed({ runCatching { tg.release() } }, 1500)
        }
    }
}
''', encoding="utf-8")
print("✅ CountdownEffectsManager.kt actualizado.")

# 2. Actualizar donde se inicia tenMinuteTimerFlow para usar el tiempo configurable en lugar de 600s fijos
for kt in base.rglob("*.kt"):
    if kt.name == "CountdownEffectsManager.kt":
        continue
    txt = kt.read_text(encoding="utf-8")
    if "tenMinuteTimerFlow" in txt and ("600_000L" in txt or "600000L" in txt or "600L" in txt or "= 600" in txt):
        orig = txt
        txt = txt.replace("600_000L", "(com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds * 1000L)")
        txt = txt.replace("600000L", "(com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds * 1000L)")
        if txt != orig:
            kt.write_text(txt, encoding="utf-8")
            print(f"✅ Duración dinámica conectada en {kt.name}.")

# 3. Agregar selector de tiempo libre y switch de sonido de activación en BubbleTabSection.kt
bubble_tab = base / "ui/BubbleTabSection.kt"
s_bt = bubble_tab.read_text(encoding="utf-8")
anchor_bt = 'BubbleIndividualSwitch("Sonido al terminar los 10 minutos"'
if anchor_bt in s_bt and "Duración de cuenta regresiva" not in s_bt:
    selector_block = '''
            val cdCtx = androidx.compose.ui.platform.LocalContext.current
            val cdDurationSec by com.dashpilotauto.app.engine.CountdownEffectsManager.durationSecondsFlow.collectAsState()
            var cdStartSound by remember { mutableStateOf(com.dashpilotauto.app.engine.CountdownEffectsManager.isStartSoundEnabled(cdCtx)) }
            LaunchedEffect(Unit) {
                com.dashpilotauto.app.engine.CountdownEffectsManager.init(cdCtx)
            }

            BubbleScaleAdjusterRow(
                "Duración de cuenta regresiva",
                com.dashpilotauto.app.engine.CountdownEffectsManager.formatDurationLabel(cdDurationSec),
                uiTheme,
                onMinus = {
                    val step = if (cdDurationSec > 60) 60 else 15
                    com.dashpilotauto.app.engine.CountdownEffectsManager.setDurationSeconds(cdCtx, cdDurationSec - step)
                },
                onPlus = {
                    val step = if (cdDurationSec >= 60) 60 else 15
                    com.dashpilotauto.app.engine.CountdownEffectsManager.setDurationSeconds(cdCtx, cdDurationSec + step)
                }
            )
            androidx.compose.foundation.layout.Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
            ) {
                listOf(180 to "3m", 300 to "5m", 600 to "10m", 900 to "15m", 1200 to "20m").forEach { (secVal, lbl) ->
                    val selected = cdDurationSec == secVal
                    androidx.compose.material3.Surface(
                        color = if (selected) uiTheme.secondaryAccent.copy(alpha = 0.25f) else androidx.compose.ui.graphics.Color(0xFF1E293B),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (selected) uiTheme.secondaryAccent else androidx.compose.ui.graphics.Color(0xFF334155)
                        ),
                        modifier = androidx.compose.ui.Modifier
                            .weight(1f)
                            .clickable {
                                com.dashpilotauto.app.engine.CountdownEffectsManager.setDurationSeconds(cdCtx, secVal)
                            }
                    ) {
                        Text(
                            text = lbl,
                            color = if (selected) uiTheme.secondaryAccent else androidx.compose.ui.graphics.Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = androidx.compose.ui.Modifier.padding(vertical = 6.dp)
                        )
                    }
                }
            }
            BubbleIndividualSwitch("Sonido al activar cuenta regresiva", cdStartSound, uiTheme) { next ->
                cdStartSound = next
                com.dashpilotauto.app.engine.CountdownEffectsManager.setStartSoundEnabled(cdCtx, next)
                if (next) com.dashpilotauto.app.engine.CountdownEffectsManager.playStartSound(cdCtx)
            }
            '''
    s_bt = s_bt.replace(anchor_bt, selector_block + "\n            " + anchor_bt, 1)
    bubble_tab.write_text(s_bt, encoding="utf-8")
    print("✅ Selector de tiempo libre y sonido de activación agregados a BubbleTabSection.kt.")

# 4. Conectar animaciones, sonidos de inicio/fin y barra dinámica en FloatingOfferBubbleService.kt
fb_path = base / "service/FloatingOfferBubbleService.kt"
s_fb = fb_path.read_text(encoding="utf-8")

# 4a. Efectos de sonido al activar (false -> true) y al terminar (tenMinExpiredAlerting false -> true)
anchor_active = "val tenMinExpiredAlerting ="
if anchor_active in s_fb and "CountdownEffectsManager.playStartSound" not in s_fb:
    hook_code = '''
    val cdEffectCtx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.CountdownEffectsManager.init(cdEffectCtx)
    }
    var prevTenMinActive by remember { mutableStateOf(false) }
    LaunchedEffect(tenMinActive) {
        if (tenMinActive && !prevTenMinActive) {
            com.dashpilotauto.app.engine.CountdownEffectsManager.playStartSound(cdEffectCtx)
        }
        prevTenMinActive = tenMinActive
    }
'''
    s_fb = s_fb.replace(anchor_active, hook_code + "\n    " + anchor_active, 1)

    # También disparar sonido de fin cuando tenMinExpiredAlerting se activa
    s_fb = re.sub(
        r"(val tenMinExpiredAlerting\s*=[^\n]+(?:\n\s+[^\n]+){0,3})",
        r'''\1
    var prevTenMinExpired by remember { mutableStateOf(false) }
    LaunchedEffect(tenMinExpiredAlerting) {
        if (tenMinExpiredAlerting && !prevTenMinExpired) {
            com.dashpilotauto.app.engine.CountdownEffectsManager.playFinishSound(cdEffectCtx)
        }
        prevTenMinExpired = tenMinExpiredAlerting
    }''',
        s_fb,
        count=1
    )

# 4b. Reemplazar divisor fijo 600f y coerceIn(0, 600) y texto "10 min" por duración dinámica
s_fb = s_fb.replace(
    "(tenMinRemainingSec.toFloat() / 600f)",
    "(tenMinRemainingSec.toFloat() / com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)"
)
s_fb = s_fb.replace(
    "tenMinRemainingSec.coerceIn(0, 600)",
    "tenMinRemainingSec.coerceIn(0, com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds.coerceAtLeast(1))"
)
s_fb = s_fb.replace(
    '"10 min"',
    'com.dashpilotauto.app.engine.CountdownEffectsManager.formatDurationLabel(com.dashpilotauto.app.engine.CountdownEffectsManager.currentDurationSeconds)'
)

fb_path.write_text(s_fb, encoding="utf-8")
print("✅ FloatingOfferBubbleService.kt actualizado con sonidos y barra dinámica.")
