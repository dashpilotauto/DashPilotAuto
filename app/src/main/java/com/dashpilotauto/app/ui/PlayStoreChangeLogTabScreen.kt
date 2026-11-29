package com.dashpilotauto.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.BuildConfig
import com.dashpilotauto.app.theme.DesignSystemThemeEngine

data class PlayStoreReleaseNoteItem(
    val versionName: String,
    val buildNumber: Int,
    val releaseDate: String,
    val headline: String,
    val summaryParagraph: String,
    val bulletChanges: List<String>,
    val isCurrentRelease: Boolean = false
)

object DashPilotPlayStoreReleaseCatalog {
    fun getAllReleases(): List<PlayStoreReleaseNoteItem> = listOf(
        PlayStoreReleaseNoteItem(
            versionName = BuildConfig.VERSION_NAME,
            buildNumber = BuildConfig.VERSION_CODE,
            releaseDate = "29 nov 2026",
            headline = "ChangeLog estilo Play Store y Laboratorio Individual en Simulación DD",
            summaryParagraph = "Esta actualización incorpora un registro de novedades independiente por versión al estilo Google Play Store y un laboratorio completo dentro de Simulación DD para probar por separado Auto-Aceptar, Auto-Rechazar, Comandos de Voz y Textos Rápidos con temporizador configurable.",
            bulletChanges = listOf(
                "ChangeLog estilo Play Store: Ficha destacada para la versión actual e historial desplegable independiente con las mejoras reales de cada versión anterior.",
                "Temporizador configurable de orden en Simulación DD (3s a 45s) con cuenta regresiva en vivo y regla de vencimiento.",
                "Pruebas individuales por función: Evalúa por separado Solo Auto-Aceptar, Solo Auto-Rechazar, Solo Comandos de Voz, Solo Textos Rápidos al cliente o Modo Completo.",
                "Auditoría exacta de filtros y mensajes rápidos antes de operar con órdenes reales de DoorDash."
            ),
            isCurrentRelease = true
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.9",
            buildNumber = 53,
            releaseDate = "29 nov 2026",
            headline = "Micrófono Silencioso, Anti-Duplicado y Presets Conectados",
            summaryParagraph = "Se eliminó el sonido repetitivo del sistema durante la escucha continua de voz, se corrigió el doble registro en historial y se conectaron los presets rápidos con auto-pausa.",
            bulletChanges = listOf(
                "Supresión temporal del pitido del sistema al reiniciar el reconocimiento de voz.",
                "Filtro anti-duplicado (1.5s) entre resultados parciales y finales de voz.",
                "Presets rápidos (Pico DFW Rentable, Rush Rápido, Lluvia/Alta Demanda) y retardo humano ajustable."
            )
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.8",
            buildNumber = 52,
            releaseDate = "29 nov 2026",
            headline = "Subfiltros Prioritarios y Auto-Pausa Tras Captura",
            summaryParagraph = "Se integró el motor de prioridades escalonadas por rentabilidad y la pausa automática opcional después de aceptar una oferta objetivo.",
            bulletChanges = listOf(
                "Reglas de prioridad 1, 2 y 3 por pago mínimo, $/milla y distancia máxima.",
                "Ajuste de tiempo extra de traslado/espera en tienda antes de calcular $/hora real.",
                "Auto-Pausa tras captura para evitar aceptar órdenes encadenadas no deseadas."
            )
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.7",
            buildNumber = 51,
            releaseDate = "29 nov 2026",
            headline = "Pestaña Comando de Voz, Burbuja Adaptativa y 3 Diseños Reales",
            summaryParagraph = "Se creó la pestaña dedicada de Comando de Voz, indicadores visuales/hápticos dentro de la burbuja flotante y tres sistemas visuales diferenciados.",
            bulletChanges = listOf(
                "Ícono de micrófono dentro del círculo de la burbuja cuando Comando de Voz está activo y destello verde al ejecutar.",
                "Burbuja desplegada dinámica que cambia sus controles según el modo activo (Filtros vs Voz).",
                "3 diseños visuales reales: iOS 27 Liquid Glass, Android Material 3 Expressive y Samsung One UI 9.0."
            )
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.6",
            buildNumber = 50,
            releaseDate = "29 nov 2026",
            headline = "Motor de Comandos de Voz en Español/Inglés y Guardia Anti-Pulsación",
            summaryParagraph = "Se añadió reconocimiento de comandos hablados para aceptar, rechazar, enviar textos rápidos 1-3 y guardar códigos de portón sin toques accidentales.",
            bulletChanges = listOf(
                "Comandos de voz para Aceptar, Rechazar, Mensaje 1/2/3, Llegando, Entregado y Leer Oferta.",
                "Escudo anti-error que cancela cualquier toque si no hay oferta activa en pantalla."
            )
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.5",
            buildNumber = 49,
            releaseDate = "29 nov 2026",
            headline = "Inicio Depurado y Acciones de Burbuja Estilo iOS",
            summaryParagraph = "Se limpió la pestaña Inicio removiendo botones redundantes y reorganizando los controles de burbuja con superficie translúcida.",
            bulletChanges = listOf(
                "Ocultación de Modo Lluvia/Noche y botones directos de Accesibilidad y Notificaciones en Inicio.",
                "Reestructuración de Expandir Burbuja, Burbuja On/Off y Pausar con estética iOS."
            )
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.4",
            buildNumber = 45,
            releaseDate = "29 nov 2026",
            headline = "Batería No Restringida y Sondeo OTA Acelerado",
            summaryParagraph = "Se agregó el permiso del sistema para excluir la app de la optimización de batería y acelerar la detección de actualizaciones.",
            bulletChanges = listOf(
                "Permiso de Batería en modo No Restringido desde la pestaña Permisos.",
                "Verificación OTA acelerada a cada 45 segundos en modo alto rendimiento."
            )
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.3",
            buildNumber = 44,
            releaseDate = "29 nov 2026",
            headline = "Pestaña Permisos Centralizada y Control de Visibilidad",
            summaryParagraph = "Todos los permisos críticos del sistema se agruparon en una pestaña con auditoría automática tras instalar o actualizar.",
            bulletChanges = listOf(
                "Auditoría en vivo de Accesibilidad, Superposición, Notificaciones, Barra en Vivo e Instalación OTA.",
                "Administrador desde Inicio para mostrar u ocultar pestañas."
            )
        ),
        PlayStoreReleaseNoteItem(
            versionName = "0.4.2",
            buildNumber = 43,
            releaseDate = "29 nov 2026",
            headline = "Diálogo Emergente OTA al Frente y Lectura Sin Caché",
            summaryParagraph = "Se incorporó el aviso emergente al frente dentro de la app cuando existe una versión superior en GitHub Releases.",
            bulletChanges = listOf(
                "Cuadro emergente UpdateAvailablePopupDialog con botones Actualizar ahora y Después.",
                "Consulta HTTP sin caché a version.json y limpieza automática del APK descargado tras instalar."
            )
        )
    )
}

