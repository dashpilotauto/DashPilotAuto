#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-53}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 54 ] && NEXT_CODE=54

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.5.0"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.5.0"
export TARGET_NOTES="Novedades de DashPilotAuto v0.5.0 (Build ${NEXT_CODE}):
• ChangeLog estilo Google Play Store con ficha independiente por actualizacion e historial real de cada version anterior.
• Laboratorio avanzado en Simulacion DD con temporizador configurable (3s-45s) para ejecutar la accion de la orden.
• Selector individual de prueba para evaluar por separado Auto-Aceptar, Auto-Rechazar, Comandos de Voz, Textos Rapidos al cliente o Modo Completo antes de operar en DoorDash real."

log_green "[1/5] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import os
import re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — ChangeLog Estilo Play Store y Laboratorio Individual en Simulación DD\n"
    "- **ChangeLog estilo Google Play Store:** Cada actualización cuenta con su propia ficha independiente con resumen de novedades de la versión actual e historial desplegable real de todas las versiones anteriores.\n"
    "- **Temporizador de Orden en Simulación DD:** Permite definir los segundos exactos (3s a 45s) que dura la orden simulada antes de ejecutar la acción o vencer.\n"
    "- **Pruebas Individuales por Función:** Permite probar por separado Auto-Aceptar, Auto-Rechazar, Comandos de Voz, Textos Rápidos al cliente (1, 2 y 3) o Modo Completo con auditoría paso a paso.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")
PYEOF

python3 - <<'PYEOF'
import json, os

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(os.environ["TARGET_VER_CODE"]),
    "versionName": os.environ["TARGET_VER_NAME"],
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/{os.environ['TARGET_TAG']}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/5] Creando PlayStoreChangeLogTabScreen.kt (ChangeLog estilo Play Store con historial real por version)..."
mkdir -p app/src/main/java/com/dashpilotauto/app/ui

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/PlayStoreChangeLogTabScreen.kt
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
KTEOF

log_green "[3/5] Creando AdvancedDoorDashSimulatorLab.kt (pruebas individuales por funcion y timer configurable)..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/AdvancedDoorDashSimulatorLab.kt
package com.dashpilotauto.app.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.dashpilotauto.app.engine.DoorDashOfferSnapshot
import com.dashpilotauto.app.engine.OfferDecision
import com.dashpilotauto.app.engine.OfferEvaluationEngine
import com.dashpilotauto.app.engine.PriorityPresetAndDelayEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import com.dashpilotauto.app.voice.AutomationDecisionMode
import com.dashpilotauto.app.voice.TimeoutExpireBehavior
import com.dashpilotauto.app.voice.VoiceCommandEngine
import kotlinx.coroutines.delay
import java.util.Locale

enum class SimulatorIndividualTestMode(val title: String, val subtitle: String) {
    ONLY_AUTO_ACCEPT(
        title = "1. Solo Auto-Aceptar (Filtros)",
        subtitle = "Prueba únicamente la regla de aceptación automática según tus parámetros."
    ),
    ONLY_AUTO_REJECT(
        title = "2. Solo Auto-Rechazar (Filtros)",
        subtitle = "Prueba únicamente el rechazo automático cuando una orden no cumple."
    ),
    ONLY_VOICE_COMMANDS(
        title = "3. Solo Comando de Voz",
        subtitle = "Ignora filtros y espera tu orden hablada (Aceptar / Rechazar / Mensajes)."
    ),
    ONLY_QUICK_TEXTS(
        title = "4. Solo Textos Rápidos al Cliente",
        subtitle = "Valida los mensajes editados 1, 2 y 3 que se enviarán al cliente real."
    ),
    FULL_COMBINED_MODE(
        title = "5. Modo Completo (Filtros + Voz + Timer)",
        subtitle = "Simulación integral idéntica a una ruta real de DoorDash."
    )
}

