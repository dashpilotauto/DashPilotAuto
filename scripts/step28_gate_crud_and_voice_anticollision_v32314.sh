#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y aplicando edición/eliminación individual en Portones + anti-colisión de comandos..."
git add -A
git commit -m "BACKUP before v3.23.14 individual gate CRUD and command anti-collision" || true

python3 - <<'PYEOF'
from pathlib import Path

# 1. AppPrefs.kt: marcar PORTONES y VOZ con '*' rojo en el menú principal
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
ptxt = prefs_path.read_text(encoding="utf-8")
for old_list in [
    'val tabsWithNewFeatures = mutableStateListOf("INICIO", "VOZ", "FILTROS_AR", "BURBUJA")',
    'val tabsWithNewFeatures = mutableStateListOf("VOZ")',
    'val tabsWithNewFeatures = mutableStateListOf("VOZ", "BURBUJA", "FILTROS_AR")'
]:
    if old_list in ptxt:
        ptxt = ptxt.replace(old_list, 'val tabsWithNewFeatures = mutableStateListOf("PORTONES", "VOZ")')
prefs_path.write_text(ptxt, encoding="utf-8")

# 2. DashPilotAdvancedSuite.kt: agregar deleteGatePinByKey y updateGatePin
suite_path = Path("app/src/main/java/com/dashpilotauto/app/util/DashPilotAdvancedSuite.kt")
stxt = suite_path.read_text(encoding="utf-8")

anchor_suite = "    fun getLastDetectedPin(c: Context): String = p(c).getString(\"last_detected_pin\", \"\") ?: \"\""
crud_methods = '''    fun deleteGatePinByKey(c: Context, addressKey: String) {
        val list = getAllSavedGatePins(c).filterNot { it.addressKey == addressKey }
        val arr = JSONArray()
        list.forEach {
            val o = JSONObject()
            o.put("k", it.addressKey)
            o.put("a", it.displayAddress)
            o.put("p", it.pinCode)
            o.put("t", it.updatedAtMs)
            arr.put(o)
        }
        val latest = list.firstOrNull()?.pinCode.orEmpty()
        p(c).edit().putString("gate_vault_json", arr.toString()).putString("last_detected_pin", latest).apply()
    }

    fun updateGatePin(c: Context, oldKey: String, newAddr: String, newPin: String) {
        if (oldKey.isNotBlank()) {
            deleteGatePinByKey(c, oldKey)
        }
        saveGatePinForAddress(c, newAddr, newPin)
    }

    fun getLastDetectedPin(c: Context): String = p(c).getString("last_detected_pin", "") ?: ""'''

if "fun deleteGatePinByKey" not in stxt and anchor_suite in stxt:
    stxt = stxt.replace(anchor_suite, crud_methods, 1)
    suite_path.write_text(stxt, encoding="utf-8")
    print("OK: Métodos deleteGatePinByKey y updateGatePin añadidos en DashPilotAdvancedSuite.kt.")

# 3. DashPilotScreen.kt: permitir editar y eliminar cada tarjeta individualmente en PortonesTabSection
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
dtxt = screen_path.read_text(encoding="utf-8")

old_portones = '''private fun PortonesTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var addrInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    val savedPins = remember(refreshTick) { DashPilotAdvancedStore.getAllSavedGatePins(context) }
    val blockedStores = remember(refreshTick) { DashPilotAdvancedStore.getBlockedMerchants(context).toList().sorted() }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Bóveda de Portones / PIN y Tiendas", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
            OutlinedTextField(
                value = addrInput,
                onValueChange = { addrInput = it },
                label = { Text("Dirección o complejo (ej. 5811 Orchid Ln)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it },
                label = { Text("Código / PIN (#1144 o 4589)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    if (addrInput.isNotBlank() && pinInput.isNotBlank()) {
                        DashPilotAdvancedStore.saveGatePinForAddress(context, addrInput, pinInput)
                        addrInput = ""
                        pinInput = ""
                        refreshTick++
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
            ) {
                Text("Guardar PIN / Código", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }

            if (savedPins.isEmpty()) {
                Text("Aún no hay códigos guardados.", color = theme.textSecondary, fontSize = 12.sp)
            } else {
                savedPins.take(10).forEach { item ->
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            try {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", item.pinCode))
                            } catch (_: Exception) {}
                            DashPilotVoiceCopilot.speak(context, "Código ${item.pinCode} copiado")
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.displayAddress, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Toca para copiar PIN", color = theme.textSecondary, fontSize = 10.sp)
                            }
                            Text(item.pinCode, color = Color(0xFF4ADE80), fontSize = 14.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }
            }'''

