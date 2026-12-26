#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_native_enum_tiles() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
stxt = screen_path.read_text(encoding="utf-8")

# 1. Limpiar inyecciones sueltas anteriores que no estaban en el enum
for fn_name in (
    "GridModuleTile",
    "ActiveModuleConfigSheet",
    "NewModulesGridSection",
    "ZonaFriaTabSection",
    "VozTabSection",
    "EvidenciaTabSection",
):
    stxt = re.sub(
        rf"(?ms)@Composable\s+private\s+fun\s+{fn_name}\(.*?\n\}}\s*(?=\n@Composable|\Z)",
        "",
        stxt,
    )
stxt = stxt.replace("\n    NewModulesGridSection()", "")

# 2. Asegurar imports de íconos necesarios
for imp in (
    "import androidx.compose.material.icons.rounded.AcUnit",
    "import androidx.compose.material.icons.rounded.Mic",
    "import androidx.compose.material.icons.rounded.PhotoCamera",
):
    if imp not in stxt:
        stxt = stxt.replace(
            "import androidx.compose.material.icons.Icons",
            f"import androidx.compose.material.icons.Icons\n{imp}",
            1,
        )

# 3. Detectar el nombre real del enum que contiene DIAGNOSTICO
enum_match = re.search(r"enum\s+class\s+([A-Za-z0-9_]+)\s*\(", stxt)
if not enum_match:
    print("ERROR: No se encontró el enum de pestañas en DashPilotScreen.kt")
    raise SystemExit(1)
enum_name = enum_match.group(1)

# 4. Añadir ZONA_FRIA, VOZ y EVIDENCIA al enum justo después de DIAGNOSTICO
if "ZONA_FRIA(" not in stxt:
    diag_pattern = r'(DIAGNOSTICO\("Diagnóstico",\s*"Diagnóstico",\s*Icons\.Rounded\.MonitorHeart\))(\s*;?)'
    replacement = (
        r'\1,\n'
        r'    ZONA_FRIA("Zona Fría", "Zona Fría", Icons.Rounded.AcUnit),\n'
        r'    VOZ("Voz", "Voz", Icons.Rounded.Mic),\n'
        r'    EVIDENCIA("Evidencia", "Evidencia", Icons.Rounded.PhotoCamera)\2'
    )
    new_stxt, count = re.subn(diag_pattern, replacement, stxt, count=1)
    if count == 0:
        print("ERROR: No se pudo localizar DIAGNOSTICO en el enum.")
        raise SystemExit(1)
    stxt = new_stxt

# 5. Conectar las 3 ramas en el when que renderiza PortonesTabSection / Diagnostico
if "ZonaFriaTabSection(theme)" not in stxt:
    portones_branch = re.search(
        rf"(?m)^(\s*){re.escape(enum_name)}\.DIAGNOSTICO\s*->\s*\{{\s*\n.*?^\1\}}",
        stxt,
        flags=re.DOTALL,
    )
    if portones_branch:
        indent = portones_branch.group(1)
        new_branches = (
            f"\n{indent}{enum_name}.ZONA_FRIA -> {{\n"
            f"{indent}    item {{ ZonaFriaTabSection(theme) }}\n"
            f"{indent}}}\n"
            f"{indent}{enum_name}.VOZ -> {{\n"
            f"{indent}    item {{ VozTabSection(theme) }}\n"
            f"{indent}}}\n"
            f"{indent}{enum_name}.EVIDENCIA -> {{\n"
            f"{indent}    item {{ EvidenciaTabSection(theme) }}\n"
            f"{indent}}}"
        )
        stxt = stxt[:portones_branch.end()] + new_branches + stxt[portones_branch.end():]
    else:
        # Formato de una sola línea: Enum.DIAGNOSTICO -> item { ... }
        single_line = re.search(
            rf"(?m)^(\s*){re.escape(enum_name)}\.DIAGNOSTICO\s*->[^\n]+$",
            stxt,
        )
        if single_line:
            indent = single_line.group(1)
            new_branches = (
                f"\n{indent}{enum_name}.ZONA_FRIA -> item {{ ZonaFriaTabSection(theme) }}"
                f"\n{indent}{enum_name}.VOZ -> item {{ VozTabSection(theme) }}"
                f"\n{indent}{enum_name}.EVIDENCIA -> item {{ EvidenciaTabSection(theme) }}"
            )
            stxt = stxt[:single_line.end()] + new_branches + stxt[single_line.end():]
        else:
            print("ERROR: No se encontró la rama DIAGNOSTICO en el when.")
            raise SystemExit(1)

