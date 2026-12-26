from pathlib import Path
import shutil

root = Path.cwd()
motion_path = root / "app/src/main/java/com/dashpilotauto/app/engine/BubbleMetricBounceMotion.kt"
bubble_path = root / "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

for p in (motion_path, bubble_path):
    if not p.is_file():
        raise FileNotFoundError(f"No se encontró: {p}")
    shutil.copy2(p, p.with_suffix(p.suffix + ".bak"))

# 1. Actualizar BubbleMetricBounceMotion.kt
motion_code = '''package com.dashpilotauto.app.engine

/**
 * A finite squash, double rebound, floating arc, dynamic tilt and color wave.
 * Each curve is static; evaluating a frame allocates no arrays or objects.
 */
internal object BubbleMetricBounceMotion {
    const val DURATION_MS = 2240

    private val times = floatArrayOf(0f, 0.065f, 0.19f, 0.32f, 0.43f, 0.57f, 0.72f, 0.86f, 1f)
    private val liftCurve = floatArrayOf(0f, -0.24f, 1.15f, -0.12f, 0.82f, 0.25f, 0.62f, 0.14f, 0f)
    private val stretchCurve = floatArrayOf(0f, -0.56f, 1.12f, -0.34f, 0.72f, 0.22f, 0.42f, 0.10f, 0f)
    private val glowCurve = floatArrayOf(0f, 0.28f, 1f, 0.54f, 0.92f, 0.52f, 0.68f, 0.24f, 0f)
    private val tiltCurve = floatArrayOf(0f, -0.45f, 1f, -0.75f, 0.60f, -0.35f, 0.28f, -0.10f, 0f)
    private val colorCurve = floatArrayOf(0f, 0.35f, 1f, 0.25f, 0.90f, 0.30f, 0.65f, 0.15f, 0f)

    fun phaseForMetric(phase: Float, compact: Boolean, hero: Boolean): Float {
        val delay = if (compact || hero) 0f else 0.065f
        return ((phase - delay) / (1f - delay)).coerceIn(0f, 1f)
    }

    fun phaseForSlot(phase: Float, slotIndex: Int): Float {
        val delay = (slotIndex.coerceIn(0, 6) * 0.055f).coerceAtMost(0.33f)
        return ((phase - delay) / (1f - delay)).coerceIn(0f, 1f)
    }

    fun lift(phase: Float): Float = sample(phase, liftCurve)
    fun stretch(phase: Float): Float = sample(phase, stretchCurve)
    fun glow(phase: Float): Float = sample(phase, glowCurve)
    fun tilt(phase: Float): Float = sample(phase, tiltCurve)
    fun colorWave(phase: Float): Float = sample(phase, colorCurve)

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

# 2. Actualizar FloatingOfferBubbleService.kt
src = bubble_path.read_text(encoding="utf-8")

# 2a. Agregar imports necesarios si no existen
extra_imports = [
    "import androidx.compose.ui.graphics.lerp",
    "import androidx.compose.ui.text.SpanStyle",
    "import androidx.compose.ui.text.buildAnnotatedString",
    "import androidx.compose.ui.text.withStyle",
]
anchor_import = "import androidx.compose.ui.graphics.Color"
if anchor_import not in src:
    raise RuntimeError("No se encontró el ancla de imports en FloatingOfferBubbleService.kt")
missing_imports = [imp for imp in extra_imports if imp not in src]
if missing_imports:
    src = src.replace(anchor_import, anchor_import + "\n" + "\n".join(missing_imports), 1)

# 2b. Reemplazar Modifier.bubbleMetricMotion y añadir paleta dinámica por métrica
old_modifier = '''private fun Modifier.bubbleMetricMotion(
    pulse: State<Float>,
    accent: Color,
    compact: Boolean = false,
    hero: Boolean = false,
    nightDim: Boolean = false
): Modifier = this
    .graphicsLayer {
        val phase = BubbleMetricBounceMotion.phaseForMetric(pulse.value, compact, hero)
        val strength = if (nightDim) 0.40f else 1f
        val stretch = BubbleMetricBounceMotion.stretch(phase) * strength
        val lift = BubbleMetricBounceMotion.lift(phase) * strength
        // The compact circular mask has limited horizontal room. Move both
        // text rows together and keep width fixed so numbers stay readable.
        scaleX = if (compact) 1f else 1f + stretch * if (hero) 0.10f else 0.055f
        scaleY = 1f + stretch * if (compact) 0.10f else if (hero) 0.16f else 0.10f
        val rise = if (compact) 3.dp else if (hero) 5.dp else 3.dp
        translationY = -rise.toPx() * lift
    }
    .drawBehind {
        val phase = BubbleMetricBounceMotion.phaseForMetric(pulse.value, compact, hero)
        val strength = BubbleMetricBounceMotion.glow(phase) * if (nightDim) 0.40f else 1f
        if (strength > 0f) {
            val radius = CornerRadius(5.dp.toPx())
            drawRoundRect(
                color = accent.copy(alpha = strength * if (hero) 0.33f else 0.23f),
                cornerRadius = radius
            )
            drawRoundRect(
                color = accent.copy(alpha = strength * if (hero) 0.48f else 0.32f),
                cornerRadius = radius,
                style = Stroke(width = 1.dp.toPx())
            )
        }
    }'''

new_modifier = '''private data class DynamicMetricPalette(
    val primary: Color,
    val secondary: Color
)

