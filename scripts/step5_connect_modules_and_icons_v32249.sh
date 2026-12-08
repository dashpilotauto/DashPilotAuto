#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_step5_connect_and_icons() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Conectar evaluación periódica de Zona Fría, pausa por voz y accesos en FloatingOfferBubbleService.kt
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if bubble_path.exists():
    btxt = bubble_path.read_text(encoding="utf-8")
    if "DeadTimeMonitor.checkAndNotifyColdZone" not in btxt:
        target = 'offerText.ifBlank { "$0.00 • 0.0 mi" }'
        if target in btxt:
            btxt = btxt.replace(
                target,
                'target.also { '
                'if (offerText.isNotBlank()) DeadTimeMonitor.recordOfferActivity(); '
                'DeadTimeMonitor.checkAndNotifyColdZone(applicationContext, com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled, com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes); '
                'VoiceCommandController.onPauseAutoclick = { isAutoClickEnabled = false }'
                ' }',
                1
            )
    if "QuickModuleControlsRow" not in btxt:
        target_col = 'Text(text = "Cliente: $customerName"'
        if target_col in btxt:
            quick_row = '''Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                DeadTimeMonitor.resetStreak()
                                                android.widget.Toast.makeText(applicationContext, "Zona Fría reiniciada", android.widget.Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).height(32.dp)
                                        ) { Text("❄ ZF", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        Button(
                                            onClick = {
                                                VoiceCommandController.startListening(applicationContext, com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag)
                                                android.widget.Toast.makeText(applicationContext, "Escuchando voz...", android.widget.Toast.LENGTH_SHORT).show()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).height(32.dp)
                                        ) { Text("🎤 Voz", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                        Button(
                                            onClick = {
                                                val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                                                if (launchIntent != null) {
                                                    launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    startActivity(launchIntent)
                                                }
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.weight(1f).height(32.dp)
                                        ) { Text("📷 Evid", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                    }
                                    // QuickModuleControlsRow
                                    '''
            btxt = btxt.replace(target_col, quick_row + target_col, 1)
    bubble_path.write_text(btxt, encoding="utf-8")

