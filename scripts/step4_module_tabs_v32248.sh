#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_step4_module_tabs() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Asegurar preferencia de idioma en AppPrefs.kt para la pestaña de Voz
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
if prefs_path.exists():
    ptxt = prefs_path.read_text(encoding="utf-8")
    if "voiceLocaleTag" not in ptxt:
        if "import androidx.compose.runtime.mutableStateOf" not in ptxt:
            ptxt = ptxt.replace(
                "package com.dashpilotauto.app.data",
                "package com.dashpilotauto.app.data\n\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.mutableStateOf\nimport androidx.compose.runtime.setValue"
            )
        ptxt = re.sub(
            r"(object AppPrefs\s*\{)",
            r'\1\n    var voiceLocaleTag by mutableStateOf("es-US")\n',
            ptxt,
            count=1
        )
        prefs_path.write_text(ptxt, encoding="utf-8")

# 2. Actualizar DashPilotScreen.kt con barra de pestañas individuales por módulo
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")

    # Quitar llamadas directas sueltas dentro de DashPilotScreen si se habían puesto antes
    stxt = stxt.replace("\n    DeadTimeColdZoneCard()", "")
    stxt = stxt.replace("\n    VoiceCommandsCard()", "")
    stxt = stxt.replace("\n    DeliveryEvidenceCard()", "")

    if "DashPilotModuleTabsBar" not in stxt:
        tabs_block = '''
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Configuración • Zona Fría",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Tiempo muerto: $elapsed min • Alerta a los $threshold min",
                        color = if (elapsed >= threshold) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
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

            Text(
                text = "Umbral de minutos sin ofertas",
                color = Color(0xFFCBD5E1),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )

            Spacer(modifier = Modifier.height(6.dp))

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Configuración • Comandos de Voz",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Comandos: Aceptar • Rechazar • Llegada • Pausar",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Configuración • Evidencia de Entrega",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "Carpeta: Pictures/DashPilotEvidence • Capturas: $count",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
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
                androidx.compose.material3.Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = {
                        Text(
                            text = title,
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == index) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                        )
                    }
                )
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
        stxt = stxt.rstrip() + "\n" + tabs_block + "\n"

        main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+DashPilotScreen\s*\([^)]*\)\s*\{)", stxt)
        if main_fn:
            idx = main_fn.end()
            stxt = stxt[:idx] + "\n    DashPilotModuleTabsBar()" + stxt[idx:]

        screen_path.write_text(stxt, encoding="utf-8")
PYEOF
}

log_green "[ 20%] Añadiendo pestañas individuales al menú para cada módulo..."
git add -A
git commit -m "BACKUP before v3.22.48 module configuration tabs" || true
apply_step4_module_tabs

BUILD_LOG="/tmp/dashpilot_v32248_build.log"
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
  echo "No se pudo compilar el Paso 4."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.48 (32248)..."
bash scripts/build_and_publish_release.sh "3.22.48" "32248" "Pestañas individuales en el menú para configurar Zona Fría, Comandos de Voz y Evidencia de Entrega."

log_green "[100%] Build succesfull"
