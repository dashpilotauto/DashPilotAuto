package com.dashpilotauto.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.engine.SamsungOneUiWatchdog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Locale

data class OnboardingStep222(
    val id: String,
    val iconKey: String,
    val titleEs: String,
    val titleEn: String,
    val bodyEs: String,
    val bodyEn: String
)

data class OnboardingUxConfig222(
    val enabled: Boolean = true,
    val tourVersion: Int = 1,
    val welcomeTitleEs: String = "Domina tus turnos con DashPilotAuto",
    val welcomeTitleEn: String = "Master your shifts with DashPilotAuto",
    val steps: List<OnboardingStep222> = DEFAULT_STEPS,
    val tabBadges: Map<String, String> = DEFAULT_BADGES
) {
    companion object {
        val DEFAULT_STEPS = listOf(
            OnboardingStep222("welcome", "rocket", "Configura tu meta diaria", "Set your daily goal", "Define cuánto quieres ganar hoy y deja que la burbuja calcule tu $/hr y $/mi real.", "Set your daily earnings target and let the bubble compute real $/hr and $/mi."),
            OnboardingStep222("permissions", "shield", "Activa los 3 permisos obligatorios", "Enable the 3 required permissions", "Accesibilidad, Burbuja flotante y Batería sin restricciones mantienen el radar activo.", "Accessibility, Floating Bubble, and Unrestricted Battery keep the radar alive."),
            OnboardingStep222("filters", "tune", "Ajusta tus filtros clave", "Tune your key filters", "Elige un perfil base de $/mi y pago mínimo antes de salir a calle.", "Choose a base $/mi and min payout profile before going online."),
            OnboardingStep222("practice", "bolt", "Prueba una oferta simulada", "Try a simulated offer", "Evalúa una oferta de práctica y observa el veredicto más la alerta de bebidas/frágiles.", "Evaluate a sample offer and see the verdict plus fragile-item alert."),
            OnboardingStep222("wallet", "wallet", "Wallet, DashPass y Clanes", "Wallet, DashPass & Clans", "Recarga saldo, guarda pases 12h/48h, desbloquea temas exclusivos y compite en equipo.", "Top up credit, store 12h/48h passes, unlock themes, and compete with your clan.")
        )
        val DEFAULT_BADGES = mapOf(
            "PERMISSIONS" to "OBLIGATORIO",
            "FILTERS" to "ESENCIAL",
            "BUBBLE" to "ESENCIAL",
            "PROTECTION" to "RECOMENDADO",
            "WALLET" to "NUEVO",
            "THEMES" to "PRO",
            "RANKED" to "COMPITE"
        )
    }
}

data class PermissionsSnapshot222(
    val overlayOk: Boolean = false,
    val accessibilityOk: Boolean = false,
    val batteryOk: Boolean = true
) {
    val allOk: Boolean get() = overlayOk && accessibilityOk && batteryOk
    val missingCount: Int get() = listOf(overlayOk, accessibilityOk, batteryOk).count { !it }
}

object OnboardingUxManager222 {
    private const val PREFS = "dp_onboarding_ux_222"
    private const val KEY_CACHED_JSON = "cached_ux_json"
    private const val KEY_COMPLETED_VER = "completed_tour_ver"
    private const val KEY_DISMISSED_COACH = "dismissed_coachmarks"

    private val _config = MutableStateFlow(OnboardingUxConfig222())
    val config: StateFlow<OnboardingUxConfig222> = _config.asStateFlow()

    private val _manualOpenSignal = MutableStateFlow(0)
    val manualOpenSignal: StateFlow<Int> = _manualOpenSignal.asStateFlow()

    private val _completedVersion = MutableStateFlow(0)
    val completedVersion: StateFlow<Int> = _completedVersion.asStateFlow()

