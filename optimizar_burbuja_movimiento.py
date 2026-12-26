from pathlib import Path
import shutil

root = Path.cwd()
bubble_path = root / "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

if not bubble_path.is_file():
    raise FileNotFoundError(f"No se encontró: {bubble_path}")

shutil.copy2(bubble_path, bubble_path.with_suffix(".kt.bak_dragopt"))
src = bubble_path.read_text(encoding="utf-8")

def replace_exact(text: str, old: str, new: str, label: str) -> str:
    if old not in text:
        raise RuntimeError(f"No se encontró el bloque esperado en {label}")
    return text.replace(old, new, 1)

# 1. Agregar imports para animación suave de imán y redondeo preciso
if "import android.animation.ValueAnimator" not in src:
    src = replace_exact(
        src,
        "import android.app.Notification",
        '''import android.animation.ValueAnimator
import android.app.Notification
import android.view.animation.DecelerateInterpolator
import kotlin.math.roundToInt''',
        "imports"
    )

# 2. Agregar estado de posición exacta, animador y borde anclado
src = replace_exact(
    src,
    '''    private var windowManager: WindowManager? = null
    private var bubbleView: ComposeView? = null
    private var bubbleLayoutParams: WindowManager.LayoutParams? = null
    private var lastPassthroughApplied: Boolean? = null''',
    '''    private var windowManager: WindowManager? = null
    private var bubbleView: ComposeView? = null
    private var bubbleLayoutParams: WindowManager.LayoutParams? = null
    private var lastPassthroughApplied: Boolean? = null
    private var exactX: Float = 0f
    private var exactY: Float = 260f
    private var snapAnimator: ValueAnimator? = null
    private var lastExclusionUpdateMs: Long = 0L
    private var anchoredRightState by mutableStateOf(false)''',
    "fields"
)

# 3. Iniciar pegada al borde izquierdo (x = 0)
src = replace_exact(
    src,
    '''            gravity = Gravity.TOP or Gravity.START
            x = 16
            y = 260''',
    '''            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 260''',
    "baseLayoutParams"
)

# 4. Optimizar moveBubbleBy y snapBubbleToEdge con animación suave a borde completo
old_move_snap = '''    private fun moveBubbleBy(dx: Float, dy: Float) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        val maxW = resources.displayMetrics.widthPixels
        val maxH = resources.displayMetrics.heightPixels
        val nextX = (params.x + dx.toInt()).coerceIn(0, (maxW - 140).coerceAtLeast(0))
        val nextY = (params.y + dy.toInt()).coerceIn(32, (maxH - 180).coerceAtLeast(64))
        if (nextX == params.x && nextY == params.y) return
        params.x = nextX
        params.y = nextY
        try {
            windowManager?.updateViewLayout(view, params)
            publishExclusionZone(AppPrefs.bubbleState.value.expanded)
        } catch (_: Exception) {}
    }

    private fun snapBubbleToEdge() {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        val screenWidth = resources.displayMetrics.widthPixels
        val centerX = params.x + (view.width / 2)
        params.x = if (centerX < screenWidth / 2) 12 else (screenWidth - view.width - 12).coerceAtLeast(12)
        try {
            windowManager?.updateViewLayout(view, params)
            publishExclusionZone(AppPrefs.bubbleState.value.expanded)
        } catch (_: Exception) {}
    }'''

new_move_snap = '''    private fun moveBubbleBy(dx: Float, dy: Float) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        snapAnimator?.cancel()
        val maxW = resources.displayMetrics.widthPixels
        val maxH = resources.displayMetrics.heightPixels
        val viewW = if (view.width > 0) view.width else (96 * resources.displayMetrics.density).toInt()
        val viewH = if (view.height > 0) view.height else (120 * resources.displayMetrics.density).toInt()
        exactX = (exactX + dx).coerceIn(0f, (maxW - viewW).coerceAtLeast(0).toFloat())
        exactY = (exactY + dy).coerceIn(32f, (maxH - viewH).coerceAtLeast(64).toFloat())
        val nextX = exactX.roundToInt()
        val nextY = exactY.roundToInt()
        if (nextX == params.x && nextY == params.y) return
        params.x = nextX
        params.y = nextY
        try {
            windowManager?.updateViewLayout(view, params)
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - lastExclusionUpdateMs >= 120L) {
                lastExclusionUpdateMs = now
                publishExclusionZone(AppPrefs.bubbleState.value.expanded)
            }
        } catch (_: Exception) {}
    }

    private fun snapBubbleToEdge(animate: Boolean = true) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        snapAnimator?.cancel()
        val screenWidth = resources.displayMetrics.widthPixels
        val viewW = if (view.width > 0) view.width else (96 * resources.displayMetrics.density).toInt()
        val centerX = params.x + (viewW / 2)
        val snapRight = centerX >= (screenWidth / 2)
        anchoredRightState = snapRight
        val targetX = if (snapRight) (screenWidth - viewW).coerceAtLeast(0) else 0
        if (!animate || params.x == targetX) {
            params.x = targetX
            exactX = targetX.toFloat()
            try {
                windowManager?.updateViewLayout(view, params)
                publishExclusionZone(AppPrefs.bubbleState.value.expanded)
            } catch (_: Exception) {}
            return
        }
        val startX = params.x
        snapAnimator = ValueAnimator.ofInt(startX, targetX).apply {
            duration = 200L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val v = anim.animatedValue as Int
                params.x = v
                exactX = v.toFloat()
                try {
                    windowManager?.updateViewLayout(view, params)
                } catch (_: Exception) {}
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    publishExclusionZone(AppPrefs.bubbleState.value.expanded)
                }
            })
            start()
        }
    }'''