private fun resolveMetricPalette(
    label: String,
    isLight: Boolean,
    nightDim: Boolean
): DynamicMetricPalette {
    val key = label.uppercase(Locale.US)
    val base = when {
        key.contains("PRECIO") || key.contains("PAGO") || key.contains("NETO") ->
            if (isLight) DynamicMetricPalette(Color(0xFF15803D), Color(0xFFD97706))
            else DynamicMetricPalette(Color(0xFF4ADE80), Color(0xFFFACC15))
        key.contains("DISTANCIA") || key.contains("MILLA") && !key.contains("$") && !key.contains("MIN") ->
            if (isLight) DynamicMetricPalette(Color(0xFF0284C7), Color(0xFF2563EB))
            else DynamicMetricPalette(Color(0xFF38BDF8), Color(0xFF00E5FF))
        key.contains("TIEMPO") ->
            if (isLight) DynamicMetricPalette(Color(0xFFD97706), Color(0xFFEA580C))
            else DynamicMetricPalette(Color(0xFFFBBF24), Color(0xFFFB923C))
        key.contains("$/MILLA") ->
            if (isLight) DynamicMetricPalette(Color(0xFF059669), Color(0xFF0D9488))
            else DynamicMetricPalette(Color(0xFF34D399), Color(0xFF2DD4BF))
        key.contains("$/HORA") ->
            if (isLight) DynamicMetricPalette(Color(0xFF7C3AED), Color(0xFFC026D3))
            else DynamicMetricPalette(Color(0xFFC084FC), Color(0xFFE879F9))
        key.contains("MIN/MI") ->
            if (isLight) DynamicMetricPalette(Color(0xFFE11D48), Color(0xFFEA580C))
            else DynamicMetricPalette(Color(0xFFFB7185), Color(0xFFFDBA74))
        else ->
            if (isLight) DynamicMetricPalette(Color(0xFF334155), Color(0xFF0284C7))
            else DynamicMetricPalette(Color(0xFF93C5FD), Color(0xFF38BDF8))
    }
    return if (nightDim) {
        DynamicMetricPalette(base.primary.copy(alpha = 0.80f), base.secondary.copy(alpha = 0.72f))
    } else base
}

