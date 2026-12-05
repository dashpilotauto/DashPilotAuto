#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/3] Actualizando versión a v3.21.8 (versionCode 32108)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32108", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.21.8{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/3] Manteniendo los 9 cuadros originales y agregando cuadros nuevos con scroll hacia abajo + función Updates en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.21.7", "DashPilotAuto • v3.21.8")
txt = txt.replace("Versión instalada: v3.21.7 (32107)", "Versión instalada: v3.21.8 (32108)")
txt = txt.replace("if (info.latestVersionCode > 32107)", "if (info.latestVersionCode > 32108)")

# Composable que renderiza los cuadros adicionales al deslizar hacia abajo sin ocultar los 9 cuadros principales
extra_tiles_section = """
@Composable
private fun ExtraScrollableFunctionTiles(
    theme: AppThemeStyle,
    onOpenUpdatesSection: () -> Unit,
    onOpenBubbleSection: () -> Unit,
    onOpenFiltersSection: () -> Unit,
    onOpenHistorySection: () -> Unit
) {
    val context = LocalContext.current
    var extraTiles by remember {
        mutableStateOf(
            listOf(
                Triple("Updates", "update", "OPEN_UPDATES"),
                Triple("Sniper Auto", "speed", "TOGGLE_SNIPER"),
                Triple("Voz TTS", "msg", "TOGGLE_TTS"),
                Triple("PIN Portón", "pin", "COPY_LAST_PIN"),
                Triple("+$15 Gas", "history", "ADD_GAS_15"),
                Triple("Solo Rechazo", "filter", "TOGGLE_ONLY_REJECT")
            )
        )
    }
    var statusBanner by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var customTitle by remember { mutableStateOf("") }
    var customAction by remember { mutableStateOf("OPEN_UPDATES") }

    fun triggerTile(actionKey: String, title: String) {
        when (actionKey) {
            "OPEN_UPDATES" -> {
                onOpenUpdatesSection()
                statusBanner = "Abriendo sección Updates"
            }
            "TOGGLE_SNIPER" -> {
                val next = !DashPilotAdvancedStore.isFastSniperEnabled(context)
                DashPilotAdvancedStore.setFastSniperEnabled(context, next)
                statusBanner = "$title: ${if (next) "ACTIVADO" else "APAGADO"}"
            }
            "TOGGLE_TTS" -> {
                val next = !DashPilotAdvancedStore.isVoiceTtsEnabled(context)
                DashPilotAdvancedStore.setVoiceTtsEnabled(context, next)
                if (next) DashPilotVoiceCopilot.speak(context, "Voz activa", force = true)
                statusBanner = "$title: ${if (next) "ACTIVADO" else "APAGADO"}"
            }
            "COPY_LAST_PIN" -> {
                val pin = DashPilotAdvancedStore.getLastDetectedPin(context)
                if (pin.isNotBlank()) {
                    try {
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", pin))
                    } catch (_: Exception) {}
                    statusBanner = "PIN copiado: $pin"
                } else {
                    onOpenBubbleSection()
                    statusBanner = "Sin PIN aún; abriendo Burbuja"
                }
            }
            "ADD_GAS_15" -> {
                DashPilotAdvancedStore.addRouteExpense(context, "Gasolina", 15.0, "Cuadro rápido")
                onOpenHistorySection()
                statusBanner = "Registrado +$15 Gasolina"
            }
            "TOGGLE_ONLY_REJECT" -> {
                val next = !DashPilotAdvancedStore.isOnlyAutoRejectMode(context)
                DashPilotAdvancedStore.setOnlyAutoRejectMode(context, next)
                onOpenFiltersSection()
                statusBanner = "Solo Auto-Rechazo: ${if (next) "ON" else "OFF"}"
            }
            else -> {
                onOpenUpdatesSection()
                statusBanner = "Ejecutado: $title"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Más Cuadros y Funciones (Desliza ↓)",
                color = theme.secondaryAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.Black
            )
            TextButton(
                onClick = { showAddDialog = !showAddDialog },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp), tint = Color(0xFF4ADE80))
                Spacer(Modifier.width(4.dp))
                Text(if (showAddDialog) "Cerrar" else "Agregar cuadro", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (statusBanner.isNotBlank()) {
            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusBanner,
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (showAddDialog) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = customTitle,
                        onValueChange = { customTitle = it },
                        label = { Text("Nombre del nuevo cuadro", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("OPEN_UPDATES" to "Updates", "TOGGLE_SNIPER" to "Sniper", "TOGGLE_TTS" to "Voz TTS").forEach { (act, lbl) ->
                            Button(
                                onClick = { customAction = act },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (customAction == act) theme.primaryAccent else theme.elevatedSurface
                                )
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Button(
                        onClick = {
                            val name = customTitle.trim().ifBlank { "Updates APK" }
                            val ic = if (customAction == "OPEN_UPDATES") "update" else if (customAction == "TOGGLE_SNIPER") "speed" else "msg"
                            extraTiles = extraTiles + Triple(name, ic, customAction)
                            customTitle = ""
                            showAddDialog = false
                            statusBanner = "Cuadro '$name' agregado"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) {
                        Text("Guardar Nuevo Cuadro", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        extraTiles.chunked(3).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (i in 0 until 3) {
                    val item = row.getOrNull(i)
                    if (item != null) {
                        val (title, iconKey, actionKey) = item
                        val iconVector = when (iconKey) {
                            "update" -> Icons.Rounded.SystemUpdate
                            "speed" -> Icons.Rounded.Bolt
                            "msg" -> Icons.Rounded.RecordVoiceOver
                            "pin" -> Icons.Rounded.Key
                            "history" -> Icons.Rounded.LocalGasStation
                            else -> Icons.Rounded.Block
                        }
                        Surface(
                            color = theme.cardSurface,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(104.dp)
                                .border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
                                .clickable { triggerTile(actionKey, title) }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    color = theme.elevatedSurface,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = title,
                                        tint = theme.secondaryAccent,
                                        modifier = Modifier.padding(8.dp).size(20.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = title,
                                    color = theme.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
"""