src = replace_exact(src, old_move_snap, new_move_snap, "moveBubbleBy & snapBubbleToEdge")

# 5. Sincronizar exactX/exactY al iniciar arrastre y re-anclar al minimizar/expandir sin saltos
src = replace_exact(
    src,
    '''                    onDragStart = { isDraggingBubble = true; nearDiscardZone = false },''',
    '''                    isAnchoredRight = anchoredRightState,
                    onDragStart = {
                        snapAnimator?.cancel()
                        bubbleLayoutParams?.let { lp ->
                            exactX = lp.x.toFloat()
                            exactY = lp.y.toFloat()
                        }
                        isDraggingBubble = true
                        nearDiscardZone = false
                    },''',
    "onDragStart & isAnchoredRight"
)

src = replace_exact(
    src,
    '''                    onToggleExpand = {
                        val nextExp = !bubbleState.expanded
                        AppPrefs.setBubbleExpanded(nextExp)
                        publishExclusionZone(nextExp)
                        if (nextExp && activeCollapseSec > 0) expandedAutoCloseNonce += 1
                    },
                    onMinimize = { AppPrefs.setBubbleExpanded(false); publishExclusionZone(false) },''',
    '''                    onToggleExpand = {
                        val nextExp = !bubbleState.expanded
                        AppPrefs.setBubbleExpanded(nextExp)
                        mainHandler.postDelayed({
                            snapBubbleToEdge(animate = false)
                            publishExclusionZone(nextExp)
                        }, 60L)
                        if (nextExp && activeCollapseSec > 0) expandedAutoCloseNonce += 1
                    },
                    onMinimize = {
                        AppPrefs.setBubbleExpanded(false)
                        mainHandler.postDelayed({
                            snapBubbleToEdge(animate = false)
                            publishExclusionZone(false)
                        }, 60L)
                    },''',
    "onToggleExpand & onMinimize"
)

# 6. Cancelar animador en onDestroy
src = replace_exact(
    src,
    '''        mainHandler.removeCallbacksAndMessages(null)''',
    '''        snapAnimator?.cancel()
        snapAnimator = null
        mainHandler.removeCallbacksAndMessages(null)''',
    "onDestroy"
)

# 7. Agregar parámetro isAnchoredRight a CompactActionBubbleOverlay y abrir panel hacia el centro
src = replace_exact(
    src,
    '''    isDragging: Boolean,
    nearDiscard: Boolean,''',
    '''    isAnchoredRight: Boolean = false,
    isDragging: Boolean,
    nearDiscard: Boolean,''',
    "CompactActionBubbleOverlay param"
)

src = replace_exact(
    src,
    '''    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (panelLayout.vertical) {
            Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bubbleWithTopCountdown()
                expandedPanel()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bubbleWithTopCountdown()
                expandedPanel()
            }
        }

        AnimatedVisibility(visible = isDragging) {
            Surface(
                color = if (nearDiscard) Color(0xFFDC2626) else Color(0xCC1E293B),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, if (nearDiscard) Color.White else Color(0xFFEF4444)),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                Text(
                    text = if (nearDiscard) "✕ Soltar para ocultar" else "✕ Arrastra abajo para quitar",
                    color = Color.White,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }''',
    '''    Column(
        horizontalAlignment = if (isAnchoredRight) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (panelLayout.vertical) {
            Column(
                horizontalAlignment = if (isAnchoredRight) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                bubbleWithTopCountdown()
                expandedPanel()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isAnchoredRight) {
                    expandedPanel()
                    bubbleWithTopCountdown()
                } else {
                    bubbleWithTopCountdown()
                    expandedPanel()
                }
            }
        }

        AnimatedVisibility(visible = isDragging) {
            Surface(
                color = if (nearDiscard) Color(0xFFDC2626) else Color(0xCC1E293B),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.5.dp, if (nearDiscard) Color.White else Color(0xFFEF4444)),
                modifier = Modifier.padding(top = 2.dp)
            ) {
                Text(
                    text = if (nearDiscard) "✕ Soltar" else "✕ Quitar",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }''',
    "CompactActionBubbleOverlay layout"
)

bubble_path.write_text(src, encoding="utf-8")
print("✅ Arrastre fluido, expansión sin salto e imán total a bordes aplicados.")
