#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_grid_tiles_fix() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if not screen_path.exists():
    print("ERROR: No se encontró DashPilotScreen.kt")
    raise SystemExit(1)

stxt = screen_path.read_text(encoding="utf-8")

# Quitar inyecciones anteriores de pestañas o tiles duplicados
stxt = re.sub(
    r"(?ms)@Composable\s+private\s+fun\s+ModuleIconBadge\(.*?\n\}\s*(?=\n@Composable|\Z)",
    "",
    stxt
)
stxt = re.sub(
    r"(?ms)@Composable\s+private\s+fun\s+ColdZoneTabPanel\(.*?\n\}\s*(?=\n@Composable|\Z)",
    "",
    stxt
)
stxt = re.sub(
    r"(?ms)@Composable\s+private\s+fun\s+VoiceTabPanel\(.*?\n\}\s*(?=\n@Composable|\Z)",
    "",
    stxt
)
stxt = re.sub(
    r"(?ms)@Composable\s+private\s+fun\s+EvidenceTabPanel\(.*?\n\}\s*(?=\n@Composable|\Z)",
    "",
    stxt
)
stxt = re.sub(
    r"(?ms)@Composable\s+private\s+fun\s+DashPilotModuleTabsBar\(.*?\n\}\s*(?=\n@Composable|\Z)",
    "",
    stxt
)
stxt = re.sub(
    r"(?ms)@Composable\s+private\s+fun\s+NewModulesGridSection\(.*?\n\}\s*(?=\n@Composable|\Z)",
    "",
    stxt
)
stxt = stxt.replace("\n    DashPilotModuleTabsBar()", "")
stxt = stxt.replace("\n    NewModulesGridSection()", "")

