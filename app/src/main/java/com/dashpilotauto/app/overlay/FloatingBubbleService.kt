package com.dashpilotauto.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.dashpilotauto.app.R
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.BubbleVerdictState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private var bubbleView: FrameLayout? = null
    private var dismissTargetView: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        DashPilotStateHolder.initContext(this)
        startForegroundNotification()
        createDismissTarget()
        createBubbleView()
        observeState()
    }

    override fun onDestroy() {
        super.onDestroy()
        bubbleView?.let { runCatching { windowManager.removeView(it) } }
        dismissTargetView?.let { runCatching { windowManager.removeView(it) } }
    }

    private fun startForegroundNotification() {
        val channelId = "dashpilot_bubble_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.bubble_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("DashPilotAuto Activo")
            .setContentText("Burbuja flotante lista para ofertas y portones")
            .setSmallIcon(R.drawable.ic_dashpilot_logo)
            .build()

        startForeground(1001, notification)
    }

    private fun createDismissTarget() {
        val tv = TextView(this).apply {
            text = "✕"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            visibility = View.GONE
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#B91C1C"))
            }
        }

        val targetParams = WindowManager.LayoutParams(
            150,
            150,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = 80
        }

        windowManager.addView(tv, targetParams)
        dismissTargetView = tv
    }

    private fun createBubbleView() {
        val initialSizePx = dpToPx(DashPilotStateHolder.state.value.bubbleSizeDp)

        val badge = TextView(this).apply {
            id = View.generateViewId()
            text = "DP"
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val container = FrameLayout(this).apply {
            addView(
                badge,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#D91B24"))
                setStroke(8, Color.parseColor("#38BDF8"))
            }
        }

        val layoutParams = WindowManager.LayoutParams(
            initialSizePx,
            initialSizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 40
            y = 320
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = layoutParams.x
                    initialY = layoutParams.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    dismissTargetView?.visibility = View.VISIBLE
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (hypot(dx.toDouble(), dy.toDouble()) > 12.0) {
                        moved = true
                    }
                    layoutParams.x = (initialX + dx).coerceAtLeast(0)
                    layoutParams.y = (initialY + dy).coerceAtLeast(0)
                    windowManager.updateViewLayout(container, layoutParams)
                    true
                }

                MotionEvent.ACTION_UP -> {
                    dismissTargetView?.visibility = View.GONE
                    val screenHeight = resources.displayMetrics.heightPixels
                    val screenWidth = resources.displayMetrics.widthPixels
                    val nearBottomCenter = event.rawY > (screenHeight * 0.78f) &&
                            abs(event.rawX - screenWidth / 2f) < 180f

                    if (moved && nearBottomCenter) {
                        DashPilotStateHolder.setBubbleVisible(false)
                        container.visibility = View.GONE
                    } else if (!moved) {
                        val stateNow = DashPilotStateHolder.state.value
                        val topCode = stateNow.gateRecords.firstOrNull()?.gateCode
                        if (stateNow.verdictState == BubbleVerdictState.GATE_ALERT && !topCode.isNullOrBlank() && topCode != "N/A") {
                            DashPilotStateHolder.copyGateCodeToClipboard(this, topCode)
                            DashPilotStateHolder.speak("Código $topCode copiado")
                        } else {
                            DashPilotStateHolder.toggleKillSwitchPause()
                        }
                    }
                    true
                }

                else -> false
            }
        }

        windowManager.addView(container, layoutParams)
        bubbleView = container
        params = layoutParams
    }

    private fun observeState() {
        serviceScope.launch {
            DashPilotStateHolder.state.collectLatest { ui ->
                val container = bubbleView ?: return@collectLatest
                val lp = params ?: return@collectLatest
                val badge = container.getChildAt(0) as? TextView

                container.visibility = if (ui.bubbleVisible) View.VISIBLE else View.GONE

                val sizePx = dpToPx(ui.bubbleSizeDp)
                if (lp.width != sizePx || lp.height != sizePx) {
                    lp.width = sizePx
                    lp.height = sizePx
                    windowManager.updateViewLayout(container, lp)
                }

                val strokeColor = when (ui.verdictState) {
                    BubbleVerdictState.ACCEPTED_GREEN -> Color.parseColor("#22C55E")
                    BubbleVerdictState.DECLINED_RED -> Color.parseColor("#EF4444")
                    BubbleVerdictState.PAUSED_AMBER -> Color.parseColor("#F59E0B")
                    BubbleVerdictState.GATE_ALERT -> Color.parseColor("#FACC15")
                    BubbleVerdictState.IDLE_LISTENING -> Color.parseColor("#38BDF8")
                }

                val bg = container.background as? GradientDrawable
                bg?.setStroke(8, strokeColor)

                badge?.text = when (ui.verdictState) {
                    BubbleVerdictState.GATE_ALERT -> ui.gateRecords.firstOrNull()?.gateCode?.take(5) ?: "GATE"
                    BubbleVerdictState.PAUSED_AMBER -> if (ui.isPausedByKillSwitch) "OFF" else "AR"
                    else -> "DP"
                }
            }
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }
}