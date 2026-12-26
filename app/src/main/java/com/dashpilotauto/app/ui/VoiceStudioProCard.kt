package com.dashpilotauto.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.util.DashPilotVoiceCopilot
import com.dashpilotauto.app.voice.*
import java.util.Locale

@Composable
fun VoiceStudioProCard(initiallyExpanded: Boolean = true) {

    val context = LocalContext.current

    var config by remember(context) {
        mutableStateOf(
            VoiceProPreferences.read(context)
        )
    }

    var expanded by rememberSaveable {
        mutableStateOf(initiallyExpanded)
    }

    var status by remember {
        mutableStateOf("")
    }

    var lastPreviewMs by remember {
        mutableStateOf<Long?>(null)
    }

    val paused by AppPrefs.botPausedFlow.collectAsState()
    val active by AppPrefs.masterAppActiveFlow.collectAsState()
    val silent by AppPrefs.bubbleSilentAllFlow.collectAsState()
    val listening by VoiceCommandEngine.isListening.collectAsState()

    fun update(value: VoiceProConfig) {
        config = value
        VoiceProPreferences.save(context, value)
    }

    val phrase = remember(config) {
        VoiceBriefingEngine.build(
            config,
            payout = 12.75,
            miles = 4.2,
            minutes = 22
        )
    }

    val mayPreview =
        (paused || !active) && !silent && !listening

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surfaceVariant
        )
    ) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Voice Studio PRO",
                        style = MaterialTheme.typography.titleLarge
                    )

                    Text(
                        config.style.label,
                        color = Color(0xFF20B881),
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                TextButton(
                    onClick = { expanded = !expanded }
                ) {
                    Text(if (expanded) "Ocultar" else "Ver")
                }
            }

            if (expanded) {

                Text(
                    "Estilo de voz",
                    style = MaterialTheme.typography.titleSmall
                )

                VoiceProStyle.values()
                    .filter { it != VoiceProStyle.CUSTOM }
                    .forEach { style ->

                        Row(
                            verticalAlignment =
                                Alignment.CenterVertically
                        ) {

                            RadioButton(
                                selected = config.style == style,
                                onClick = {
                                    update(
                                        config.copy(
                                            style = style,
                                            rate = style.rate,
                                            pitch = style.pitch
                                        )
                                    )
                                }
                            )

                            Text(style.label)
                        }
                    }

                HorizontalDivider()

                Text(
                    "Velocidad: " +
                        String.format(
                            Locale.US, "%.2fx", config.rate
                        )
                )

                Slider(
                    value = config.rate,
                    onValueChange = {
                        update(
                            config.copy(
                                style = VoiceProStyle.CUSTOM,
                                rate = it
                            )
                        )
                    },
                    valueRange = 0.70f..1.35f,
                    steps = 12
                )

                Text(
                    "Tono: " +
                        String.format(
                            Locale.US, "%.2f", config.pitch
                        )
                )

                Slider(
                    value = config.pitch,
                    onValueChange = {
                        update(
                            config.copy(
                                style = VoiceProStyle.CUSTOM,
                                pitch = it
                            )
                        )
                    },
                    valueRange = 0.75f..1.25f,
                    steps = 9
                )

                HorizontalDivider()

                Text(
                    "Datos del anuncio de prueba",
                    style = MaterialTheme.typography.titleMedium
                )

                VoiceStudioToggle(
                    "Pago de la oferta",
                    config.readPay
                ) {
                    update(config.copy(readPay = it))
                }

                VoiceStudioToggle(
                    "Distancia",
                    config.readMiles
                ) {
                    update(config.copy(readMiles = it))
                }

                VoiceStudioToggle(
                    "Tiempo estimado",
                    config.readMinutes
                ) {
                    update(config.copy(readMinutes = it))
                }

                VoiceStudioToggle(
                    "Pago por milla",
                    config.readDpm
                ) {
                    update(config.copy(readDpm = it))
                }

                VoiceStudioToggle(
                    "Pago por hora estimado",
                    config.readDph
                ) {
                    update(config.copy(readDph = it))
                }

                HorizontalDivider()

                Text(
                    "Anuncio simulado",
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    phrase,
                    style = MaterialTheme.typography.bodyMedium
                )

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    enabled = mayPreview,
                    onClick = {

                        val now = SystemClock.elapsedRealtime()

                        if (!VoiceBriefingEngine.canPreview(
                                now, lastPreviewMs
                            )
                        ) {
                            status =
                                "Espera tres segundos antes de repetir."
                        } else {
                            status =
                                DashPilotVoiceCopilot.previewPro(
                                    context,
                                    phrase
                                )

                            if (status == "Anuncio enviado al motor.") {
                                lastPreviewMs = now
                            }
                        }
                    }
                ) {
                    Text("Probar voz")
                }

                if (!mayPreview) {
                    Text(
                        "Para probar la voz, pausa el piloto, " +
                            "detén el reconocimiento y desactiva el silencio.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (status.isNotBlank()) {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        update(VoiceProConfig())
                        status = "Configuración original restaurada."
                    }
                ) {
                    Text("Restaurar configuración original")
                }

                Text(
                    "La velocidad y el tono se aplican a los motores " +
                        "de voz integrados. Los datos seleccionados " +
                        "personalizan por ahora el anuncio de prueba. " +
                        "Realiza las pruebas con el vehículo estacionado.",
                    style = MaterialTheme.typography.bodySmall,
                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun VoiceStudioToggle(
    label: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f)
        )

        Switch(
            checked = checked,
            onCheckedChange = onChecked
        )
    }
}
