#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.4.2..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}342", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.4.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Corrigiendo actualización de flags en FloatingOfferBubbleService.kt..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt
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
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import kotlin.math.abs

class FloatingOfferBubbleService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var bubbleView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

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
            .setContentText("Lectura en vivo de órdenes y estado de autoclick")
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
            x = 24
            y = 220
        }
    }

    private fun attachFloatingBubble() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val params = baseLayoutParams()
        layoutParams = params

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FloatingOfferBubbleService)
            setViewTreeViewModelStoreOwner(this@FloatingOfferBubbleService)
            setViewTreeSavedStateRegistryOwner(this@FloatingOfferBubbleService)
            setContent {
                val bubbleState by AppPrefs.bubbleState.collectAsState()
                val passthrough by AppPrefs.bubbleTouchPassthrough.collectAsState()

                LaunchedEffect(passthrough) {
                    val currentParams = layoutParams
                    if (currentParams != null) {
                        currentParams.flags = if (passthrough) {
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        } else {
                            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        }
                        try {
                            windowManager?.updateViewLayout(this@apply, currentParams)
                        } catch (_: Exception) {}
                    }
                }

                FloatingBubbleOverlayContent(
                    state = bubbleState,
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onForceScan = { AppPrefs.requestImmediateScan() },
                    onCloseBubble = { stopSelf() }
                )
            }
        }

        var lastRawX = 0f
        var lastRawY = 0f
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - lastRawX
                    val dy = event.rawY - lastRawY
                    if (abs(dx) > 4f || abs(dy) > 4f) {
                        lastRawX = event.rawX
                        lastRawY = event.rawY
                        val currentParams = layoutParams
                        if (currentParams != null) {
                            currentParams.x = (currentParams.x + dx.toInt()).coerceAtLeast(0)
                            currentParams.y = (currentParams.y + dy.toInt()).coerceAtLeast(0)
                            try {
                                windowManager?.updateViewLayout(v, currentParams)
                            } catch (_: Exception) {}
                        }
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        bubbleView = view
        try {
            windowManager?.addView(view, params)
        } catch (_: Exception) {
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
private fun FloatingBubbleOverlayContent(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    onToggleExpand: () -> Unit,
    onForceScan: () -> Unit,
    onCloseBubble: () -> Unit
) {
    val badgeColor = when {
        state.verdict.contains("ACEPT", true) -> Color(0xFF16A34A)
        state.verdict.contains("RECHAZ", true) -> Color(0xFFDC2626)
        else -> Color(0xFF2563EB)
    }

    if (!state.expanded) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xF0111827))
                .border(1.5.dp, badgeColor, RoundedCornerShape(18.dp))
                .clickable { onToggleExpand() }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(badgeColor))
            Text(
                text = if (state.hasOffer) "$${"%.2f".format(state.payout)} • ${state.verdict}" else "DP • ${state.phase}",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Black
            )
            Icon(Icons.Rounded.ExpandMore, contentDescription = "Abrir menú", tint = Color.White, modifier = Modifier.size(16.dp))
        }
    } else {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xF5111827)),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .width(290.dp)
                .border(1.5.dp, badgeColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(badgeColor))
                        Text("${state.phase} • ${state.verdict}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Leer orden",
                            tint = Color(0xFF60A5FA),
                            modifier = Modifier.size(20.dp).clickable { onForceScan() }
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandLess,
                            contentDescription = "Minimizar",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp).clickable { onToggleExpand() }
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Ocultar burbuja",
                            tint = Color(0xFFF87171),
                            modifier = Modifier.size(20.dp).clickable { onCloseBubble() }
                        )
                    }
                }
                HorizontalDivider(color = Color(0xFF1F2937))
                Text("Tienda: ${state.merchant}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
                Text("Dir: ${state.address}", color = Color(0xFFD1D5DB), fontSize = 11.sp, maxLines = 2)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("$${"%.2f".format(state.payout)}", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 12.sp)
                    Text("${"%.1f".format(state.miles)} mi", color = Color(0xFF93C5FD), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("${state.minutes} min", color = Color(0xFFFBBF24), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Text(state.statusSummary, color = Color(0xFFE5E7EB), fontSize = 11.sp)
            }
        }
    }
}
KTEOF

log_green "[3/3] Compilando APK v3.4.2 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FIX v3.4.2: Resolved WindowManager.LayoutParams flags update in FloatingOfferBubbleService" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.4.2 COMPILADO"
log_green "=========================================================="