# 6. Añadir los 3 paneles configurables completos al final de DashPilotScreen.kt
sections_code = '''
@Composable
private fun ZonaFriaTabSection(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled
    val threshold = com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes
    val elapsed = com.dashpilotauto.app.service.DeadTimeMonitor.elapsedMinutes()
    val options = listOf(5, 10, 15, 20)

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.4f)),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Monitor de Tiempo Muerto • Zona Fría",
                        color = Color(0xFF38BDF8),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Sin ofertas: $elapsed min • Alerta al llegar a $threshold min",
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

            Spacer(modifier = Modifier.height(12.dp))
            Text("Umbral de espera antes de alertar", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { mins ->
                    val selected = threshold == mins
                    androidx.compose.material3.Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes = mins },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF1E293B),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${mins}m", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            androidx.compose.material3.Button(
                onClick = {
                    com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1E293B),
                    contentColor = Color(0xFF38BDF8)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador de espera", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun VozTabSection(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val enabled = com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled
    val localeTag = com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag
    val lastText = com.dashpilotauto.app.service.VoiceCommandController.lastRecognizedText
    val lastCmd = com.dashpilotauto.app.service.VoiceCommandController.lastTriggeredCommand

    androidx.compose.material3.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Comandos de Voz Manos Libres",
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Aceptar • Rechazar • Llegada • Pausar",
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

            Spacer(modifier = Modifier.height(12.dp))
            Text("Idioma de reconocimiento", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Último audio: ${lastText.ifBlank { "Ninguno" }} • Acción: ${lastCmd?.name ?: "—"}",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.Button(
                    onClick = {
                        if (com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
                            com.dashpilotauto.app.service.VoiceCommandController.startListening(context, localeTag)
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
private fun EvidenciaTabSection(theme: AppThemeStyle) {
    val context = androidx.compose.ui.platform.LocalContext.current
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
            .padding(vertical = 8.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = Color(0xFF111C2E)),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.4f)),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Evidencia de Entrega • Foto + Hora + GPS",
                        color = Color(0xFFFBBF24),
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "Álbum: Pictures/DashPilotEvidence • Capturas: $count",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = enabled,
                    onCheckedChange = { com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp = it }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = if (lastEv != null) {
                    "Última: ${lastEv.timestampText} • ${lastEv.gpsText}"
                } else {
                    "Sin evidencias capturadas en esta sesión"
                },
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))

            androidx.compose.material3.Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(context, "Activa primero la evidencia de entrega", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFBBF24),
                    contentColor = Color(0xFF0F172A)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Capturar Foto de Evidencia (Hora + GPS)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
'''

stxt = stxt.rstrip() + "\n" + sections_code + "\n"
screen_path.write_text(stxt, encoding="utf-8")
print(f"OK: ZONA_FRIA, VOZ y EVIDENCIA añadidos al enum {enum_name} y conectados en DashPilotScreen.kt.")
PYEOF
}

log_green "[ 20%] Añadiendo Zona Fría, Voz y Evidencia al menú 3x3 nativo..."
git add -A
git commit -m "BACKUP before v3.22.52 native enum menu tiles" || true
apply_native_enum_tiles

BUILD_LOG="/tmp/dashpilot_v32252_build.log"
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
  echo "No se pudo compilar v3.22.52."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.52 (32252)..."
bash scripts/build_and_publish_release.sh "3.22.52" "32252" "Añade cuadros nativos Zona Fría, Voz y Evidencia al menú 3x3 con sus paneles configurables."

log_green "[100%] Build succesfull"
