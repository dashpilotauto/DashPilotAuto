#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_visible_modules_fix() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if not screen_path.exists():
    print("ERROR: No se encontró DashPilotScreen.kt")
    raise SystemExit(1)

stxt = screen_path.read_text(encoding="utf-8")

# Asegurar imports necesarios en DashPilotScreen.kt
needed_imports = [
    "import androidx.compose.foundation.layout.*",
    "import androidx.compose.foundation.clickable",
    "import androidx.compose.material3.*",
    "import androidx.compose.runtime.*",
    "import androidx.compose.ui.Alignment",
    "import androidx.compose.ui.Modifier",
    "import androidx.compose.ui.graphics.Color",
    "import androidx.compose.ui.text.font.FontWeight",
    "import androidx.compose.ui.unit.dp",
    "import androidx.compose.ui.unit.sp",
    "import androidx.compose.material.icons.Icons",
    "import androidx.compose.material.icons.rounded.AcUnit",
    "import androidx.compose.material.icons.rounded.Mic",
    "import androidx.compose.material.icons.rounded.PhotoCamera",
    "import androidx.compose.material.icons.rounded.Tune"
]

for imp in needed_imports:
    if imp not in stxt and "package " in stxt:
        stxt = stxt.replace("package com.dashpilotauto.app.ui", f"package com.dashpilotauto.app.ui\n{imp}", 1)

# Limpiar definiciones previas duplicadas de los paneles/tabs para evitar conflictos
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
stxt = stxt.replace("\n    DashPilotModuleTabsBar()", "")

visible_block = '''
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
        Icon(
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModuleIconBadge(1, Color(0xFF38BDF8), "ZF")
                    Column {
                        Text("Zona Fría / Tiempo Muerto", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Sin ofertas: $elapsed min • Límite: $threshold min", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.deadTimeAlertEnabled = it
                        if (it) com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { mins ->
                    val selected = threshold == mins
                    Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.deadTimeThresholdMinutes = mins },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF334155),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("${mins}m", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    com.dashpilotauto.app.service.DeadTimeMonitor.resetStreak()
                    android.widget.Toast.makeText(context, "Contador de zona fría reiniciado", android.widget.Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = Color(0xFF38BDF8)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reiniciar contador", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModuleIconBadge(2, Color(0xFF10B981), "VOZ")
                    Column {
                        Text("Comandos de Voz Manos Libres", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Aceptar • Rechazar • Llegada • Pausar", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled = it
                        if (!it) com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("es-US" to "Español", "en-US" to "English").forEach { (tag, label) ->
                    val selected = localeTag == tag
                    Button(
                        onClick = { com.dashpilotauto.app.data.AppPrefs.voiceLocaleTag = tag },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (selected) Color(0xFF38BDF8) else Color(0xFF334155),
                            contentColor = if (selected) Color(0xFF0F172A) else Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Último: ${lastText.ifBlank { "Ninguno" }} • ${lastCmd?.name ?: "—"}",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        if (com.dashpilotauto.app.data.AppPrefs.voiceCommandsEnabled) {
                            com.dashpilotauto.app.service.VoiceCommandController.startListening(context, localeTag)
                            android.widget.Toast.makeText(context, "Escuchando voz...", android.widget.Toast.LENGTH_SHORT).show()
                        } else {
                            android.widget.Toast.makeText(context, "Activa comandos de voz primero", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981), contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Escuchar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = {
                        com.dashpilotauto.app.service.VoiceCommandController.stopListening()
                        android.widget.Toast.makeText(context, "Voz detenida", android.widget.Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF334155), contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Detener", fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
            val saved = com.dashpilotauto.app.service.DeliveryEvidenceManager.stampAndSaveEvidence(context, bitmap)
            if (saved != null) {
                android.widget.Toast.makeText(context, "Evidencia guardada (${saved.timestampText})", android.widget.Toast.LENGTH_LONG).show()
            } else {
                android.widget.Toast.makeText(context, "No se pudo guardar la evidencia", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModuleIconBadge(3, Color(0xFFFBBF24), "EVID")
                    Column {
                        Text("Evidencia de Entrega (Foto + GPS)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("Pictures/DashPilotEvidence • Total: $count", color = Color(0xFF94A3B8), fontSize = 12.sp)
                    }
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp = it }
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (lastEv != null) "Última: ${lastEv.timestampText} • ${lastEv.gpsText}" else "Sin capturas aún",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    if (com.dashpilotauto.app.data.AppPrefs.deliveryEvidenceAutoStamp) {
                        cameraLauncher.launch(null)
                    } else {
                        android.widget.Toast.makeText(context, "Activa evidencia primero", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color(0xFF0F172A)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Capturar Foto con Hora y GPS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DashPilotModuleTabsBar() {
    val tabLabels = listOf("General", "Zona Fría", "Comandos de Voz", "Evidencia Entrega")
    var selectedTab by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        ScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 4.dp,
            containerColor = Color(0xFF0F172A),
            contentColor = Color(0xFF38BDF8)
        ) {
            tabLabels.forEachIndexed { index, title ->
                val isSelected = selectedTab == index
                val activeTint = if (isSelected) Color(0xFF38BDF8) else Color(0xFF94A3B8)
                Tab(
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
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1 to "Zona Fría", 2 to "Voz", 3 to "Evidencia").forEach { (idx, shortTitle) ->
                val active = selectedTab == idx
                Button(
                    onClick = { selectedTab = idx },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (active) Color(0xFF1E293B) else Color(0xFF0F172A),
                        contentColor = if (active) Color(0xFF38BDF8) else Color(0xFFCBD5E1)
                    ),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModuleIconBadge(idx, if (active) Color(0xFF38BDF8) else Color(0xFF94A3B8), "")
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

stxt = stxt.rstrip() + "\n" + visible_block + "\n"

# Buscar cualquier función @Composable principal en DashPilotScreen.kt
main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+[A-Za-z0-9_]*Screen[A-Za-z0-9_]*\s*\([^)]*\)\s*\{)", stxt)
if not main_fn:
    main_fn = re.search(r"(@Composable\s+(?:fun|private fun)\s+[A-Za-z0-9_]+\s*\([^)]*\)\s*\{)", stxt)

if main_fn:
    idx = main_fn.end()
    stxt = stxt[:idx] + "\n    DashPilotModuleTabsBar()" + stxt[idx:]

screen_path.write_text(stxt, encoding="utf-8")
print("OK: DashPilotScreen.kt actualizado con pestañas e íconos.")
PYEOF
}

log_green "[ 20%] Aplicando y verificando pestañas e íconos visibles en DashPilotScreen..."
apply_visible_modules_fix

BUILD_LOG="/tmp/dashpilot_v32250_build.log"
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
  echo "No se pudo compilar el Paso 6."
  exit 1
fi

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.50 (32250)..."
bash scripts/build_and_publish_release.sh "3.22.50" "32250" "Asegura visualización de pestañas Zona Fría, Comandos de Voz y Evidencia Entrega con íconos en DashPilotScreen."

log_green "[100%] Build succesfull"
