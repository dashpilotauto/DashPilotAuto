from pathlib import Path
import shutil

root = Path.cwd()
motion_path = root / "app/src/main/java/com/dashpilotauto/app/engine/BubbleMetricBounceMotion.kt"
bubble_path = root / "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

for p in (motion_path, bubble_path):
    if not p.is_file():
        raise FileNotFoundError(f"No se encontró: {p}")
    shutil.copy2(p, p.with_suffix(p.suffix + ".bak2"))

# 1. Actualizar BubbleMetricBounceMotion.kt con fase de entrada (0..1) + bucle continuo (1..2)
motion_code = '''package com.dashpilotauto.app.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fase 0f..1f: animación de entrada (squash, doble rebote, flotación e inclinación).
 * Fase 1f..2f: animación continua fija (flotación elástica, rebote suave y onda de color).
 */
internal object BubbleMetricBounceMotion {
    const val DURATION_MS = 2240
    const val LOOP_DURATION_MS = 2600

    private val times = floatArrayOf(0f, 0.065f, 0.19f, 0.32f, 0.43f, 0.57f, 0.72f, 0.86f, 1f)
    private val liftCurve = floatArrayOf(0f, -0.24f, 1.15f, -0.12f, 0.82f, 0.25f, 0.62f, 0.14f, 0f)
    private val stretchCurve = floatArrayOf(0f, -0.56f, 1.12f, -0.34f, 0.72f, 0.22f, 0.42f, 0.10f, 0f)
    private val glowCurve = floatArrayOf(0f, 0.28f, 1f, 0.54f, 0.92f, 0.52f, 0.68f, 0.24f, 0f)
    private val tiltCurve = floatArrayOf(0f, -0.45f, 1f, -0.75f, 0.60f, -0.35f, 0.28f, -0.10f, 0f)
    private val colorCurve = floatArrayOf(0f, 0.35f, 1f, 0.25f, 0.90f, 0.30f, 0.65f, 0.15f, 0f)

    fun phaseForMetric(phase: Float, compact: Boolean, hero: Boolean): Float {
        if (phase > 1f) return phase
        val delay = if (compact || hero) 0f else 0.065f
        return ((phase - delay) / (1f - delay)).coerceIn(0f, 1f)
    }

    fun phaseForSlot(phase: Float, slotIndex: Int): Float {
        if (phase > 1f) return phase
        val delay = (slotIndex.coerceIn(0, 6) * 0.055f).coerceAtMost(0.33f)
        return ((phase - delay) / (1f - delay)).coerceIn(0f, 1f)
    }

    fun lift(phase: Float, slotIndex: Int = 0): Float {
        if (phase > 1f) {
            val u = (phase - 1f).coerceIn(0f, 1f)
            val angle = u * 2.0 * PI
            val dir = if (slotIndex % 2 == 0) 1f else -1f
            return ((sin(angle) * 0.58 + sin(angle * 2.0) * 0.18).toFloat()) * dir
        }
        return sample(phase, liftCurve)
    }

    fun stretch(phase: Float): Float {
        if (phase > 1f) {
            val u = (phase - 1f).coerceIn(0f, 1f)
            val angle = u * 2.0 * PI
            return (sin(angle * 2.0) * 0.34).toFloat()
        }
        return sample(phase, stretchCurve)
    }

    fun glow(phase: Float): Float {
        if (phase > 1f) {
            val u = (phase - 1f).coerceIn(0f, 1f)
            val angle = u * 2.0 * PI
            return ((1.0 - cos(angle)) * 0.42).toFloat().coerceIn(0f, 1f)
        }
        return sample(phase, glowCurve)
    }

    fun tilt(phase: Float, slotIndex: Int = 0): Float {
        if (phase > 1f) {
            val u = (phase - 1f).coerceIn(0f, 1f)
            val angle = u * 2.0 * PI
            val dir = if (slotIndex % 2 == 0) 1f else -1f
            return (sin(angle) * 0.52).toFloat() * dir
        }
        return sample(phase, tiltCurve)
    }

    fun colorWave(phase: Float): Float {
        if (phase > 1f) {
            val u = (phase - 1f).coerceIn(0f, 1f)
            val angle = u * 2.0 * PI
            return ((1.0 - cos(angle)) * 0.5).toFloat().coerceIn(0f, 1f)
        }
        return sample(phase, colorCurve)
    }

    private fun sample(phase: Float, values: FloatArray): Float {
        val t = phase.coerceIn(0f, 1f)
        if (t <= 0f) return values.first()
        if (t >= 1f) return values.last()
        for (i in 1 until times.size) {
            if (t <= times[i]) {
                val x = (t - times[i - 1]) / (times[i] - times[i - 1])
                val smooth = x * x * (3f - 2f * x)
                return values[i - 1] + (values[i] - values[i - 1]) * smooth
            }
        }
        return values.last()
    }
}
'''
motion_path.write_text(motion_code, encoding="utf-8")