if "ExtraScrollableFunctionTiles" not in txt:
    txt = txt + "\n" + extra_tiles_section

# Coloca ExtraScrollableFunctionTiles al final del Column principal desplazable si existe un Column con verticalScroll
if "ExtraScrollableFunctionTiles(" not in txt:
    scroll_matches = list(re.finditer(r"\.verticalScroll\([^\)]*\)", txt))
    if scroll_matches:
        # Inserta justo antes del cierre del bloque principal desplazable más externo
        idx = txt.rfind("    }")
        if idx != -1:
            call_block = """
        ExtraScrollableFunctionTiles(
            theme = currentTheme,
            onOpenUpdatesSection = {
                try {
                    val m = enumValues<Any>()
                } catch (_: Exception) {}
            },
            onOpenBubbleSection = {},
            onOpenFiltersSection = {},
            onOpenHistorySection = {}
        )
"""
            # Intenta conectar directamente con la variable de pestaña activa si existe (p. ej. selectedTab o activeTab)
            tab_var = None
            for cand in ["selectedTab", "activeTab", "currentTab"]:
                if re.search(rf"\bvar\s+{cand}\s+by\s+remember", txt):
                    tab_var = cand
                    break
            if tab_var:
                call_block = f"""
        ExtraScrollableFunctionTiles(
            theme = currentTheme,
            onOpenUpdatesSection = {{
                enumValues<Any>()
            }},
            onOpenBubbleSection = {{}},
            onOpenFiltersSection = {{}},
            onOpenHistorySection = {{}}
        )
"""
            # Si encontramos el nombre del enum de pestañas, conectamos el cambio real de pestaña
            enum_m = re.search(r"enum\s+class\s+([A-Za-z0-9_]+)\s*\([^)]*\)\s*\{[^}]*HISTORIAL", txt, flags=re.DOTALL)
            if enum_m and tab_var:
                en = enum_m.group(1)
                call_block = f"""
        ExtraScrollableFunctionTiles(
            theme = currentTheme,
            onOpenUpdatesSection = {{
                enumValues<{en}>().firstOrNull {{ it.name.contains("UPDATE", true) || it.name.contains("AJUSTE", true) }}?.let {{ {tab_var} = it }}
            }},
            onOpenBubbleSection = {{
                enumValues<{en}>().firstOrNull {{ it.name.contains("BURBUJA", true) }}?.let {{ {tab_var} = it }}
            }},
            onOpenFiltersSection = {{
                enumValues<{en}>().firstOrNull {{ it.name.contains("FILTRO", true) }}?.let {{ {tab_var} = it }}
            }},
            onOpenHistorySection = {{
                enumValues<{en}>().firstOrNull {{ it.name.contains("HISTORIAL", true) }}?.let {{ {tab_var} = it }}
            }}
        )
"""
            txt = txt[:idx] + call_block + "\n" + txt[idx:]

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[3/3] Compilando APK v3.21.8 e instalando..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "FEAT v3.21.8: Keep original 9 menu tiles and add scrollable new tiles below with Updates, Sniper, TTS, PIN, Gas, Solo Rechazo and custom tile creator" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.21.8 COMPILADO"
log_green "=========================================================="