new_portones = '''private fun PortonesTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var addrInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var editingKey by remember { mutableStateOf<String?>(null) }
    val savedPins = remember(refreshTick) { DashPilotAdvancedStore.getAllSavedGatePins(context) }
    val blockedStores = remember(refreshTick) { DashPilotAdvancedStore.getBlockedMerchants(context).toList().sorted() }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Bóveda de Portones / PIN y Tiendas", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 15.sp)
                Text("*", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 16.sp)
            }
            OutlinedTextField(
                value = addrInput,
                onValueChange = { addrInput = it },
                label = { Text("Dirección o complejo (ej. 5811 Orchid Ln)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it },
                label = { Text("Código / PIN (#1144 o 4589)", fontSize = 11.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (addrInput.isNotBlank() && pinInput.isNotBlank()) {
                            val currentEdit = editingKey
                            if (currentEdit != null) {
                                DashPilotAdvancedStore.updateGatePin(context, currentEdit, addrInput, pinInput)
                                editingKey = null
                            } else {
                                DashPilotAdvancedStore.saveGatePinForAddress(context, addrInput, pinInput)
                            }
                            addrInput = ""
                            pinInput = ""
                            refreshTick++
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                ) {
                    Text(
                        if (editingKey != null) "Actualizar Código *" else "Guardar PIN / Código",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
                if (editingKey != null) {
                    TextButton(onClick = {
                        editingKey = null
                        addrInput = ""
                        pinInput = ""
                    }) {
                        Text("Cancelar", color = Color(0xFFF87171), fontSize = 11.sp)
                    }
                }
            }

            if (savedPins.isEmpty()) {
                Text("Aún no hay códigos guardados.", color = theme.textSecondary, fontSize = 12.sp)
            } else {
                savedPins.forEach { item ->
                    Surface(
                        color = theme.elevatedSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().clickable {
                            try {
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", item.pinCode))
                            } catch (_: Exception) {}
                            DashPilotVoiceCopilot.speak(context, "Código ${item.pinCode} copiado")
                        }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.displayAddress, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Text("Toca tarjeta para copiar PIN", color = theme.textSecondary, fontSize = 10.sp)
                                }
                                Text(item.pinCode, color = Color(0xFF4ADE80), fontSize = 14.sp, fontWeight = FontWeight.Black)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = {
                                    editingKey = item.addressKey
                                    addrInput = item.displayAddress
                                    pinInput = item.pinCode
                                }) {
                                    Text("Editar *", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = {
                                    if (editingKey == item.addressKey) {
                                        editingKey = null
                                        addrInput = ""
                                        pinInput = ""
                                    }
                                    DashPilotAdvancedStore.deleteGatePinByKey(context, item.addressKey)
                                    refreshTick++
                                }) {
                                    Text("Eliminar *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }'''

if old_portones not in dtxt:
    raise SystemExit("ERROR: No se encontró el bloque exacto de PortonesTabSection en DashPilotScreen.kt")
dtxt = dtxt.replace(old_portones, new_portones, 1)
screen_path.write_text(dtxt, encoding="utf-8")
print("OK: Edición y eliminación individual por tarjeta aplicadas en PortonesTabSection.")

# 4. VoiceCommandController.kt: antirebote y bloqueo anti-colisión de comandos
vc_path = Path("app/src/main/java/com/dashpilotauto/app/service/VoiceCommandController.kt")
vtxt = vc_path.read_text(encoding="utf-8")

if "lastCommandExecutionMs" not in vtxt:
    vtxt = vtxt.replace(
        "    @Volatile\n    var hasActiveOfferDetected: Boolean = false",
        "    @Volatile\n    var hasActiveOfferDetected: Boolean = false\n\n    @Volatile\n    private var lastCommandExecutionMs: Long = 0L\n\n    @Volatile\n    private var isExecutingVoiceAction: Boolean = false",
        1,
    )
    anchor_exec = '''        if ((cmd == HandsFreeVoiceCommand.ACCEPT_OFFER || cmd == HandsFreeVoiceCommand.REJECT_OFFER) && !hasActiveOfferDetected) {
            lastStatusMessage = "Sin oferta activa en pantalla"
            return null
        }'''
    guard_exec = anchor_exec + '''
        val nowMs = System.currentTimeMillis()
        if (isExecutingVoiceAction || (cmd == lastTriggeredCommand && (nowMs - lastCommandExecutionMs) < 1800L)) {
            lastStatusMessage = "Anti-choque activo: comando reciente en curso"
            return null
        }
        isExecutingVoiceAction = true
        lastCommandExecutionMs = nowMs'''
    vtxt = vtxt.replace(anchor_exec, guard_exec, 1)
    vtxt = vtxt.replace(
        "        lastTriggeredCommand = cmd\n        lastStatusMessage = \"Ejecutado: ${cmd.name}\"",
        "        try {\n        lastTriggeredCommand = cmd\n        lastStatusMessage = \"Ejecutado: ${cmd.name}\"",
        1,
    )
    vtxt = vtxt.replace(
        "        return cmd\n    }",
        "        return cmd\n        } finally {\n            isExecutingVoiceAction = false\n        }\n    }",
        1,
    )
    vc_path.write_text(vtxt, encoding="utf-8")
    print("OK: Guardia anti-choque y ventana antirebote de 1.8s añadidos en VoiceCommandController.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32314_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.14 (32314)..."
bash scripts/build_and_publish_release.sh "3.23.14" "32314" "Edición y eliminación individual de tarjetas de código en Portones y guardia anti-choque/antirebote en comandos de voz."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.14 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