# 2. Actualizar rememberBubbleMetricMotion y bubbleMetricMotion en FloatingOfferBubbleService.kt
src = bubble_path.read_text(encoding="utf-8")

old_remember = '''@Composable
private fun rememberBubbleMetricMotion(
    readingKey: Any?,
    enabled: Boolean,
    settleMs: Long = 0L,
    replayToken: Int = 0
): State<Float> {
    val gate = remember { BubbleMetricMotionGate() }
    val phase = remember { Animatable(1f) }
    var lastReplayToken by remember { mutableStateOf(replayToken) }

    LaunchedEffect(readingKey, enabled, replayToken) {
        val manualReplay = replayToken != lastReplayToken
        lastReplayToken = replayToken
        val animate = gate.shouldAnimate(
            readingKey,
            enabled && android.animation.ValueAnimator.areAnimatorsEnabled(),
            android.os.SystemClock.elapsedRealtime(),
            forceReplay = manualReplay
        )
        phase.snapTo(1f)
        if (animate) {
            if (settleMs > 0L) delay(settleMs)
            phase.snapTo(0f)
            phase.animateTo(
                1f,
                animationSpec = tween(BubbleMetricBounceMotion.DURATION_MS, easing = LinearEasing)
            )
        }
    }
    return phase.asState()
}'''

new_remember = '''@Composable
private fun rememberBubbleMetricMotion(
    readingKey: Any?,
    enabled: Boolean,
    settleMs: Long = 0L,
    replayToken: Int = 0
): State<Float> {
    val gate = remember { BubbleMetricMotionGate() }
    val phase = remember { Animatable(0f) }
    var lastReplayToken by remember { mutableStateOf(replayToken) }

    LaunchedEffect(readingKey, enabled, replayToken) {
        val manualReplay = replayToken != lastReplayToken
        lastReplayToken = replayToken
        val animatorsOn = enabled && android.animation.ValueAnimator.areAnimatorsEnabled()
        if (!animatorsOn || readingKey == null) {
            phase.snapTo(0f)
            return@LaunchedEffect
        }
        val animateEntrance = gate.shouldAnimate(
            readingKey,
            true,
            android.os.SystemClock.elapsedRealtime(),
            forceReplay = manualReplay
        )
        if (animateEntrance) {
            if (settleMs > 0L) delay(settleMs)
            phase.snapTo(0f)
            phase.animateTo(
                1f,
                animationSpec = tween(BubbleMetricBounceMotion.DURATION_MS, easing = LinearEasing)
            )
        }
        while (true) {
            phase.snapTo(1f)
            phase.animateTo(
                2f,
                animationSpec = tween(BubbleMetricBounceMotion.LOOP_DURATION_MS, easing = LinearEasing)
            )
        }
    }
    return phase.asState()
}'''

if old_remember not in src:
    raise RuntimeError("No se encontró rememberBubbleMetricMotion en FloatingOfferBubbleService.kt")
src = src.replace(old_remember, new_remember, 1)

# Pasar slotIndex a lift() y tilt() para que las métricas floten en armonía alternada
src = src.replace(
    "val lift = BubbleMetricBounceMotion.lift(phase) * strength",
    "val lift = BubbleMetricBounceMotion.lift(phase, slotIndex) * strength",
    1
)
src = src.replace(
    "val tilt = BubbleMetricBounceMotion.tilt(phase) * strength",
    "val tilt = BubbleMetricBounceMotion.tilt(phase, slotIndex) * strength",
    1
)

bubble_path.write_text(src, encoding="utf-8")
print("✅ Animación continua fija (elástica + flotación + cambio de colores) aplicada.")