@Composable
fun AdvancedDoorDashSimulatorLab() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        VoiceCommandEngine.init(context)
        PriorityPresetAndDelayEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val tuning by PriorityPresetAndDelayEngine.config.collectAsState()
    val windowSec by VoiceCommandEngine.offerWindowSeconds.collectAsState()
    val expireBehavior by VoiceCommandEngine.expireBehavior.collectAsState()
    val isListening by VoiceCommandEngine.isListening.collectAsState()
    val lastTranscript by VoiceCommandEngine.lastTranscript.collectAsState()

    var selectedTestMode by remember { mutableStateOf(SimulatorIndividualTestMode.FULL_COMBINED_MODE) }
    var simMerchant by remember { mutableStateOf("Zalat Pizza • Plano") }
    var simPayoutText by remember { mutableStateOf("14.50") }
    var simMilesText by remember { mutableStateOf("4.2") }
    var simMinutesText by remember { mutableStateOf("22") }
    var simItemsText by remember { mutableStateOf("4") }
    var simIsStacked by remember { mutableStateOf(false) }

    // Parámetros avanzados ajustables directo en el simulador
    var filterMinDpm by remember { mutableFloatStateOf(1.75f) }
    var filterMinDph by remember { mutableFloatStateOf(22.0f) }
    var filterMaxMiles by remember { mutableFloatStateOf(12.0f) }
    var filterMaxMins by remember { mutableIntStateOf(40) }
    var autoExecuteEnabled by remember { mutableStateOf(true) }

    var offerActive by remember { mutableStateOf(true) }
    var remainingSeconds by remember { mutableIntStateOf(windowSec) }
    var lastOutcomeBanner by remember { mutableStateOf("Orden lista para prueba individual.") }
    var lastOutcomeSuccess by remember { mutableStateOf(true) }
    var sentMessagePreview by remember { mutableStateOf<String?>(null) }
    var auditLog by remember { mutableStateOf<List<String>>(emptyList()) }

    fun pushAudit(line: String) {
        auditLog = (listOf(line) + auditLog).take(15)
    }

    fun launchNewSimulatedOffer(
        merchant: String = simMerchant,
        payout: String = simPayoutText,
        miles: String = simMilesText,
        mins: String = simMinutesText,
        items: String = simItemsText,
        stacked: Boolean = simIsStacked
    ) {
        simMerchant = merchant
        simPayoutText = payout
        simMilesText = miles
        simMinutesText = mins
        simItemsText = items
        simIsStacked = stacked
        remainingSeconds = windowSec
        sentMessagePreview = null
        offerActive = true
        lastOutcomeBanner = "Oferta activa ($windowSec s): $merchant • $$payout • $miles mi"
        lastOutcomeSuccess = true
        pushAudit("Nueva orden lanzada: $merchant ($$payout, $miles mi, $mins min) • Timer ${windowSec}s")
    }

    fun executeSimulatedAccept(sourceLabel: String) {
        if (!offerActive) return
        offerActive = false
        lastOutcomeSuccess = true
        lastOutcomeBanner = "✓ ACEPTADA ($sourceLabel): $simMerchant • $$simPayoutText"
        pushAudit("✓ ACEPTADA [$sourceLabel] -> $simMerchant ($$simPayoutText / $simMilesText mi)")
    }

    fun executeSimulatedReject(sourceLabel: String) {
        if (!offerActive) return
        offerActive = false
        lastOutcomeSuccess = false
        lastOutcomeBanner = "✕ RECHAZADA ($sourceLabel): $simMerchant • $$simPayoutText"
        pushAudit("✕ RECHAZADA [$sourceLabel] -> $simMerchant ($$simPayoutText / $simMilesText mi)")
    }

    // Conectar micrófono real a la orden del simulador
    DisposableEffect(offerActive, selectedTestMode) {
        VoiceCommandEngine.simulatorActiveOrderFlag = offerActive
        VoiceCommandEngine.simulatorOnAcceptCallback = {
            if (selectedTestMode == SimulatorIndividualTestMode.ONLY_VOICE_COMMANDS ||
                selectedTestMode == SimulatorIndividualTestMode.FULL_COMBINED_MODE
            ) {
                executeSimulatedAccept("Comando de Voz")
            } else {
                pushAudit("⚠ Voz Aceptar ignorada: cambia modo de prueba a Voz o Completo.")
            }
        }
        VoiceCommandEngine.simulatorOnRejectCallback = {
            if (selectedTestMode == SimulatorIndividualTestMode.ONLY_VOICE_COMMANDS ||
                selectedTestMode == SimulatorIndividualTestMode.FULL_COMBINED_MODE
            ) {
                executeSimulatedReject("Comando de Voz")
            } else {
                pushAudit("⚠ Voz Rechazar ignorada: cambia modo de prueba a Voz o Completo.")
            }
        }
        VoiceCommandEngine.simulatorOnQuickTextCallback = { slot, msg ->
            sentMessagePreview = "Mensaje #$slot al cliente: \"$msg\""
            pushAudit("✉ Texto Rápido #$slot enviado en simulación: \"$msg\"")
        }
        onDispose {
            VoiceCommandEngine.simulatorActiveOrderFlag = false
            VoiceCommandEngine.simulatorOnAcceptCallback = null
            VoiceCommandEngine.simulatorOnRejectCallback = null
            VoiceCommandEngine.simulatorOnQuickTextCallback = null
        }
    }

    // Motor de evaluación automática por tiempo y modo individual seleccionado
    LaunchedEffect(
        offerActive,
        selectedTestMode,
        autoExecuteEnabled,
        filterMinDpm,
        filterMinDph,
        filterMaxMiles,
        filterMaxMins,
        windowSec
    ) {
        if (!offerActive) return@LaunchedEffect
        remainingSeconds = windowSec

        val payout = simPayoutText.toDoubleOrNull() ?: 0.0
        val miles = (simMilesText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
        val mins = (simMinutesText.toIntOrNull() ?: 15).coerceAtLeast(1)
        val items = (simItemsText.toIntOrNull() ?: 1).coerceAtLeast(1)

        val snapshot = DoorDashOfferSnapshot(
            merchantName = simMerchant,
            isStacked = simIsStacked,
            payoutDollars = payout,
            distanceMiles = miles,
            estimatedMinutes = mins,
            expectedStoreWaitMinutes = tuning.travelTimeAdjustMinutes,
            itemCount = items,
            minDollarsPerMile = filterMinDpm.toDouble(),
            minDollarsPerHour = filterMinDph.toDouble(),
            maxMiles = filterMaxMiles.toDouble(),
            maxTotalMinutes = filterMaxMins
        )
        val eval = OfferEvaluationEngine.evaluate(snapshot, proUnlocked = true)

        if (autoExecuteEnabled &&
            (selectedTestMode == SimulatorIndividualTestMode.ONLY_AUTO_ACCEPT ||
                selectedTestMode == SimulatorIndividualTestMode.ONLY_AUTO_REJECT ||
                selectedTestMode == SimulatorIndividualTestMode.FULL_COMBINED_MODE)
        ) {
            delay(tuning.acceptDelayMs.coerceIn(250L, 2000L))
            if (offerActive) {
                when (selectedTestMode) {
                    SimulatorIndividualTestMode.ONLY_AUTO_ACCEPT -> {
                        if (eval.decision == OfferDecision.AUTO_ACCEPT) {
                            executeSimulatedAccept("Solo Auto-Aceptar • ${eval.reasonCode}")
                        } else {
                            lastOutcomeBanner = "En espera (Modo Solo Auto-Aceptar): no cumple (${eval.detailedReason})"
                            pushAudit("ℹ Solo Auto-Aceptar: orden no cumple criterios (${eval.reasonCode}).")
                        }
                    }
                    SimulatorIndividualTestMode.ONLY_AUTO_REJECT -> {
                        if (eval.decision == OfferDecision.AUTO_REJECT) {
                            executeSimulatedReject("Solo Auto-Rechazar • ${eval.reasonCode}")
                        } else {
                            lastOutcomeBanner = "En espera (Modo Solo Auto-Rechazar): orden rentable, no se rechaza."
                            pushAudit("ℹ Solo Auto-Rechazar: orden es rentable, no se rechaza.")
                        }
                    }
                    SimulatorIndividualTestMode.FULL_COMBINED_MODE -> {
                        if (eval.decision == OfferDecision.AUTO_ACCEPT) {
                            executeSimulatedAccept("Filtro Completo • ${eval.reasonCode}")
                        } else if (eval.decision == OfferDecision.AUTO_REJECT) {
                            executeSimulatedReject("Filtro Completo • ${eval.reasonCode}")
                        }
                    }
                    else -> Unit
                }
            }
        }

        while (remainingSeconds > 0 && offerActive) {
            delay(1000L)
            remainingSeconds -= 1
        }

        if (remainingSeconds <= 0 && offerActive) {
            when (expireBehavior) {
                TimeoutExpireBehavior.AUTO_REJECT_ON_EXPIRE -> executeSimulatedReject("Tiempo Agotado (${windowSec}s)")
                TimeoutExpireBehavior.AUTO_ACCEPT_IF_PROFITABLE -> {
                    if (eval.decision == OfferDecision.AUTO_ACCEPT) {
                        executeSimulatedAccept("Aceptada al Vencer (${windowSec}s)")
                    } else {
                        executeSimulatedReject("Rechazada al Vencer (${windowSec}s)")
                    }
                }
                TimeoutExpireBehavior.DO_NOTHING -> {
                    offerActive = false
                    lastOutcomeBanner = "⏱ Tiempo de orden finalizado (${windowSec}s) sin pulsación."
                    pushAudit("⏱ Orden expiró tras ${windowSec}s sin tocar pantalla.")
                }
            }
        }
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) VoiceCommandEngine.startListening(context)
    }

    val payoutVal = simPayoutText.toDoubleOrNull() ?: 0.0
    val milesVal = (simMilesText.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.1)
    val minsVal = (simMinutesText.toIntOrNull() ?: 15).coerceAtLeast(1)
    val calcDpm = payoutVal / milesVal
    val calcDph = (payoutVal / (minsVal + tuning.travelTimeAdjustMinutes)) * 60.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.screenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Laboratorio Avanzado • Simulación DD",
            fontSize = 21.sp,
            fontWeight = tokens.titleWeight,
            color = tokens.titleColor
        )
        Text(
            text = "Prueba individualmente Auto-Aceptar, Auto-Rechazar, Comandos de Voz, Textos Rápidos y Tiempo de Orden antes de usarlos con órdenes reales de DoorDash.",
            fontSize = 12.sp,
            color = tokens.bodyColor
        )

        // 1. Tarjeta de Oferta Simulada Estilo DoorDash con Cuenta Regresiva en Vivo
        Surface(
            shape = tokens.cardShape,
            color = Color(0xFF14171F),
            border = BorderStroke(
                width = 2.dp,
                color = if (offerActive) tokens.acceptGreen else Color(0xFF334155)
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (offerActive) "OFERTA DOORDASH EN VIVO" else "ORDEN FINALIZADA",
                        color = if (offerActive) tokens.acceptGreen else Color(0xFF94A3B8),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (offerActive) Color(0xFFFF453A).copy(alpha = 0.22f) else Color(0xFF1E293B)
                    ) {
                        Text(
                            text = if (offerActive) "⏱ ${remainingSeconds}s / ${windowSec}s" else "0s",
                            color = if (offerActive) Color(0xFFFF6961) else Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = simMerchant,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$$simPayoutText",
                        color = Color(0xFF34C759),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 26.sp
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "$simMilesText mi • $simMinutesText min (+${tuning.travelTimeAdjustMinutes}m espera)",
                            color = Color(0xFFCBD5E1),
                            fontSize = 12.sp
                        )
                        Text(
                            text = String.format(Locale.US, "$%.2f/mi • $%.2f/h real", calcDpm, calcDph),
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { (remainingSeconds.toFloat() / windowSec.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f) },
                    color = if (remainingSeconds <= 4) Color(0xFFFF453A) else Color(0xFF34C759),
                    modifier = Modifier.fillMaxWidth().height(8.dp)
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (lastOutcomeSuccess) Color(0xFF132A1C) else Color(0xFF2D1618),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = lastOutcomeBanner,
                        color = if (lastOutcomeSuccess) Color(0xFF34C759) else Color(0xFFFF6961),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                sentMessagePreview?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF0A84FF).copy(alpha = 0.2f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg,
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Escenarios rápidos de prueba + botón Relanzar
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { launchNewSimulatedOffer("Zalat Pizza • Plano", "16.50", "4.0", "20", "4", false) },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Orden Buena ($16.50)", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                    Button(
                        onClick = { launchNewSimulatedOffer("Wingstop • Abrams", "4.25", "7.8", "34", "2", true) },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Orden Mala ($4.25)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }
            }
        }

        // 2. Selector Individual de Función a Probar
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "1. Elige Qué Función Probar Individualmente",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )
                SimulatorIndividualTestMode.entries.forEach { mode ->
                    val isSel = selectedTestMode == mode
                    OutlinedButton(
                        onClick = {
                            selectedTestMode = mode
                            if (mode == SimulatorIndividualTestMode.ONLY_VOICE_COMMANDS ||
                                mode == SimulatorIndividualTestMode.FULL_COMBINED_MODE
                            ) {
                                VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.VOICE_COMMANDS)
                            } else {
                                VoiceCommandEngine.setDecisionMode(context, AutomationDecisionMode.FILTERS)
                            }
                        },
                        shape = tokens.buttonShape,
                        border = BorderStroke(
                            if (isSel) 2.dp else 1.dp,
                            if (isSel) tokens.primaryAccent else tokens.bodyColor.copy(alpha = 0.3f)
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (isSel) tokens.primaryAccent.copy(alpha = 0.14f) else Color.Transparent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(mode.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = tokens.titleColor)
                                if (isSel) Text("ACTIVO", fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = tokens.acceptGreen)
                            }
                            Text(mode.subtitle, fontSize = 11.sp, color = tokens.bodyColor)
                        }
                    }
                }
            }
        }

        // 3. Tiempo de Duración de la Orden y Filtros Avanzados del Simulador
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "2. Tiempo de Duración de la Orden y Filtros del Simulador",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ejecución automática en simulador", fontSize = 13.sp, color = tokens.titleColor)
                    Switch(checked = autoExecuteEnabled, onCheckedChange = { autoExecuteEnabled = it })
                }

                Text(
                    text = "Duración de la orden antes de actuar/expirar: ${windowSec} segundos",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.primaryAccent
                )
                Slider(
                    value = windowSec.toFloat(),
                    onValueChange = { VoiceCommandEngine.setOfferWindowSeconds(context, it.toInt()) },
                    valueRange = 3f..45f
                )

                Text(
                    text = String.format(Locale.US, "Mínimo $/milla: $%.2f/mi", filterMinDpm),
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                Slider(
                    value = filterMinDpm,
                    onValueChange = { filterMinDpm = it },
                    valueRange = 0.75f..4.00f
                )

                Text(
                    text = String.format(Locale.US, "Mínimo $/hora real: $%.0f/h", filterMinDph),
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                Slider(
                    value = filterMinDph,
                    onValueChange = { filterMinDph = it },
                    valueRange = 12f..45f
                )

                Text(
                    text = String.format(Locale.US, "Distancia máxima: %.1f millas • Tiempo máx: %d min", filterMaxMiles, filterMaxMins),
                    fontSize = 12.sp,
                    color = tokens.titleColor
                )
                Slider(
                    value = filterMaxMiles,
                    onValueChange = { filterMaxMiles = it },
                    valueRange = 2f..25f
                )

                Button(
                    onClick = { launchNewSimulatedOffer() },
                    shape = tokens.buttonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.primaryAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Lanzar Orden con Estos Parámetros (${windowSec}s)", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 4. Pruebas Directas de Comando de Voz y Textos Rápidos al Cliente
        Surface(
            shape = tokens.cardShape,
            color = tokens.cardBackground,
            border = tokens.cardBorder,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "3. Prueba de Comandos de Voz y Mensajes al Cliente",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = tokens.titleColor
                )

                OutlinedButton(
                    onClick = {
                        if (isListening) {
                            VoiceCommandEngine.stopListening()
                        } else if (VoiceCommandEngine.hasMicrophonePermission(context)) {
                            VoiceCommandEngine.startListening(context)
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = tokens.buttonShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isListening) "Micrófono Activo (Toca para detener)" else "Escuchar Mi Voz Ahora (Micrófono Real)",
                        color = tokens.acceptGreen,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (lastTranscript.isNotBlank()) {
                    Text("Audio detectado: \"$lastTranscript\"", fontSize = 12.sp, color = tokens.acceptGreen)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Aceptar orden",
                                isSimulation = true,
                                simulatedHasOrder = offerActive,
                                onSimulatedAccept = { executeSimulatedAccept("Voz Simulada") }
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.acceptGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Voz: Aceptar", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Rechazar orden",
                                isSimulation = true,
                                simulatedHasOrder = offerActive,
                                onSimulatedReject = { executeSimulatedReject("Voz Simulada") }
                            )
                        },
                        shape = tokens.buttonShape,
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.rejectRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Voz: Rechazar", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar mensaje 1",
                                isSimulation = true,
                                simulatedHasOrder = offerActive
                            )
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 1", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar mensaje 2",
                                isSimulation = true,
                                simulatedHasOrder = offerActive
                            )
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 2", fontSize = 11.sp, color = tokens.titleColor)
                    }
                    OutlinedButton(
                        onClick = {
                            VoiceCommandEngine.processSpokenCommand(
                                context = context,
                                spokenText = "Enviar mensaje 3",
                                isSimulation = true,
                                simulatedHasOrder = offerActive
                            )
                        },
                        shape = tokens.buttonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Texto 3", fontSize = 11.sp, color = tokens.titleColor)
                    }
                }

                if (auditLog.isNotEmpty()) {
                    Text("Bitácora de pruebas en vivo:", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = tokens.titleColor)
                    auditLog.take(6).forEach { entry ->
                        Text(text = "• $entry", fontSize = 11.sp, color = tokens.bodyColor)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(104.dp).navigationBarsPadding())
    }
}
KTEOF

log_green "[4/5] Conectando PlayStoreChangeLogTabScreen y AdvancedDoorDashSimulatorLab en DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")

    # Conectar ruta de ChangeLog a PlayStoreChangeLogTabScreen()
    stxt = stxt.replace("ChangeLogTab()", "PlayStoreChangeLogTabScreen()")

    # Conectar ruta de Simulador DD a AdvancedDoorDashSimulatorLab()
    stxt = stxt.replace("SimuladorDoorDashTab()", "AdvancedDoorDashSimulatorLab()")

    screen.write_text(stxt, encoding="utf-8")
    print("DashPilotScreen.kt conectado con PlayStoreChangeLogTabScreen y AdvancedDoorDashSimulatorLab.")
PYEOF

log_green "[5/5] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde y subiendo a GitHub..."
LOG_FILE="/tmp/dashpilot_v050_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): Play Store style ChangeLog with real release history and individual function testing lab in DD Simulator" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
