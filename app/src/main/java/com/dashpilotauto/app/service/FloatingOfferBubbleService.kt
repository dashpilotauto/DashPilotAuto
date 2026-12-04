package com.dashpilotauto.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.dashpilotauto.app.data.AppPrefs

class FloatingOfferBubbleService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var bubbleView: ComposeView? = null
    private var bubbleLayoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        if (!Settings.canDrawOverlays(this)) {
            AppPrefs.setBubbleEnabled(applicationContext, false)
            stopSelf()
            return
        }

        AppPrefs.setBubbleEnabled(applicationContext, true)
        startForegroundBubbleNotification()
        attachFloatingBubble()
    }

    private fun startForegroundBubbleNotification() {
        val channelId = "dashpilot_floating_bubble"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(channelId, "Burbuja Flotante DashPilot", NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, channelId)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setContentTitle("DashPilotAuto Burbuja Activa")
            .setContentText("Arrastra para mover • Despliega a la derecha sin bloquear toques")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .build()
        startForeground(4041, notification)
    }

    private fun baseLayoutParams(): WindowManager.LayoutParams {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 16
            y = 320
        }
    }

    private fun applyTouchPassthrough(passthrough: Boolean) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        params.flags = if (passthrough) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        }
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (_: Exception) {}
    }

    private fun moveBubbleBy(dx: Float, dy: Float) {
        val params = bubbleLayoutParams ?: return
        val view = bubbleView ?: return
        params.x = (params.x + dx.toInt()).coerceIn(0, 900)
        params.y = (params.y + dy.toInt()).coerceIn(40, 2100)
        try {
            windowManager?.updateViewLayout(view, params)
        } catch (_: Exception) {}
    }

    private fun attachFloatingBubble() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = baseLayoutParams()
        bubbleLayoutParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingOfferBubbleService)
            setViewTreeViewModelStoreOwner(this@FloatingOfferBubbleService)
            setViewTreeSavedStateRegistryOwner(this@FloatingOfferBubbleService)
            setContent {
                val bubbleState by AppPrefs.bubbleState.collectAsState()
                val passthrough by AppPrefs.bubbleTouchPassthrough.collectAsState()

                LaunchedEffect(passthrough) {
                    applyTouchPassthrough(passthrough)
                }

                RightBannerBubbleOverlay(
                    state = bubbleState,
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onMinimize = { AppPrefs.setBubbleExpanded(false) },
                    onForceScan = { AppPrefs.requestImmediateScan() },
                    onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(applicationContext) },
                    onDisableBubble = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    },
                    onDrag = { dx, dy -> moveBubbleBy(dx, dy) }
                )
            }
        }

        // Respaldo táctil directo en la ventana para mover en cualquier punto
        var startX = 0f
        var startY = 0f
        var dragging = false
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    dragging = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (dragging || kotlin.math.hypot(dx, dy) > 10f) {
                        dragging = true
                        startX = event.rawX
                        startY = event.rawY
                        moveBubbleBy(dx, dy)
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasDragging = dragging
                    dragging = false
                    wasDragging
                }
                else -> false
            }
        }

        bubbleView = view
        try {
            windowManager?.addView(view, params)
        } catch (_: Exception) {
            AppPrefs.setBubbleEnabled(applicationContext, false)
            stopSelf()
        }
    }

    override fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        try {
            bubbleView?.let { windowManager?.removeView(it) }
        } catch (_: Exception) {}
        super.onDestroy()
    }
}

@Composable
private fun RightBannerBubbleOverlay(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onForceScan: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onDisableBubble: () -> Unit,
    onDrag: (Float, Float) -> Unit
) {
    val accent = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.pointerInput(Unit) {
            detectDragGestures { change, dragAmount ->
                change.consume()
                onDrag(dragAmount.x, dragAmount.y)
            }
        }
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xF2111827))
                .border(1.5.dp, accent, RoundedCornerShape(20.dp))
                .clickable { onToggleExpand() }
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(accent))
            Text(
                text = if (state.hasOffer && state.payout > 0.0) "$${"%.2f".format(state.payout)}" else "DP",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Icon(
                imageVector = if (state.expanded) Icons.Rounded.KeyboardArrowLeft else Icons.Rounded.ChevronRight,
                contentDescription = if (state.expanded) "Minimizar" else "Expandir",
                tint = Color.White,
                modifier = Modifier.size(16.dp)
            )
        }

        AnimatedVisibility(
            visible = state.expanded,
            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xF5111827)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .width(268.dp)
                    .border(1.5.dp, accent, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.phase} • ${state.verdict}",
                            color = accent,
                            fontWeight = FontWeight.Black,
                            fontSize = 11.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Guardar lectura",
                                tint = Color(0xFF4ADE80),
                                modifier = Modifier.size(18.dp).clickable { onSaveSnapshot() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Leer orden",
                                tint = Color(0xFF60A5FA),
                                modifier = Modifier.size(18.dp).clickable { onForceScan() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Minimizar",
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(18.dp).clickable { onMinimize() }
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Desactivar burbuja",
                                tint = Color(0xFFF87171),
                                modifier = Modifier.size(18.dp).clickable { onDisableBubble() }
                            )
                        }
                    }
                    Text(state.merchant, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                    Text(state.address, color = Color(0xFFD1D5DB), fontSize = 10.sp, maxLines = 1)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("$${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 11.sp)
                        Text("${"%.1f".format(state.miles)} mi", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text("${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Text(state.statusSummary, color = Color(0xFFE5E7EB), fontSize = 10.sp, maxLines = 2)
                }
            }
        }
    }
}