@Composable
fun PlayStoreChangeLogTabScreen() {
    val tokens = DesignSystemThemeEngine.rememberTokens()
    val releases = remember { DashPilotPlayStoreReleaseCatalog.getAllReleases() }
    val currentRelease = releases.first()
    val previousReleases = releases.drop(1)

    var expandedVersions by remember {
        mutableStateOf(setOf(previousReleases.firstOrNull()?.versionName.orEmpty()))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Novedades y Historial de Versiones",
            fontSize = 21.sp,
            fontWeight = tokens.titleWeight,
            color = tokens.titleColor
        )
        Text(
            text = "Registro oficial al estilo Google Play Store con el detalle de la versión actual y el historial real de cada actualización anterior.",
            fontSize = 13.sp,
            color = tokens.bodyColor
        )

        // Ficha principal estilo Google Play Store ("Novedades" de la versión actual)
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = BorderStroke(1.5.dp, tokens.acceptGreen.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.NewReleases, contentDescription = null, tint = tokens.acceptGreen)
                        Text(
                            text = "Novedades • v${currentRelease.versionName}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = tokens.titleColor
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = tokens.acceptGreen.copy(alpha = 0.2f)
                    ) {
                        Text(
                            text = "ACTUAL • Build ${currentRelease.buildNumber}",
                            color = tokens.acceptGreen,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Actualizado el ${currentRelease.releaseDate} • ${currentRelease.headline}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primaryAccent
                )

                Text(
                    text = currentRelease.summaryParagraph,
                    fontSize = 13.sp,
                    color = tokens.titleColor
                )

                HorizontalDivider(color = tokens.bodyColor.copy(alpha = 0.2f))

                currentRelease.bulletChanges.forEach { bullet ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text("•", color = tokens.acceptGreen, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Text(text = bullet, fontSize = 13.sp, color = tokens.bodyColor, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Sección de historial de versiones anteriores
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Historial de Versiones Anteriores (${previousReleases.size})",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = tokens.titleColor
            )
            TextButton(
                onClick = {
                    expandedVersions = if (expandedVersions.size == previousReleases.size) {
                        emptySet()
                    } else {
                        previousReleases.map { it.versionName }.toSet()
                    }
                }
            ) {
                Text(
                    text = if (expandedVersions.size == previousReleases.size) "Contraer todo" else "Expandir todo",
                    color = tokens.primaryAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        previousReleases.forEach { item ->
            val isExpanded = expandedVersions.contains(item.versionName)
            Surface(
                shape = tokens.cardShape,
                color = tokens.cardBackground,
                border = tokens.cardBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        expandedVersions = if (isExpanded) {
                            expandedVersions - item.versionName
                        } else {
                            expandedVersions + item.versionName
                        }
                    }
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, tint = tokens.primaryAccent, modifier = Modifier.size(18.dp))
                            Column {
                                Text(
                                    text = "Versión v${item.versionName} (Build ${item.buildNumber})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = tokens.titleColor
                                )
                                Text(
                                    text = "${item.releaseDate} • ${item.headline}",
                                    fontSize = 11.sp,
                                    color = tokens.bodyColor
                                )
                            }
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = tokens.titleColor
                        )
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = item.summaryParagraph,
                                fontSize = 12.sp,
                                color = tokens.titleColor
                            )
                            item.bulletChanges.forEach { bullet ->
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("•", color = tokens.primaryAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text(text = bullet, fontSize = 12.sp, color = tokens.bodyColor, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