private fun animatedMetricColor(
    pulse: State<Float>,
    palette: DynamicMetricPalette,
    slotIndex: Int = 0
): Color {
    val phase = BubbleMetricBounceMotion.phaseForSlot(pulse.value, slotIndex)
    val mix = BubbleMetricBounceMotion.colorWave(phase).coerceIn(0f, 1f)
    return lerp(palette.primary, palette.secondary, mix)
}

private fun Modifier.bubbleMetricMotion(
    pulse: State<Float>,
    accent: Color,
    secondaryAccent: Color = accent,
    compact: Boolean = false,
    hero: Boolean = false,
    nightDim: Boolean = false,
    slotIndex: Int = 0
): Modifier = this
    .graphicsLayer {
        val phase = if (slotIndex > 0) {
            BubbleMetricBounceMotion.phaseForSlot(pulse.value, slotIndex)
        } else {
            BubbleMetricBounceMotion.phaseForMetric(pulse.value, compact, hero)
        }
        val strength = if (nightDim) 0.48f else 1f
        val stretch = BubbleMetricBounceMotion.stretch(phase) * strength
        val lift = BubbleMetricBounceMotion.lift(phase) * strength
        val tilt = BubbleMetricBounceMotion.tilt(phase) * strength
        scaleX = if (compact) 1f + stretch * 0.04f else 1f + stretch * if (hero) 0.14f else 0.08f
        scaleY = 1f + stretch * if (compact) 0.14f else if (hero) 0.20f else 0.13f
        rotationZ = tilt * if (compact) 3.2f else if (hero) 4.2f else 2.6f
        val rise = if (compact) 4.dp else if (hero) 7.dp else 4.5.dp
        translationY = -rise.toPx() * lift
    }
    .drawBehind {
        val phase = if (slotIndex > 0) {
            BubbleMetricBounceMotion.phaseForSlot(pulse.value, slotIndex)
        } else {
            BubbleMetricBounceMotion.phaseForMetric(pulse.value, compact, hero)
        }
        val strength = BubbleMetricBounceMotion.glow(phase) * if (nightDim) 0.45f else 1f
        if (strength > 0f) {
            val mix = BubbleMetricBounceMotion.colorWave(phase).coerceIn(0f, 1f)
            val dynamicColor = lerp(accent, secondaryAccent, mix)
            val radius = CornerRadius(7.dp.toPx())
            drawRoundRect(
                color = dynamicColor.copy(alpha = strength * if (hero) 0.36f else 0.26f),
                cornerRadius = radius
            )
            drawRoundRect(
                color = dynamicColor.copy(alpha = strength * if (hero) 0.72f else 0.55f),
                cornerRadius = radius,
                style = Stroke(width = if (hero) 1.6.dp.toPx() else 1.2.dp.toPx())
            )
        }
    }'''

if old_modifier not in src:
    raise RuntimeError("No se encontró el bloque bubbleMetricMotion original")
src = src.replace(old_modifier, new_modifier, 1)

# 2c. Panel expandido: Precio con colores cambiantes
old_hero_price = '''                Text(
                    text = money(telemetry.payout),
                    modifier = if (telemetry.payout != null) Modifier.bubbleMetricMotion(
                        metricPulse, metricAccent, hero = true, nightDim = nightDim
                    ) else Modifier,
                    color = textPrimary,'''

new_hero_price = '''                val isLightCard = design == BubbleDesign.NEUMORPHISM && !nightDim
                val pricePalette = resolveMetricPalette("PRECIO", isLightCard, nightDim)
                val animatedPriceColor = if (telemetry.payout != null) {
                    animatedMetricColor(metricPulse, pricePalette, slotIndex = 0)
                } else textPrimary
                Text(
                    text = money(telemetry.payout),
                    modifier = if (telemetry.payout != null) Modifier.bubbleMetricMotion(
                        metricPulse, pricePalette.primary, pricePalette.secondary, hero = true, nightDim = nightDim
                    ) else Modifier,
                    color = animatedPriceColor,'''

if old_hero_price not in src:
    raise RuntimeError("No se encontró el bloque de precio en BubbleProOfferCard")
src = src.replace(old_hero_price, new_hero_price, 1)

# 2d. Panel expandido: Celdas de métricas con color propio y animación escalonada
old_cells = '''                    metrics.chunked(2).forEach { cells ->

                        Row(
                            modifier =
                                Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.spacedBy(6.dp)
                        ) {

                            cells.forEach { metric ->

                                Surface(
                                    modifier =
                                        Modifier.weight(1f),
                                    color = cellColor,
                                    shape =
                                        RoundedCornerShape(10.dp)
                                ) {

                                    Column(
                                        modifier =
                                            Modifier.padding(8.dp),
                                        verticalArrangement =
                                            Arrangement.spacedBy(
                                                3.dp
                                            )
                                    ) {

                                        Text(
                                            text = metric.first,
                                            color = textSecondary,
                                            fontSize =
                                                scaledSp(
                                                    9f,
                                                    fontScale
                                                ),
                                            fontWeight =
                                                FontWeight.Bold,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow.Ellipsis
                                        )

                                        Text(
                                            text = metric.second,
                                            modifier = if (metric.second != "Sin dato") Modifier.bubbleMetricMotion(
                                                metricPulse, metricAccent, nightDim = nightDim
                                            ) else Modifier,
                                            color = textPrimary,'''

new_cells = '''                    metrics.chunked(2).forEachIndexed { rowIdx, cells ->

                        Row(
                            modifier =
                                Modifier.fillMaxWidth(),
                            horizontalArrangement =
                                Arrangement.spacedBy(6.dp)
                        ) {

                            cells.forEachIndexed { colIdx, metric ->
                                val slotIdx = rowIdx * 2 + colIdx + 1
                                val mPalette = resolveMetricPalette(metric.first, isLightCard, nightDim)
                                val mDynamicColor = if (metric.second != "Sin dato") {
                                    animatedMetricColor(metricPulse, mPalette, slotIndex = slotIdx)
                                } else textPrimary

                                Surface(
                                    modifier =
                                        Modifier.weight(1f),
                                    color = cellColor,
                                    border = BorderStroke(1.dp, mDynamicColor.copy(alpha = 0.45f)),
                                    shape =
                                        RoundedCornerShape(10.dp)
                                ) {

                                    Column(
                                        modifier =
                                            Modifier.padding(8.dp),
                                        verticalArrangement =
                                            Arrangement.spacedBy(
                                                3.dp
                                            )
                                    ) {

                                        Text(
                                            text = metric.first,
                                            color = mPalette.primary.copy(alpha = 0.88f),
                                            fontSize =
                                                scaledSp(
                                                    9f,
                                                    fontScale
                                                ),
                                            fontWeight =
                                                FontWeight.Bold,
                                            maxLines = 1,
                                            overflow =
                                                TextOverflow.Ellipsis
                                        )

                                        Text(
                                            text = metric.second,
                                            modifier = if (metric.second != "Sin dato") Modifier.bubbleMetricMotion(
                                                metricPulse, mPalette.primary, mPalette.secondary, nightDim = nightDim, slotIndex = slotIdx
                                            ) else Modifier,
                                            color = mDynamicColor,'''

if old_cells not in src:
    raise RuntimeError("No se encontró el bloque de celdas de métricas en BubbleProOfferCard")
src = src.replace(old_cells, new_cells, 1)

# 2e. Burbuja compacta: Precio y Millas/Tiempo con colores diferenciados y cambiantes
old_compact = '''                            Text(
                                text = payoutText,
                                modifier = Modifier.bubbleMetricMotion(metricPulse, priceColor,
                                    compact = true, hero = true, nightDim = nightDim),
                                color = priceColor,
                                style = TextStyle(
                                    fontSize = priceSize.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )

                            Text(
                                text = displayMetrics,
                                modifier = if (displayMetrics.isNotBlank() && displayMetrics != "Sin datos")
                                    Modifier.bubbleMetricMotion(metricPulse, metricColor,
                                        compact = true, nightDim = nightDim) else Modifier,
                                color = metricColor,
                                style = TextStyle(
                                    fontSize = metricSize.sp,
                                    lineHeight = (metricSize + 1f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    textAlign =
                                        androidx.compose.ui.text.style.TextAlign.Center
                                ),
                                maxLines = if (safeSize <= 60) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )'''

new_compact = '''                            val compactPricePalette = resolveMetricPalette("PRECIO", isLight, nightDim)
                            val compactMilesPalette = resolveMetricPalette("DISTANCIA", isLight, nightDim)
                            val compactTimePalette = resolveMetricPalette("TIEMPO", isLight, nightDim)
                            val compactPriceColor = if (hasActiveOffer) {
                                animatedMetricColor(metricPulse, compactPricePalette, slotIndex = 0)
                            } else priceColor
                            val compactMilesColor = animatedMetricColor(metricPulse, compactMilesPalette, slotIndex = 1)
                            val compactTimeColor = animatedMetricColor(metricPulse, compactTimePalette, slotIndex = 2)

                            Text(
                                text = payoutText,
                                modifier = Modifier.bubbleMetricMotion(
                                    metricPulse, compactPricePalette.primary, compactPricePalette.secondary,
                                    compact = true, hero = true, nightDim = nightDim
                                ),
                                color = compactPriceColor,
                                style = TextStyle(
                                    fontSize = priceSize.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )

                            val styledCompactMetrics = buildAnnotatedString {
                                val sep = if (displayMetrics.contains("·")) "·" else if (displayMetrics.contains("\\n")) "\\n" else null
                                if (hasActiveOffer && sep != null) {
                                    val parts = displayMetrics.split(sep, limit = 2)
                                    withStyle(SpanStyle(color = compactMilesColor, fontWeight = FontWeight.ExtraBold)) {
                                        append(parts[0])
                                    }
                                    withStyle(SpanStyle(color = metricColor)) {
                                        append(sep)
                                    }
                                    if (parts.size > 1) {
                                        withStyle(SpanStyle(color = compactTimeColor, fontWeight = FontWeight.ExtraBold)) {
                                            append(parts[1])
                                        }
                                    }
                                } else {
                                    val singleColor = when {
                                        !hasActiveOffer -> metricColor
                                        displayMetrics.contains("mi", true) -> compactMilesColor
                                        displayMetrics.contains("m", true) -> compactTimeColor
                                        else -> animatedMetricColor(metricPulse, resolveMetricPalette("$/HORA", isLight, nightDim), slotIndex = 1)
                                    }
                                    withStyle(SpanStyle(color = singleColor, fontWeight = FontWeight.Bold)) {
                                        append(displayMetrics)
                                    }
                                }
                            }

                            Text(
                                text = styledCompactMetrics,
                                modifier = if (displayMetrics.isNotBlank() && displayMetrics != "Sin datos")
                                    Modifier.bubbleMetricMotion(
                                        metricPulse, compactMilesPalette.primary, compactTimePalette.primary,
                                        compact = true, nightDim = nightDim, slotIndex = 1
                                    ) else Modifier,
                                style = TextStyle(
                                    fontSize = metricSize.sp,
                                    lineHeight = (metricSize + 1f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                    textAlign =
                                        androidx.compose.ui.text.style.TextAlign.Center
                                ),
                                maxLines = if (safeSize <= 60) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )'''

if old_compact not in src:
    raise RuntimeError("No se encontró el bloque de textos en UnTimeCircleTenMinBubble")
src = src.replace(old_compact, new_compact, 1)

bubble_path.write_text(src, encoding="utf-8")
print("✅ Animaciones dinámicas y colores cambiantes aplicados correctamente.")
print("   Respaldos creados: *.kt.bak")
