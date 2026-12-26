package com.dashpilotauto.app.billing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.unit.sp

@Composable
fun AuthScreen(scrollable: Boolean = true) {
    val context = LocalContext.current
    val auth by AuthManager.state.collectAsState()
    var isRegisterMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        AuthManager.init(context)
    }

    val cardBg = Color(0xFF111827)
    val borderColor = Color(0xFF1F2937)
    val accent = Color(0xFF22C55E)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (scrollable) it.verticalScroll(rememberScrollState()) else it }
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Cuenta DashPilotAuto",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        if (auth.isLoggedIn) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg, RoundedCornerShape(16.dp))
                    .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Sesión activa", color = accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (auth.name.isNotBlank()) {
                    Text("Nombre: ${auth.name}", color = Color.White, fontSize = 15.sp)
                }
                Text("Correo: ${auth.email}", color = Color.White, fontSize = 15.sp)
                Text("ID Dispositivo: ${auth.deviceId}", color = Color(0xFF9CA3AF), fontSize = 12.sp)

                Spacer(Modifier.height(6.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { LicenseManager.refreshFromServer(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sincronizar", color = Color.White)
                    }
                    OutlinedButton(
                        onClick = { AuthManager.logout(context) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cerrar sesión", color = Color(0xFFF87171))
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { isRegisterMode = false },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (!isRegisterMode) accent else Color(0xFF1F2937)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Iniciar Sesión",
                        color = if (!isRegisterMode) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = { isRegisterMode = true },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRegisterMode) accent else Color(0xFF1F2937)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        "Crear Cuenta",
                        color = if (isRegisterMode) Color.Black else Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cardBg, RoundedCornerShape(16.dp))
                    .border(1.dp, borderColor, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isRegisterMode) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nombre") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Teléfono (opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Correo electrónico") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Contraseña") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        if (isRegisterMode) {
                            AuthManager.register(context, email, password, name, phone)
                        } else {
                            AuthManager.login(context, email, password)
                        }
                    },
                    enabled = !auth.isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (auth.isLoading) {
                        CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp)
                    } else {
                        Text(
                            text = if (isRegisterMode) "Registrarme" else "Entrar",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        }


        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                val msg = Uri.encode("Hola, necesito ayuda con mi cuenta en DashPilotAuto.")
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/16826831558?text=$msg"))
                context.startActivity(intent)
            },
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("¿Problemas? Ayuda por WhatsApp", color = Color(0xFF25D366), fontWeight = FontWeight.Bold)
        }

        auth.error?.let {
            Text(text = it, color = Color(0xFFF87171), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        auth.successMessage?.let {
            Text(text = it, color = accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}