    private val _dismissedCoachmarks = MutableStateFlow<Set<String>>(emptySet())
    val dismissedCoachmarks: StateFlow<Set<String>> = _dismissedCoachmarks.asStateFlow()

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = p.getString(KEY_CACHED_JSON, null)
        if (!raw.isNullOrBlank()) {
            runCatching { _config.value = parseConfigJson(JSONObject(raw)) }
        }
        _completedVersion.value = p.getInt(KEY_COMPLETED_VER, 0)
        _dismissedCoachmarks.value = p.getStringSet(KEY_DISMISSED_COACH, emptySet()).orEmpty()
    }

    fun updateFromJson(obj: JSONObject?, context: Context? = null) {
        if (obj == null) return
        val parsed = parseConfigJson(obj)
        _config.value = parsed
        context?.applicationContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putString(KEY_CACHED_JSON, obj.toString())?.apply()
    }

    fun normalizeConfig(
        enabled: Boolean = true,
        tourVersion: Int = 1,
        welcomeTitleEs: String = "",
        welcomeTitleEn: String = "",
        steps: List<OnboardingStep222> = emptyList(),
        rawBadges: Map<String, String> = emptyMap()
    ): OnboardingUxConfig222 {
        val badges = OnboardingUxConfig222.DEFAULT_BADGES.toMutableMap()
        rawBadges.forEach { (k, v) ->
            val clean = v.trim()
            if (clean.isNotBlank()) badges[k.uppercase(Locale.US)] = clean
        }
        return OnboardingUxConfig222(
            enabled = enabled,
            tourVersion = tourVersion.coerceIn(1, 999),
            welcomeTitleEs = welcomeTitleEs.ifBlank { OnboardingUxConfig222().welcomeTitleEs },
            welcomeTitleEn = welcomeTitleEn.ifBlank { OnboardingUxConfig222().welcomeTitleEn },
            steps = steps.ifEmpty { OnboardingUxConfig222.DEFAULT_STEPS },
            tabBadges = badges
        )
    }

    fun parseConfigJson(obj: JSONObject): OnboardingUxConfig222 {
        val stepsArr = obj.optJSONArray("steps")
        val steps = mutableListOf<OnboardingStep222>()
        if (stepsArr != null) {
            for (i in 0 until stepsArr.length()) {
                val s = stepsArr.optJSONObject(i) ?: continue
                steps.add(
                    OnboardingStep222(
                        id = s.optString("id", "step_$i"),
                        iconKey = s.optString("icon", "bolt"),
                        titleEs = s.optString("titleEs", "Paso ${i + 1}"),
                        titleEn = s.optString("titleEn", "Step ${i + 1}"),
                        bodyEs = s.optString("bodyEs", ""),
                        bodyEn = s.optString("bodyEn", "")
                    )
                )
            }
        }
        val badgesObj = obj.optJSONObject("tabBadges")
        val rawBadges = mutableMapOf<String, String>()
        if (badgesObj != null) {
            val keys = badgesObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                rawBadges[k] = badgesObj.optString(k, "")
            }
        }
        return normalizeConfig(
            enabled = obj.optBoolean("enabled", true),
            tourVersion = obj.optInt("tourVersion", 1),
            welcomeTitleEs = obj.optString("welcomeTitleEs", ""),
            welcomeTitleEn = obj.optString("welcomeTitleEn", ""),
            steps = steps,
            rawBadges = rawBadges
        )
    }

    fun shouldAutoShow(completedVer: Int, cfg: OnboardingUxConfig222): Boolean {
        return cfg.enabled && completedVer < cfg.tourVersion
    }

    fun markCompleted(context: Context) {
        val v = _config.value.tourVersion
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putInt(KEY_COMPLETED_VER, v).apply()
        _completedVersion.value = v
    }

    fun requestOpenTutorial() {
        _manualOpenSignal.value += 1
    }

    fun dismissCoachmark(context: Context, pageKey: String) {
        val next = _dismissedCoachmarks.value + pageKey
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putStringSet(KEY_DISMISSED_COACH, next).apply()
        _dismissedCoachmarks.value = next
    }

    fun isEnglish(locale: Locale = Locale.getDefault()): Boolean =
        locale.language.equals("en", ignoreCase = true)

    fun badgeForPage(pageKey: String, permissions: PermissionsSnapshot222): String? {
        if (pageKey.equals("PERMISSIONS", ignoreCase = true)) {
            return if (permissions.allOk) "LISTO" else "OBLIGATORIO"
        }
        return _config.value.tabBadges[pageKey.uppercase(Locale.US)]
    }

    fun checkPermissions(context: Context): PermissionsSnapshot222 {
        val overlayOk = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true
        }.getOrDefault(true)
        val accOk = runCatching {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            enabled.contains(context.packageName, ignoreCase = true)
        }.getOrDefault(false)
        val batOk = SamsungOneUiWatchdog.isIgnoringBatteryOptimizations(context)
        return PermissionsSnapshot222(overlayOk, accOk, batOk)
    }

    fun openOverlaySettings(context: Context) {
        runCatching {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    fun coachmarkCopy(pageKey: String): Pair<String, String>? = when (pageKey.uppercase(Locale.US)) {
        "PERMISSIONS" -> "Permisos obligatorios" to "Activa Accesibilidad, Burbuja Flotante y Batería sin restricciones para que Android no detenga el radar."
        "FILTERS" -> "Reglas inteligentes" to "Define aquí tu mínimo $/mi, pago mínimo y distancia máxima. La burbuja evaluará cada oferta al instante."
        "BUBBLE" -> "Burbuja y HUD flotante" to "Personaliza tamaño, auto-ocultado y diseño de la burbuja que verás encima de tus apps de reparto."
        "WALLET" -> "Wallet, Tienda y Pases" to "Recarga con Stripe, compra DashPass PRO o pases 12h/48h en tu Bóveda y transfiere DP Tokens con PIN."
        "PROTECTION" -> "Protección en calle PRO" to "Activa alertas habladas de bebidas/sopas, bloqueo CrossAppMutex Multi-App y Watchdog Samsung One UI."
        "RANKED" -> "Compite y sube niveles" to "Participa en Ranked, Clanes con chat y duelos 1v1, Weekend Blitz y tu DashPass de 25 niveles."
        "THEMES" -> "Estudio de Apariencia" to "Elige tu paleta, activa animaciones fijas en títulos o equipa temas VIP desbloqueados en la Tienda."
        else -> null
    }
}

@Composable
fun TabCoachmarkBanner222(
    pageKey: String,
    palette: ResolvedVisualPalette222
) {
    val context = LocalContext.current
    val dismissed by OnboardingUxManager222.dismissedCoachmarks.collectAsState()
    if (pageKey in dismissed) return
    val copy = OnboardingUxManager222.coachmarkCopy(pageKey) ?: return

    Surface(
        color = palette.elevatedSurface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.secondaryAccent.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(Icons.Rounded.School, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(copy.first, color = palette.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                Text(copy.second, color = palette.textSecondary, fontSize = 11.sp)
            }
            TextButton(
                onClick = { OnboardingUxManager222.dismissCoachmark(context, pageKey) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text("Entendido ✓", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun HomeOnboardingReadinessCard222(
    palette: ResolvedVisualPalette222,
    permissions: PermissionsSnapshot222,
    onOpenPermissions: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenTutorial: () -> Unit
) {
    val accent = if (permissions.allOk) Color(0xFF22C55E) else Color(0xFFF59E0B)
    Surface(
        color = Color.Transparent,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(listOf(palette.cardSurface, palette.elevatedSurface)),
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icon(
                        if (permissions.allOk) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        if (permissions.allOk) "Listo para salir a calle" else "Faltan ${permissions.missingCount} permisos obligatorios",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                }
                TextButton(
                    onClick = onOpenTutorial,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("🎓 Guía", color = palette.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PermMiniPill("Burbuja", permissions.overlayOk, Modifier.weight(1f))
                PermMiniPill("Accesib.", permissions.accessibilityOk, Modifier.weight(1f))
                PermMiniPill("Batería", permissions.batteryOk, Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!permissions.allOk) {
                    Button(
                        onClick = onOpenPermissions,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Activar permisos", color = Color(0xFF111827), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
                OutlinedButton(
                    onClick = onOpenWallet,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(vertical = 7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.AccountBalanceWallet, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Wallet & Tienda", color = palette.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun PermMiniPill(label: String, ok: Boolean, modifier: Modifier = Modifier) {
    val c = if (ok) Color(0xFF22C55E) else Color(0xFFEF4444)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.copy(alpha = 0.14f))
            .border(1.dp, c.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, contentDescription = null, tint = c, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, color = c, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
    }
}

@Composable
fun OnboardingTourDialog222(
    palette: ResolvedVisualPalette222,
    onDismiss: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onNavigateWallet: () -> Unit,
    onNavigateFilters: () -> Unit
) {
    val context = LocalContext.current
    val cfg by OnboardingUxManager222.config.collectAsState()
    val en = OnboardingUxManager222.isEnglish()
    val steps = cfg.steps.ifEmpty { OnboardingUxConfig222.DEFAULT_STEPS }

    var stepIndex by remember { mutableIntStateOf(0) }
    var selectedGoal by remember { mutableIntStateOf(AppPrefs.getDailyEarningsGoal(context).toInt().coerceAtLeast(100)) }
    var permSnap by remember { mutableStateOf(OnboardingUxManager222.checkPermissions(context)) }
    var filterProfile by remember { mutableStateOf("Equilibrado ($1.50/mi)") }
    var sampleEvaluated by remember { mutableStateOf(false) }

    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    val title = if (en) step.titleEn else step.titleEs
    val body = if (en) step.bodyEn else step.bodyEs

    Dialog(
        onDismissRequest = {
            OnboardingUxManager222.markCompleted(context)
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.cardSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, palette.secondaryAccent.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.School, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(22.dp))
                        Text(
                            "Paso ${stepIndex + 1} de ${steps.size}",
                            color = palette.secondaryAccent,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = {
                        OnboardingUxManager222.markCompleted(context)
                        onDismiss()
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar", tint = palette.textSecondary)
                    }
                }

                // Barra de progreso
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for (i in steps.indices) {
                        Box(
                            Modifier
                                .weight(1f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (i <= stepIndex) palette.secondaryAccent else palette.elevatedSurface)
                        )
                    }
                }

                if (stepIndex == 0) {
                    Text(
                        if (en) cfg.welcomeTitleEn else cfg.welcomeTitleEs,
                        color = palette.secondaryAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                FixedAnimatedTitle222(
                    text = title,
                    palette = palette,
                    fx = TitleFxStyle222.SHIMMER_METALLIC,
                    fontSize = 20.sp
                )
                Text(body, color = palette.textSecondary, fontSize = 13.sp)

                // Contenido interactivo según paso
                when (step.id) {
                    "welcome" -> {
                        Text("Meta diaria de ganancias:", color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(100, 150, 200, 250, 300).forEach { goal ->
                                val sel = selectedGoal == goal
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) palette.secondaryAccent else palette.elevatedSurface)
                                        .clickable {
                                            selectedGoal = goal
                                            AppPrefs.setDailyEarningsGoal(context, goal.toDouble())
                                        }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "$$goal",
                                        color = if (sel) Color(0xFF04111F) else palette.textPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                    "permissions" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TourPermRow("1. Burbuja Flotante (Overlay)", permSnap.overlayOk, palette) {
                                OnboardingUxManager222.openOverlaySettings(context)
                            }
                            TourPermRow("2. Servicio de Accesibilidad", permSnap.accessibilityOk, palette) {
                                onOpenAccessibilitySettings()
                            }
                            TourPermRow("3. Batería Sin Restricciones", permSnap.batteryOk, palette) {
                                SamsungOneUiWatchdog.openBatterySettings(context)
                            }
                            OutlinedButton(
                                onClick = { permSnap = OnboardingUxManager222.checkPermissions(context) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Verificar permisos ahora", color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    "filters" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf(
                                "Conservador ($2.00/mi)" to "Ideal para horas pico y poco kilometraje.",
                                "Equilibrado ($1.50/mi)" to "Balance sólido entre volumen y ganancia neta.",
                                "Alto Volumen ($1.20/mi)" to "Máxima continuidad en horarios tranquilos."
                            ).forEach { (name, desc) ->
                                val sel = filterProfile == name
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) palette.primaryAccent.copy(alpha = 0.2f) else palette.elevatedSurface)
                                        .border(1.dp, if (sel) palette.secondaryAccent else palette.borderColor.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                                        .clickable { filterProfile = name }
                                        .padding(11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(9.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(name, color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(desc, color = palette.textSecondary, fontSize = 11.sp)
                                    }
                                    if (sel) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Color(0xFF22C55E), modifier = Modifier.size(18.dp))
                                }
                            }
                            TextButton(onClick = {
                                OnboardingUxManager222.markCompleted(context)
                                onDismiss()
                                onNavigateFilters()
                            }) {
                                Text("Personalizar reglas exactas en Filtros →", color = palette.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    "practice" -> {
                        Surface(
                            color = palette.elevatedSurface,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, if (sampleEvaluated) Color(0xFF22C55E) else palette.borderColor),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Oferta de Práctica", color = palette.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("$14.50 • 5.2 mi • 18 min", color = palette.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                                }
                                Text("Artículos detectados: 1x Combo Burger, 2x Large Soda Drink", color = palette.textSecondary, fontSize = 11.sp)
                                if (!sampleEvaluated) {
                                    Button(
                                        onClick = { sampleEvaluated = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = palette.secondaryAccent),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = Color(0xFF04111F), modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Evaluar Oferta de Prueba", color = Color(0xFF04111F), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
                                    }
                                } else {
                                    Text("✓ VEREDICTO: ACEPTAR ($2.79/mi · $48.33/hr)", color = Color(0xFF22C55E), fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                                    Text("⚠️ Alerta en recogida: Revisa bebidas (portavasos).", color = Color(0xFFF59E0B), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            listOf(
                                Icons.Rounded.AccountBalanceWallet to "Wallet & Tienda: recarga con Stripe, guarda pases 12h/48h y compra DashPass PRO.",
                                Icons.Rounded.Shield to "Protección: alertas de bebidas, CrossAppMutex Multi-App y Watchdog Samsung.",
                                Icons.Rounded.AutoAwesome to "Apariencia: 8 paletas + Temas VIP y títulos con animación fija."
                            ).forEach { (ico, txt) ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(ico, contentDescription = null, tint = palette.secondaryAccent, modifier = Modifier.size(18.dp))
                                    Text(txt, color = palette.textPrimary, fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    OnboardingUxManager222.markCompleted(context)
                                    onDismiss()
                                    onNavigateWallet()
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Explorar Wallet & Tienda →", color = palette.secondaryAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Controles de navegación
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (stepIndex > 0) {
                        OutlinedButton(
                            onClick = { stepIndex -= 1 },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Anterior", color = palette.textPrimary, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        TextButton(
                            onClick = {
                                OnboardingUxManager222.markCompleted(context)
                                onDismiss()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Omitir", color = palette.textSecondary, fontWeight = FontWeight.Bold)
                        }
                    }
                    Button(
                        onClick = {
                            if (stepIndex < steps.lastIndex) {
                                stepIndex += 1
                                if (steps[stepIndex].id == "permissions") {
                                    permSnap = OnboardingUxManager222.checkPermissions(context)
                                }
                            } else {
                                OnboardingUxManager222.markCompleted(context)
                                onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text(
                            if (stepIndex < steps.lastIndex) "Siguiente →" else "¡Empezar!",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TourPermRow(
    label: String,
    ok: Boolean,
    palette: ResolvedVisualPalette222,
    onAction: () -> Unit
) {
    val c = if (ok) Color(0xFF22C55E) else Color(0xFFEF4444)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.elevatedSurface)
            .border(1.dp, c.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
            .padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning, contentDescription = null, tint = c, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, color = palette.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        if (ok) {
            Text("Listo", color = c, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
        } else {
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Text("Activar", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
