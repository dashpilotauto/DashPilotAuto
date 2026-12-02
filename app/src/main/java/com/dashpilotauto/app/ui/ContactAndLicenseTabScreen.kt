package com.dashpilotauto.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.licensing.LicenseGateManager
import java.net.URLEncoder

private const val CREATOR_WHATSAPP_NUMBER = "+16826831558"
private const val CREATOR_WHATSAPP_DISPLAY = "+1 682 683 1558"

@Composable
fun ContactTabScreen() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { LicenseGateManager.init(context) }

    val isPro by LicenseGateManager.isProUnlocked.collectAsState()
    val cashtag by LicenseGateManager.cashtag.collectAsState()
    val priceUsd by LicenseGateManager.oneTimePriceUsd.collectAsState()
    val licenseMsg by LicenseGateManager.lastActivationMessage.collectAsState()

    val dark = isSystemInDarkTheme()
    val titleColor = if (dark) Color.White else Color(0xE61C1C1E)
    val subColor = if (dark) Color(0xFFB0BEC5) else Color(0xFF4B5563)
    val cardBg = if (dark) Color(0xFF1C1C1E) else Color.White

    val deviceId = remember { LicenseGateManager.getDeviceId(context) }

    var senderName by remember { mutableStateOf("") }
    var messageTopic by remember { mutableStateOf("Soporte") }
    var messageDetail by remember { mutableStateOf("") }
    var copiedNotice by remember { mutableStateOf<String?>(null) }

    var cashtagEdit by remember(cashtag) { mutableStateOf(cashtag) }
    var priceEdit by remember(priceUsd) { mutableStateOf(priceUsd) }
    var activationCodeInput by remember { mutableStateOf("") }

    fun copyToClipboard(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, value))
        copiedNotice = "$label copiado: $value"
    }

    fun openWhatsAppWithText(text: String) {
        val cleanPhone = CREATOR_WHATSAPP_NUMBER.replace("+", "").replace(" ", "")
        val encoded = URLEncoder.encode(text, "UTF-8")
        val uri = Uri.parse("https://wa.me/$cleanPhone?text=$encoded")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Contacto y Soporte Directo",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Creador: Ofrank Josue Andrade Marquez (El Goldo)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                Text(
                    text = "DashPilotAuto v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Kotlin + Compose + AccessibilityService",
                    fontSize = 12.sp,
                    color = subColor
                )
                Text(
                    text = "WhatsApp: $CREATOR_WHATSAPP_DISPLAY • ID: $deviceId",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF34C759)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            openWhatsAppWithText(
                                "Hola Josue, soy ${senderName.ifBlank { "Driver" }} desde DashPilotAuto v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}, ID: $deviceId)."
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Abrir WhatsApp", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = { copyToClipboard("WhatsApp", CREATOR_WHATSAPP_DISPLAY) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copiar Número", color = titleColor)
                    }
                }

                OutlinedButton(
                    onClick = {
                        val accOk = isAccessibilityServiceEnabled(context)
                        val notifOk = areNotificationsEnabledForApp(context)
                        val ovlOk = Settings.canDrawOverlays(context)
                        val diag = buildString {
                            appendLine("*Diagnóstico DashPilotAuto*")
                            appendLine("Versión: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                            appendLine("ID Dispositivo: $deviceId")
                            appendLine("Accesibilidad: ${if (accOk) "ACTIVA" else "INACTIVA"}")
                            appendLine("Superposición Burbuja: ${if (ovlOk) "ACTIVA" else "INACTIVA"}")
                            appendLine("Notificaciones: ${if (notifOk) "ACTIVAS" else "INACTIVAS"}")
                            appendLine("Licencia: ${if (isPro) "PRO ACTIVA" else "MODO BÁSICO"}")
                        }
                        openWhatsAppWithText(diag)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enviar Diagnóstico de Sistema por WhatsApp", color = Color(0xFF0A84FF), fontWeight = FontWeight.Bold)
                }

                copiedNotice?.let {
                    Text(text = it, color = Color(0xFF34C759), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enviar Mensaje Redactado por WhatsApp",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = titleColor
                )
                OutlinedTextField(
                    value = senderName,
                    onValueChange = { senderName = it },
                    label = { Text("Tu nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Cuadrícula 2x2 para que ningún texto de categoría se corte
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(listOf("Soporte", "Error"), listOf("Sugerencia", "Licencia / Pago")).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowItems.forEach { t ->
                                val active = messageTopic == t
                                Button(
                                    onClick = { messageTopic = t },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (active) Color(0xFF0A84FF) else Color.Gray.copy(alpha = 0.2f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = t,
                                        color = if (active) Color.White else titleColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = messageDetail,
                    onValueChange = { messageDetail = it },
                    label = { Text("Detalle de soporte, error, sugerencia o comprobante") },
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val composed = buildString {
                            appendLine("*DashPilotAuto — $messageTopic*")
                            appendLine("Nombre: ${senderName.ifBlank { "No especificado" }}")
                            appendLine("Versión: v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})")
                            appendLine("ID Dispositivo: $deviceId")
                            appendLine("Detalle: ${messageDetail.ifBlank { "Solicito asistencia." }}")
                        }
                        openWhatsAppWithText(composed)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0A84FF)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enviar por WhatsApp (+1 682 683 1558)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = cardBg),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Licencia Pro • Pago Único (Cash App)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = titleColor
                    )
                    Text(
                        text = if (isPro) "ACTIVA" else "MODO BÁSICO",
                        color = if (isPro) Color(0xFF34C759) else Color(0xFFFF9F0A),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                }

                Text(
                    text = "Realiza un pago único de $$priceUsd a $cashtag en Cash App, envía tu captura o ID ($deviceId) al WhatsApp +1 682 683 1558 y pega tu código de activación.",
                    fontSize = 12.sp,
                    color = subColor
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cashtagEdit,
                        onValueChange = { cashtagEdit = it },
                        label = { Text("Cash App (\$tag)") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                    OutlinedTextField(
                        value = priceEdit,
                        onValueChange = { priceEdit = it },
                        label = { Text("Monto ($)") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { LicenseGateManager.configurePaymentInfo(context, cashtagEdit, priceEdit) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Guardar Datos", color = titleColor, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val cleanTag = cashtagEdit.trim().removePrefix("$")
                            val cashIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cash.app/\$$cleanTag")).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(cashIntent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00D632)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Abrir Cash App", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                OutlinedTextField(
                    value = activationCodeInput,
                    onValueChange = { activationCodeInput = it },
                    label = { Text("Código de activación (ej. DPA-XXXX)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { LicenseGateManager.verifyAndUnlock(context, activationCodeInput) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34C759)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Activar Licencia", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            openWhatsAppWithText(
                                "Comprobante de pago único Cash App ($cashtag • $$priceUsd) para DashPilotAuto. ID Dispositivo: $deviceId"
                            )
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Enviar Comprobante", color = titleColor, fontSize = 12.sp)
                    }
                }

                licenseMsg?.let {
                    Text(
                        text = it,
                        color = if (isPro) Color(0xFF34C759) else Color(0xFFFF9F0A),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
