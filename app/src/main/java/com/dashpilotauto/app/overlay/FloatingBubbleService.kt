package com.dashpilotauto.app.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.dashpilotauto.app.R
import com.dashpilotauto.app.data.DashPilotStateHolder
import com.dashpilotauto.app.engine.BubbleVerdictState
import com.dashpilotauto.app.service.BubbleExclusionZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

class FloatingBubbleService : Service() {

    private lateinit var windowManager: WindowManager
    private var overlayRoot: LinearLayout? = null
    private var bubbleCircle: FrameLayout? = null
    private var rightBadgeView: TextView? = null
    private var expandedPanel: LinearLayout? = null
    private var quickTextsSubPanel: LinearLayout? = null
    private var hudTextView: TextView? = null
    private var summaryTextView: TextView? = null
    private var gateButton: Button? = null
    private var quickMsgButton: Button? = null
    private var simAutoButton: Button? = null
    private var profileButton: Button? = null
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PILOT -> DashPilotStateHolder.toggleKillSwitchPause()
            ACTION_TOGGLE_RAIN -> DashPilotStateHolder.toggleRainNightMode()
            ACTION_COPY_GATE -> {
                val topCode = DashPilotStateHolder.state.value.gateRecords.firstOrNull()?.gateCode
                if (!topCode.isNullOrBlank() && topCode != "N/A") {
                    DashPilotStateHolder.copyGateCodeToClipboard(this, topCode)
                    DashPilotStateHolder.speak("Portón $topCode copiado")
                    Toast.makeText(this, "Portón $topCode copiado", Toast.LENGTH_SHORT).show()
                }
            }
        }
        startForegroundNotification()
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        BubbleExclusionZone.clear()
        overlayRoot?.let { runCatching { windowManager.removeView(it) } }
        dismissTargetView?.let { runCatching { windowManager.removeView(it) } }
    }

    private fun publishExclusionZone() {
        val lp = params ?: return
        val root = overlayRoot ?: return
        if (root.visibility != View.VISIBLE) return
        val padPx = dpToPx(20)
        val w = if (root.width > 0) root.width else dpToPx(DashPilotStateHolder.state.value.bubbleSizeDp)
        val h = if (root.height > 0) root.height else dpToPx(DashPilotStateHolder.state.value.bubbleSizeDp)
        BubbleExclusionZone.update(lp.x, lp.y, lp.x + w, lp.y + h, padPx)
    }

    private fun actionPendingIntent(actionName: String, reqCode: Int): PendingIntent {
        val intent = Intent(this, FloatingBubbleService::class.java).apply { action = actionName }
        return PendingIntent.getService(
            this,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
            manager?.createNotificationChannel(channel)
        }

        val st = DashPilotStateHolder.state.value
        val topGate = st.gateRecords.firstOrNull()?.gateCode ?: "N/A"
        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("DashPilotAuto • ${if (st.isPausedByKillSwitch) "Pausado" else "Activo"}")
            .setContentText("Aceptado hoy: $${"%.2f".format(st.dailyAutoAcceptedEarnings)} • Portón: $topGate")
            .setSmallIcon(R.drawable.ic_dashpilot_logo)
            .addAction(0, "Pausa/On", actionPendingIntent(ACTION_TOGGLE_PILOT, 201))
            .addAction(0, "Lluvia", actionPendingIntent(ACTION_TOGGLE_RAIN, 202))
            .addAction(0, "Portón", actionPendingIntent(ACTION_COPY_GATE, 203))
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

        val iconView = TextView(this).apply {
            id = View.generateViewId()
            text = "▶"
            textSize = 19f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }

        val circle = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(initialSizePx, initialSizePx)
            addView(
                iconView,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#111827"))
                setStroke(9, Color.parseColor("#22C55E"))
            }
        }

        val sideTab = TextView(this).apply {
            visibility = View.GONE
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dpToPx(10), dpToPx(5), dpToPx(10), dpToPx(5))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(12).toFloat()
                setColor(Color.parseColor("#16A34A"))
            }
        }

        val hudTv = TextView(this).apply {
            textSize = 11f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#38BDF8"))
            text = "Aceptado: $0.00 • AR100: 34%"
        }

        val summaryTv = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            text = "Sin oferta reciente"
        }

        val gateBtn = Button(this).apply {
            text = "Copiar Portón"
            textSize = 11f
            setOnClickListener {
                val topCode = DashPilotStateHolder.state.value.gateRecords.firstOrNull()?.gateCode
                if (!topCode.isNullOrBlank() && topCode != "N/A") {
                    DashPilotStateHolder.copyGateCodeToClipboard(this@FloatingBubbleService, topCode)
                    DashPilotStateHolder.speak("Código $topCode copiado")
                    Toast.makeText(this@FloatingBubbleService, "Portón $topCode copiado", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val quickTextsListContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dpToPx(6), dpToPx(4), dpToPx(6), dpToPx(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(12).toFloat()
                setColor(Color.parseColor("#1E293B"))
            }
        }

        val quickPresets = listOf(
            "1. Llegada a tienda (Bendiciones)" to { DashPilotStateHolder.state.value.activeProfile.storeArrivalMessageTemplate },
            "2. En camino con orden" to { DashPilotStateHolder.state.value.activeProfile.onTheWayMessageTemplate },
            "3. Espera en restaurante" to { DashPilotStateHolder.state.value.activeProfile.delayWaitMessageTemplate },
            "4. Entrega completada" to { DashPilotStateHolder.state.value.activeProfile.deliveredBlessingsMessageTemplate }
        )

        quickPresets.forEach { (label, templateProvider) ->
            val presetBtn = Button(this).apply {
                text = label
                textSize = 10f
                setOnClickListener {
                    DashPilotStateHolder.triggerManualQuickTextCopyAndAutoPaste(
                        this@FloatingBubbleService,
                        templateProvider()
                    )
                    Toast.makeText(
                        this@FloatingBubbleService,
                        "Copiado y listo para pegar en chat",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            quickTextsListContainer.addView(presetBtn)
        }

        val msgBtn = Button(this).apply {
            text = "Textos Rápidos ▾"
            textSize = 11f
            setOnClickListener {
                DashPilotStateHolder.toggleBubbleQuickTextsExpanded()
            }
        }

        val simAutoBtn = Button(this).apply {
            text = "Auto Sim: ON"
            textSize = 11f
            setOnClickListener {
                val curr = DashPilotStateHolder.state.value.simulationAutomationEnabled
                DashPilotStateHolder.setSimulationAutomationEnabled(!curr)
            }
        }

        val profBtn = Button(this).apply {
            text = "Cambiar Perfil"
            textSize = 11f
            setOnClickListener {
                val st = DashPilotStateHolder.state.value
                val nextIdx = (st.activeProfileIndex + 1) % st.profiles.size
                DashPilotStateHolder.selectProfile(nextIdx)
            }
        }

        val pauseBtn = Button(this).apply {
            text = "Pausa / Reanudar"
            textSize = 11f
            setOnClickListener {
                DashPilotStateHolder.toggleKillSwitchPause()
            }
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dpToPx(12), dpToPx(10), dpToPx(12), dpToPx(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dpToPx(18).toFloat()
                setColor(Color.parseColor("#F0090D16"))
                setStroke(4, Color.parseColor("#38BDF8"))
            }
            addView(hudTv)
            addView(summaryTv)
            addView(gateBtn)
            addView(msgBtn)
            addView(quickTextsListContainer)
            addView(simAutoBtn)
            addView(profBtn)
            addView(pauseBtn)
        }

        val rootContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(circle)
            val sideLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dpToPx(6)
            }
            addView(sideTab, sideLp)
            val panelLp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginStart = dpToPx(6)
            }
            addView(panel, panelLp)
        }

        val layoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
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

        circle.setOnTouchListener { _, event ->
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
                    windowManager.updateViewLayout(rootContainer, layoutParams)
                    publishExclusionZone()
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
                        rootContainer.visibility = View.GONE
                        BubbleExclusionZone.clear()
                    } else if (!moved) {
                        val stateNow = DashPilotStateHolder.state.value
                        val topCode = stateNow.gateRecords.firstOrNull()?.gateCode
                        if (stateNow.verdictState == BubbleVerdictState.GATE_ALERT && !topCode.isNullOrBlank() && topCode != "N/A" && stateNow.toggles.oneTapGateCopyEnabled) {
                            DashPilotStateHolder.copyGateCodeToClipboard(this, topCode)
                            DashPilotStateHolder.speak("Código $topCode copiado")
                        } else if (stateNow.toggles.bubbleExpansionEnabled) {
                            DashPilotStateHolder.toggleBubbleExpanded()
                        } else {
                            DashPilotStateHolder.toggleKillSwitchPause()
                        }
                    }
                    publishExclusionZone()
                    true
                }

                else -> false
            }
        }

        windowManager.addView(rootContainer, layoutParams)
        overlayRoot = rootContainer
        bubbleCircle = circle
        rightBadgeView = sideTab
        expandedPanel = panel
        quickTextsSubPanel = quickTextsListContainer
        hudTextView = hudTv
        summaryTextView = summaryTv
        gateButton = gateBtn
        quickMsgButton = msgBtn
        simAutoButton = simAutoBtn
        profileButton = profBtn
        params = layoutParams
        publishExclusionZone()
    }

    private fun observeState() {
        serviceScope.launch {
            DashPilotStateHolder.state.collectLatest { ui ->
                val rootContainer = overlayRoot ?: return@collectLatest
                val circle = bubbleCircle ?: return@collectLatest
                val sideTab = rightBadgeView ?: return@collectLatest
                val panel = expandedPanel ?: return@collectLatest
                val lp = params ?: return@collectLatest
                val iconTv = circle.getChildAt(0) as? TextView

                rootContainer.visibility = if (ui.bubbleVisible) View.VISIBLE else View.GONE

                val sizePx = dpToPx(ui.bubbleSizeDp)
                val circleLp = circle.layoutParams as? LinearLayout.LayoutParams
                if (circleLp != null && (circleLp.width != sizePx || circleLp.height != sizePx)) {
                    circleLp.width = sizePx
                    circleLp.height = sizePx
                    circle.layoutParams = circleLp
                }

                val isPausedOrOff = DashPilotStateHolder.isGestureSafetyPaused()
                val strokeColor = when (ui.verdictState) {
                    BubbleVerdictState.ACCEPTED_GREEN -> Color.parseColor("#22C55E")
                    BubbleVerdictState.DECLINED_RED -> Color.parseColor("#EF4444")
                    BubbleVerdictState.PAUSED_AMBER -> Color.parseColor("#F59E0B")
                    BubbleVerdictState.GATE_ALERT -> Color.parseColor("#FACC15")
                    BubbleVerdictState.IDLE_LISTENING -> if (isPausedOrOff) Color.parseColor("#F59E0B") else Color.parseColor("#22C55E")
                }

                val bg = circle.background as? GradientDrawable
                bg?.setStroke(9, strokeColor)

                when (ui.verdictState) {
                    BubbleVerdictState.ACCEPTED_GREEN -> {
                        iconTv?.text = "✓"
                        iconTv?.setTextColor(Color.parseColor("#22C55E"))
                        iconTv?.textSize = 23f
                    }

                    BubbleVerdictState.DECLINED_RED -> {
                        iconTv?.text = "✕"
                        iconTv?.setTextColor(Color.parseColor("#EF4444"))
                        iconTv?.textSize = 23f
                    }

                    BubbleVerdictState.PAUSED_AMBER -> {
                        iconTv?.text = "❚❚"
                        iconTv?.setTextColor(Color.parseColor("#FACC15"))
                        iconTv?.textSize = 17f
                    }

                    BubbleVerdictState.GATE_ALERT,
                    BubbleVerdictState.IDLE_LISTENING -> {
                        if (isPausedOrOff) {
                            iconTv?.text = "❚❚"
                            iconTv?.setTextColor(Color.parseColor("#FACC15"))
                            iconTv?.textSize = 17f
                        } else {
                            iconTv?.text = "▶"
                            iconTv?.setTextColor(Color.WHITE)
                            iconTv?.textSize = 19f
                        }
                    }
                }

                val badgeLabel = ui.rightBadgeText
                if (ui.toggles.rightBadgeEnabled && !badgeLabel.isNullOrBlank()) {
                    sideTab.text = badgeLabel
                    sideTab.visibility = View.VISIBLE
                    val tabBg = sideTab.background as? GradientDrawable
                    tabBg?.setColor(
                        if (ui.rightBadgeIsAccepted == true) {
                            Color.parseColor("#16A34A")
                        } else {
                            Color.parseColor("#DC2626")
                        }
                    )
                } else {
                    sideTab.visibility = View.GONE
                }

                panel.visibility = if (ui.bubbleExpanded && ui.toggles.bubbleExpansionEnabled) View.VISIBLE else View.GONE
                hudTextView?.visibility = if (ui.toggles.bubbleHudTelemetryEnabled && !ui.toggles.bubbleCompactPanelEnabled) View.VISIBLE else View.GONE
                hudTextView?.text = "Aceptado: $${"%.2f".format(ui.dailyAutoAcceptedEarnings)} • AR100: ${ui.rolling100ArPercent}%"

                summaryTextView?.visibility = if (ui.toggles.lastOfferSummaryEnabled && !ui.toggles.bubbleCompactPanelEnabled) View.VISIBLE else View.GONE
                summaryTextView?.text = ui.lastOfferSummaryText

                val topCode = ui.gateRecords.firstOrNull()?.gateCode
                gateButton?.visibility = if (ui.toggles.oneTapGateCopyEnabled) View.VISIBLE else View.GONE
                gateButton?.text = if (!topCode.isNullOrBlank() && topCode != "N/A") "Copiar Portón ($topCode)" else "Sin Portón"

                val showQuickBtn = ui.toggles.quickTemplatesEnabled && ui.toggles.bubbleQuickTextsButtonEnabled
                quickMsgButton?.visibility = if (showQuickBtn) View.VISIBLE else View.GONE
                quickMsgButton?.text = if (ui.bubbleQuickTextsExpanded) "Textos Rápidos ▲" else "Textos Rápidos ▾"
                quickTextsSubPanel?.visibility = if (showQuickBtn && ui.bubbleQuickTextsExpanded) View.VISIBLE else View.GONE

                simAutoButton?.text = if (ui.simulationAutomationEnabled) "Auto Sim: ON" else "Auto Sim: OFF"

                profileButton?.visibility = if (ui.toggles.quickProfileSwitchEnabled) View.VISIBLE else View.GONE
                profileButton?.text = "Perfil: ${ui.activeProfile.name}"

                windowManager.updateViewLayout(rootContainer, lp)
                publishExclusionZone()
            }
        }
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    companion object {
        const val ACTION_TOGGLE_PILOT = "com.dashpilotauto.app.action.TOGGLE_PILOT"
        const val ACTION_TOGGLE_RAIN = "com.dashpilotauto.app.action.TOGGLE_RAIN"
        const val ACTION_COPY_GATE = "com.dashpilotauto.app.action.COPY_GATE"
    }
}
