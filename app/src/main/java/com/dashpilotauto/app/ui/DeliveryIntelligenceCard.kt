package com.dashpilotauto.app.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.dashpilotauto.app.engine.*
import kotlinx.coroutines.delay

@Composable
fun DeliveryIntelligenceCard() {

    val sample by DeliveryStageRuntime.sample.collectAsState()

    var expanded by rememberSaveable {
        mutableStateOf(false)
    }

    var menuOpen by remember {
        mutableStateOf(false)
    }

    var index by rememberSaveable {
        mutableIntStateOf(0)
    }

    var simulated by remember {
        mutableStateOf<DeliveryStageObservation?>(null)
    }

    var nowMs by remember {
        mutableLongStateOf(SystemClock.elapsedRealtime())
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            while (true) {
                nowMs = SystemClock.elapsedRealtime()
                delay(1000)
            }
        }
    }

    val examples = listOf(
        "Llegada al restaurante" to
            listOf("Llegaste a la tienda", "Mensaje"),
        "Esperando pedido" to
            listOf("Pedido en preparacion", "Mensaje"),
        "Pedido recogido" to
            listOf("Pickup confirmed", "Message"),
        "En camino" to
            listOf("En camino al cliente", "Chat"),
        "Codigo de acceso" to
            listOf("Access code required", "Message"),
        "Problema de ubicacion" to
            listOf("Location issue reported", "Message"),
        "Entrega completada" to
            listOf("Delivery completed"),
        "Llegada al destino" to
            listOf("Llegaste al destino", "Mensaje"),
        "Boton de confirmar recogida" to
            listOf("Confirm pickup", "Message"),
        "Pantalla de oferta" to
            listOf("Accept", "Decline", "Message"),
        "Estados contradictorios" to
            listOf("Pickup confirmed", "Delivery completed")
    )

    val current = sample

    val fresh = current != null &&
        nowMs >= current.observedAtMs &&
        nowMs - current.observedAtMs <= 15000L

    Card(modifier = Modifier.fillMaxWidth()) {

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Delivery Intelligence PRO",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium
                )

                TextButton(
                    onClick = {
                        nowMs = SystemClock.elapsedRealtime()
                        expanded = !expanded
                    }
                ) {
                    Text(if (expanded) "Ocultar" else "Ver")
                }
            }

            if (expanded) {

                Text(
                    "Observacion del servicio",
                    style = MaterialTheme.typography.titleSmall
                )

                Text(
                    if (fresh) {
                        current?.observation?.stage?.label
                            ?: "Sin datos"
                    } else {
                        "Sin observacion reciente"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )

                Text(
                    "Origen: " +
                        (current?.source ?: "Sin datos")
                )

                Text(
                    if (!fresh) {
                        "Chat: sin observacion reciente"
                    } else if (
                        current?.observation?.chatHint == true
                    ) {
                        "Chat: indicio textual detectado"
                    } else {
                        "Chat: no detectado"
                    }
                )

                if (fresh &&
                    current?.observation?.ambiguous == true
                ) {
                    Text(
                        "Contexto contradictorio",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                HorizontalDivider()

                Text(
                    "Simulador de etapas",
                    style = MaterialTheme.typography.titleMedium
                )

                Box {

                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { menuOpen = true }
                    ) {
                        Text(examples[index].first)
                    }

                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false }
                    ) {

                        examples.forEachIndexed { i, example ->
                            DropdownMenuItem(
                                text = { Text(example.first) },
                                onClick = {
                                    index = i
                                    simulated = null
                                    menuOpen = false
                                }
                            )
                        }
                    }
                }

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        simulated =
                            DeliveryStageDetectionEngine.detect(
                                examples[index].second
                            )
                    }
                ) {
                    Text("Simular deteccion")
                }

                simulated?.let { result ->

                    Text(
                        "Resultado: ${result.stage.label}"
                    )

                    Text(
                        if (result.chatHint) {
                            "Indicio de chat detectado"
                        } else {
                            "Sin indicio de chat"
                        }
                    )

                    if (result.ambiguous) {
                        Text(
                            "Etapas contradictorias",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                Text(
                    "Monitor de lectura y simulacion. " +
                        "No confirma destinatarios ni envia mensajes.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