# 2. Actualizar DashPilotScreen.kt con íconos en pestañas, accesos directos y conexión completa
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")

    if "import androidx.compose.material.icons.Icons" not in stxt:
        if "import androidx.compose.material3.Text" in stxt:
            stxt = stxt.replace(
                "import androidx.compose.material3.Text",
                "import androidx.compose.material3.Text\n"
                "import androidx.compose.material.icons.Icons\n"
                "import androidx.compose.material.icons.rounded.AcUnit\n"
                "import androidx.compose.material.icons.rounded.Mic\n"
                "import androidx.compose.material.icons.rounded.PhotoCamera\n"
                "import androidx.compose.material.icons.rounded.Tune",
                1
            )

    stxt = re.sub(
        r"(?ms)@Composable\s+private\s+fun\s+ColdZoneTabPanel\(\).*?@Composable\s+private\s+fun\s+DashPilotModuleTabsBar\(\).*?\n\}\s*\n",
        "",
        stxt
    )
    stxt = stxt.replace("\n    DashPilotModuleTabsBar()", "")

    connected_ui = '''
@Composable
private fun ModuleIconBadge(
    moduleIndex: Int,
    tint: Color,
    fallbackSymbol: String
) {
    val iconVector = when (moduleIndex) {
        1 -> Icons.Rounded.AcUnit
        2 -> Icons.Rounded.Mic
        3 -> Icons.Rounded.PhotoCamera
        else -> Icons.Rounded.Tune
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        androidx.compose.material3.Icon(
            imageVector = iconVector,
            contentDescription = fallbackSymbol,
            tint = tint,
            modifier = Modifier.size(16.dp)
        )
        if (fallbackSymbol.isNotEmpty()) {
            Text(
                text = fallbackSymbol,
                color = tint,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun ColdZoneTabPanel() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled
    val threshold = com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes
    val elapsed = com.dashpilotauto.app.service.DeadTimeMonitor.elapsedMinutes()
    val options = listOf(5, 10, 15, 20)

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleIconBadge(moduleIndex = 1, tint = Color(0xFF38BDF8), fallbackSymbol = "ZF")
                    Column {
                        Text(
                            text = "Monitor de Tiempo Muerto • Zona Fría",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Sin ofertas: $elapsed min • Umbral: $threshold min",
                            color = if (elapsed >= threshold) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled = it
                        if (it) com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { mins ->
                    val selected = threshold == mins
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes = mins },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF334155),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            androidx.compose.material3.Button(
                onClick = {
                    com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0F172A),
                    contentColor = Color(0xFF38BDF8)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador de espera", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VoiceTabPanel() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled
    val localeTag = com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
    val lastText = com.dashpilotauto.app.service.VoiceCommandController.lastRecognizedText
    val lastCmd = com.dashpilotauto.app.service.VoiceCommandController.lastTriggeredCommand

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleIconBadge(moduleIndex = 2, tint = Color(0xFF10B981), fallbackSymbol = "VOZ")
                    Column {
                        Text(
                            text = "Comandos de Voz Manos Libres",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Aceptar • Rechazar • Llegada • Pausar",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled = it
                        if (!it) com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("es-US" to "Español", "en-US" to "English").forEach { (tag, label) ->
                    val selected = localeTag == tag
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag = tag },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF334155),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Idioma: $localeTag • Último: ${lastText.ifBlank { "Ninguno" }} • Acción: ${lastCmd?.name ?: "—"}",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = {
                        if (com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
                            com.dashpilotauto.app.service.VoiceCommandController.startListening(
                                context,
                                com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
                            )
                            android.widget.Toast.makeText(context, "Escuchando comando de voz...", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "Activa primero los comandos de voz", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escuchar voz", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                androidx.compose.material3.Button(
                    onClick = {
                        com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                        android.widget.Toast.makeText(context, "Micrófono detenido", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF334155),
                        contentColor = Color.White
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Detener", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun EvidenceTabPanel() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp
    val lastEv = com.dashpilotauto.app.service.DeliveryEvidenceManager.lastEvidence
    val count = com.dashpilotauto.app.service.DeliveryEvidenceManager.capturedCount

    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(
                context = context,
                sourceBitmap = bitmap
            )
            if (saved != null) {
                android.widget.Toast.makeText(
                    context,
                    "Evidencia guardada (${saved.timestampText})",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            } else {
                android.widget.Toast.makeText(
                    context,
                    "No se pudo guardar la foto de evidencia",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ModuleIconBadge(moduleIndex = 3, tint = Color(0xFFFBBF24), fallbackSymbol = "EVID")
                    Column {
                        Text(
                            text = "Evidencia de Entrega (Foto + Hora + GPS)",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Text(
                            text = "Álbum: Pictures/DashPilotEvidence • Capturas: $count",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp = it
                    }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (lastEv != null) {
                    "Última: ${lastEv.timestampText} • ${lastEv.gpsText}"
                } else {
                    "Sin evidencias capturadas en esta sesión"
                },
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            androidx.compose.material3.Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Activa primero la evidencia de entrega",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF38BDF8),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Capturar Evidencia (Foto + Hora + GPS)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DashPilotModuleTabsBar() {
    val tabLabels = listOf("General", "Zona Fría", "Comandos de Voz", "Evidencia Entrega")
    var selectedTab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        androidx.compose.material3.ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 4.dp,
            containerColor = Color(0xFF0F172A),
            contentColor = Color(0xFF38BDF8)
        ) {
            tabLabels.forEachIndexed { index, title ->
                val isSelected = selectedTab == index
                val activeTint = if (isSelected) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                androidx.compose.material3.Tab(
                    selected = isSelected,
                    onClick = { selectedTab = index },
                    icon = {
                        ModuleIconBadge(
                            moduleIndex = index,
                            tint = activeTint,
                            fallbackSymbol = when (index) {
                                1 -> "ZF"
                                2 -> "VOZ"
                                3 -> "EVID"
                                else -> "CFG"
                            }
                        )
                    },
                    text = {
                        Text(
                            text = title,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = activeTint
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(1 to "Zona Fría", 2 to "Voz", 3 to "Evidencia").forEach { (idx, shortTitle) ->
                val active = selectedTab == idx
                androidx.compose.material3.Button(
                    onClick = { selectedTab = idx },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = if (active) Color(0xFF1E293B) else Color(0xFF0F172A),
                        contentColor = if (active) Color(0xFF38BDF8) else Color(0xFFCBD5E1)
                    ),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ModuleIconBadge(
                            moduleIndex = idx,
                            tint = if (active) Color(0xFF38BDF8) else Color(0xFF94A3B8),
                            fallbackSymbol = ""
                        )
                        Text(shortTitle, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        when (selectedTab) {
            1 -> ColdZoneTabPanel()
            2 -> VoiceTabPanel()
            3 -> EvidenceTabPanel()
            else -> Unit
        }
    }
}
'''

    stxt = stxt.rstrip() + "\n" + connected_ui + "\n"

    main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+DashPilotScreen\s*\([^)]*\)\s*\{)", stxt)
    if main_fn:
        idx = main_fn.end()
        stxt = stxt[:idx] + "\n    DashPilotModuleTabsBar()" + stxt[idx:]

    screen_path.write_text(stxt, encoding="utf-8")
PYEOF
}

log_green "[ 20%] Conectando módulos y añadiendo íconos a pestañas, accesos y burbuja..."
apply_step5_connect_and_icons

BUILD_LOG="/tmp/dashpilot_v32249_build.log"
COMPILED=0

for attempt in 1 2 3; do
  log_green "[ 50%] Compilando proyecto (intento ${attempt}/3)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  cat "$BUILD_LOG"
  log_green "Error de compilación detectado en el intento ${attempt}."
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar el Paso 5."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.49 (32249)..."
bash scripts/build_and_publish_release.sh "3.22.49" "32249" "Conexión activa de Zona Fría, Comandos de Voz y Evidencia de Entrega con íconos en pestañas, accesos rápidos y burbuja."

log_green "[100%] Build succesfull"
