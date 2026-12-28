package com.dashpilotauto.app.ui

import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.billing.AuthManager
import com.dashpilotauto.app.billing.LicenseManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun AnimatedShimmerTitle(
    text: String,
    fontSize: TextUnit = 20.sp,
    colors: List<Color> = listOf(
        Color(0xFF4ADE80),
        Color(0xFF38BDF8),
        Color(0xFFFACC15),
        Color(0xFFA78BFA),
        Color(0xFF4ADE80)
    ),
    pulse: Boolean = true,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "shimmer_title")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_shift"
    )
    val scale by transition.animateFloat(
        initialValue = 1f,
        targetValue = if (pulse) 1.025f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "title_pulse"
    )

    val brush = Brush.linearGradient(
        colors = colors,
        start = Offset(shift - 320f, 0f),
        end = Offset(shift + 320f, 120f)
    )

    Text(
        text = text,
        style = TextStyle(
            brush = brush,
            fontSize = fontSize,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp
        ),
        modifier = modifier.scale(scale)
    )
}

@Composable
fun AnimatedGlowBadge(
    label: String,
    accent: Color = Color(0xFFFACC15),
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "glow_badge")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.2.dp, accent.copy(alpha = alpha)),
        modifier = modifier
    ) {
        Text(
            text = label,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun AnimatedSeasonBanner(
    seasonTitle: String,
    rankBadge: String = "",
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "season_border")
    val glow by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "season_glow"
    )

    Surface(
        color = Color(0xFF0B1326),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = 1.4.dp,
            brush = Brush.horizontalGradient(
                listOf(
                    Color(0xFFFACC15).copy(alpha = glow),
                    Color(0xFF38BDF8).copy(alpha = glow),
                    Color(0xFF4ADE80).copy(alpha = glow)
                )
            )
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFFFACC15).copy(alpha = 0.08f),
                            Color(0xFF38BDF8).copy(alpha = 0.08f),
                            Color(0xFF4ADE80).copy(alpha = 0.08f)
                        )
                    )
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    AnimatedShimmerTitle(
                        text = "🏆 $seasonTitle",
                        fontSize = 16.sp,
                        pulse = false,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Clasificación global en vivo • Top 3",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                if (rankBadge.isNotBlank()) {
                    Surface(
                        color = Color(0xFF38BDF8).copy(alpha = 0.14f),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f))
                    ) {
                        Text(
                            text = rankBadge,
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RedeemGiftCouponCard(
    cardSurface: Color,
    primaryAccent: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by AuthManager.state.collectAsState()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var resultMsg by remember { mutableStateOf("") }
    var resultOk by remember { mutableStateOf(true) }

    Surface(
        color = cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Color(0xFFFACC15).copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AnimatedShimmerTitle(
                text = "🎟️ Canjear Cupón de Regalo",
                fontSize = 16.sp,
                pulse = false
            )
            Text(
                "Ingresa un código de tiempo gratis (minutos, horas, días, semanas o meses), diamantes, XP o boost x2.",
                color = textSecondary,
                fontSize = 12.sp
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Código (ej. VIP7DIAS)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    enabled = !busy && code.isNotBlank(),
                    onClick = {
                        busy = true
                        scope.launch {
                            val res = redeemGiftCouponApi(
                                code = code.trim().uppercase(),
                                email = auth.email,
                                username = auth.username,
                                deviceId = auth.deviceId,
                                token = auth.sessionToken
                            )
                            busy = false
                            resultOk = res.first
                            resultMsg = res.second
                            Toast.makeText(context, res.second, Toast.LENGTH_LONG).show()
                            if (res.first) {
                                code = ""
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF22C55E))
                ) {
                    Text(if (busy) "..." else "Canjear", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }

            if (resultMsg.isNotBlank()) {
                val c = if (resultOk) Color(0xFF22C55E) else Color(0xFFEF4444)
                Surface(
                    color = c.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        resultMsg,
                        color = c,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

private suspend fun redeemGiftCouponApi(
    code: String,
    email: String,
    username: String,
    deviceId: String,
    token: String
): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    runCatching {
        val body = JSONObject()
            .put("code", code)
            .put("email", email)
            .put("username", username)
            .put("deviceId", deviceId)
            .toString()
        val conn = (URL("${LicenseManager.BACKEND_BASE_URL}/redeem-coupon").openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $token")
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("Content-Type", "application/json")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val respCode = conn.responseCode
        val raw = (if (respCode in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        val json = runCatching { JSONObject(raw) }.getOrNull()
        if (respCode in 200..299) {
            true to (json?.optString("message")?.takeIf { it.isNotBlank() } ?: "¡Cupón canjeado correctamente!")
        } else {
            false to (json?.optString("error")?.takeIf { it.isNotBlank() } ?: "No se pudo canjear el cupón ($respCode).")
        }
    }.getOrElse { false to "Error de red: ${it.message}" }
}