grid_modules_ui = '''
@Composable
private fun GridModuleTile(
    title: String,
    iconVector: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.Card(
        onClick = onClick,
        modifier = modifier.height(112.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFF17253B) else Color(0xFF0B1220)
        ),
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else Color(0xFF1E293B)
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            androidx.compose.material3.Surface(
                color = accentColor.copy(alpha = 0.16f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(
                        imageVector = iconVector,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ActiveModuleConfigSheet(
    activeModule: Int,
    onClose: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current

    when (activeModule) {
        1 -> {
            val enabled = com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled
            val threshold = com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes
            val elapsed = com.dashpilotauto.app.service.DeadTimeMonitor.elapsedMinutes()
            val options = listOf(5, 10, 15, 20)

            androidx.compose.material3.Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Zona Fría • Tiempo Muerto", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Sin ofertas: $elapsed min • Alerta: $threshold min", color = Color(0xFF94A3B8), fontSize = 12.sp)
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        options.forEach { mins ->
                            val selected = threshold == mins
                            androidx.compose.material3.Button(
                                onClick = { com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes = mins },
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF1E293B),
                                    contentColor = if (selected) Color(0xFF0F172A) else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Button(
                            onClick = {
                                com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                                android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1E293B),
                                contentColor = Color(0xFF38BDF8)
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reiniciar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        androidx.compose.material3.Button(
                            onClick = onClose,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF334155),
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cerrar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        2 -> {
            val enabled = com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled
            val localeTag = com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
            val lastText = com.dashpilotauto.app.service.VoiceCommandController.lastRecognizedText
            val lastCmd = com.dashpilotauto.app.service.VoiceCommandController.lastTriggeredCommand

            androidx.compose.material3.Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Comandos de Voz Manos Libres", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Aceptar • Rechazar • Llegada • Pausar", color = Color(0xFF94A3B8), fontSize = 12.sp)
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
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("es-US" to "Español", "en-US" to "English").forEach { (tag, label) ->
                            val selected = localeTag == tag
                            androidx.compose.material3.Button(
                                onClick = { com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag = tag },
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = if (selected) Color(0xFF10B981) else Color(0xFF1E293B),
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
                        text = "Último: ${lastText.ifBlank { "Ninguno" }} • ${lastCmd?.name ?: "—"}",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        androidx.compose.material3.Button(
                            onClick = {
                                if (com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
                                    com.dashpilotauto.app.service.VoiceCommandController.startListening(context, localeTag)
                                    android.widget.Toast.makeText(context, "Escuchando voz...", android.widget.Toast.LENGTH_SHORT).show()
                                } else {
                                    android.widget.Toast.makeText(context, "Activa comandos de voz primero", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Escuchar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        androidx.compose.material3.Button(
                            onClick = {
                                com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                                android.widget.Toast.makeText(context, "Voz detenida", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B), contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Detener", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        androidx.compose.material3.Button(
                            onClick = onClose,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF334155), contentColor = Color.White),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cerrar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        3 -> {
            val enabled = com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp
            val lastEv = com.dashpilotauto.app.service.DeliveryEvidenceManager.lastEvidence
            val count = com.dashpilotauto.app.service.DeliveryEvidenceManager.capturedCount

            val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
                contract = androidx.activity.result.contract.ActivityResultContracts.TakePicturePreview()
            ) { bitmap ->
                if (bitmap != null) {
                    val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(context, bitmap)
                    if (saved != null) {
                        android.widget.Toast.makeText(context, "Evidencia guardada (${saved.timestampText})", android.widget.Toast.LENGTH_LONG).show()
                    } else {
                        android.widget.Toast.makeText(context, "No se pudo guardar la evidencia", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }
            }

            androidx.compose.material3.Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.45f)),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Evidencia de Entrega • Foto + GPS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("Pictures/DashPilotEvidence • Capturas: $count", color = Color(0xFF94A3B8), fontSize = 12.sp)
                        }
                        androidx.compose.material3.Switch(
                            checked = enabled,
                            onCheckedChange = { com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp = it }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (lastEv != null) "Última: ${lastEv.timestampText} • ${lastEv.gpsText}" else "Sin capturas en esta sesión",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.Button(
                            onClick = {
                                if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                                    cameraLauncher.launch(null)
                                } else {
                                    android.widget.Toast.makeText(context, "Activa evidencia primero", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFFBBF24), contentColor = Color(0xFF0F172A)),
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Text("Capturar Foto", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        androidx.compose.material3.Button(
                            onClick = onClose,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF334155), contentColor = Color.White),
                            modifier = Modifier.weight(0.6f)
                        ) {
                            Text("Cerrar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        else -> Unit
    }
}

@Composable
private fun NewModulesGridSection() {
    var selectedModule by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GridModuleTile(
                title = "Zona Fría",
                iconVector = androidx.compose.material.icons.Icons.Rounded.AcUnit,
                accentColor = Color(0xFF38BDF8),
                isSelected = selectedModule == 1,
                onClick = { selectedModule = if (selectedModule == 1) 0 else 1 },
                modifier = Modifier.weight(1f)
            )
            GridModuleTile(
                title = "Voz",
                iconVector = androidx.compose.material.icons.Icons.Rounded.Mic,
                accentColor = Color(0xFF10B981),
                isSelected = selectedModule == 2,
                onClick = { selectedModule = if (selectedModule == 2) 0 else 2 },
                modifier = Modifier.weight(1f)
            )
            GridModuleTile(
                title = "Evidencia",
                iconVector = androidx.compose.material.icons.Icons.Rounded.PhotoCamera,
                accentColor = Color(0xFFFBBF24),
                isSelected = selectedModule == 3,
                onClick = { selectedModule = if (selectedModule == 3) 0 else 3 },
                modifier = Modifier.weight(1f)
            )
        }

        if (selectedModule != 0) {
            ActiveModuleConfigSheet(
                activeModule = selectedModule,
                onClose = { selectedModule = 0 }
            )
        }
    }
}
'''

stxt = stxt.rstrip() + "\n" + grid_modules_ui + "\n"

# Insertar NewModulesGridSection() dentro del composable principal
main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+[A-Za-z0-9_]*Screen[A-Za-z0-9_]*\s*\([^)]*\)\s*\{)", stxt)
if not main_fn:
    main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+[A-Za-z0-9_]+\s*\([^)]*\)\s*\{)", stxt)

if main_fn:
    idx = main_fn.end()
    stxt = stxt[:idx] + "\n    NewModulesGridSection()" + stxt[idx:]

screen_path.write_text(stxt, encoding="utf-8")
print("OK: Cuadros Zona Fría, Voz y Evidencia añadidos a la cuadrícula.")
PYEOF
}

log_green "[ 20%] Integrando cuadros Zona Fría, Voz y Evidencia en la cuadrícula de DashPilotAuto..."
git add -A
git commit -m "BACKUP before v3.22.51 grid module tiles" || true
apply_grid_tiles_fix

BUILD_LOG="/tmp/dashpilot_v32251_build.log"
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
  echo "No se pudo compilar v3.22.51."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.51 (32251)..."
bash scripts/build_and_publish_release.sh "3.22.51" "32251" "Añade cuadros con ícono para Zona Fría, Voz y Evidencia con paneles ajustables y configurables en DashPilotScreen."

log_green "[100%] Build succesfull"
