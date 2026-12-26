#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
Y="\033[1;33m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }
log_yellow() { printf "${Y}%s\033[0m\n" "$1"; }

ADB_BIN=""
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
elif command -v adb >/dev/null 2>&1; then
  ADB_BIN="$(command -v adb)"
fi

log_green "[1/4] Respaldando v3.22.1 (APK + tag Git backup-v3.22.1)..."
mkdir -p backups
CURRENT_APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$CURRENT_APK" ]; then
  cp "$CURRENT_APK" "backups/DashPilotAuto-v3.22.1-backup.apk"
fi
git add -A
git commit -m "BACKUP v3.22.1: Snapshot before v3.22.2 all-in-one polish and new tabs" || true
git tag -f backup-v3.22.1 HEAD

log_green "[2/4] Actualizando versión a v3.22.2 (versionCode 32202)..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}32202", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.22.2{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[3/4] Aplicando mejoras visuales, temas OLED/Amber, resumen de jornada y pestañas Portones y Diagnóstico..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("DashPilotAuto • v3.22.1", "DashPilotAuto • v3.22.2")
txt = txt.replace("Versión instalada: v3.22.1 (32201)", "Versión instalada: v3.22.2 (32202)")
txt = txt.replace("if (info.latestVersionCode > 32201)", "if (info.latestVersionCode > 32202)")

# 1. Agrega pestañas PORTONES y DIAGNOSTICO a AppMenuTab si no existen
if "PORTONES(" not in txt:
    txt = txt.replace(
        'UPDATES("Updates", "Updates", Icons.Rounded.SystemUpdate)',
        'UPDATES("Updates", "Updates", Icons.Rounded.SystemUpdate),\n    PORTONES("Portones", "Portones", Icons.Rounded.Key),\n    DIAGNOSTICO("Diagnóstico", "Diagnóstico", Icons.Rounded.MonitorHeart)'
    )

# 2. Mejora contraste en campo URL de UpdatesTabSection
txt = txt.replace(
    'label = { Text("URL de manifiesto version.json", fontSize = 11.sp) },',
    'label = { Text("URL de manifiesto version.json", fontSize = 11.sp, color = theme.secondaryAccent) },'
)
if 'label = { Text("URL de manifiesto version.json", fontSize = 11.sp, color = theme.secondaryAccent) }' in txt and "colors = OutlinedTextFieldDefaults.colors" not in txt.split("URL de manifiesto version.json")[1][:320]:
    txt = txt.replace(
        'label = { Text("URL de manifiesto version.json", fontSize = 11.sp, color = theme.secondaryAccent) },\n                singleLine = true,',
        '''label = { Text("URL de manifiesto version.json", fontSize = 11.sp, color = theme.secondaryAccent) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedBorderColor = theme.primaryAccent,
                    unfocusedBorderColor = theme.borderColor
                ),'''
    )

# 3. Agrega composables PortonesTabSection y DiagnosticoTabSection + ramas en when (currentSelection)
extra_sections = """
@Composable
private fun PortonesTabSection(theme: AppThemeStyle) {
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
            }

            if (blockedStores.isNotEmpty()) {
                Text("Tiendas bloqueadas (${blockedStores.size}):", color = Color(0xFFF87171), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                blockedStores.forEach { st ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(st, color = theme.textPrimary, fontSize = 12.sp)
                        TextButton(onClick = {
                            DashPilotAdvancedStore.toggleBlockedMerchant(context, st)
                            refreshTick++
                        }) {
                            Text("Desbloquear", color = theme.secondaryAccent, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticoTabSection(theme: AppThemeStyle) {
    val context = LocalContext.current
    val bubble by AppPrefs.bubbleState.collectAsState()
    val isNight = remember { DashPilotAdvancedStore.isNightHoursNow() }
    var diagMsg by remember { mutableStateOf("Listo para probar voz TTS y estado del sistema.") }

    Card(
        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Diagnóstico en Vivo y Pruebas", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 15.sp)
            Text("Horario nocturno (8 PM - 6 AM): ${if (isNight) "Sí" else "No"}", color = theme.textSecondary, fontSize = 12.sp)
            Text("Última lectura: ${bubble.merchant.ifBlank { "Ninguna" }} • $${"%.2f".format(bubble.payout)} • ${"%.1f".format(bubble.miles)} mi", color = theme.textPrimary, fontSize = 12.sp)
            Text("Estado en burbuja: ${bubble.verdict.ifBlank { "En espera" }}", color = theme.secondaryAccent, fontSize = 12.sp)
            Text(diagMsg, color = Color(0xFFFBBF24), fontSize = 11.sp)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        DashPilotVoiceCopilot.speak(context, "Copiloto DashPilot listo. 14 dólares con 50 centavos, 3.2 millas, aceptada.", force = true)
                        diagMsg = "Prueba de voz TTS enviada en español."
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                ) {
                    Text("Probar Voz TTS", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        DashPilotAdvancedStore.setBubbleSnoozeUntilMs(context, 0L)
                        diagMsg = "Pausa temporal de burbuja limpiada."
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Quitar Pausa 5m", color = theme.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
"""

if "PortonesTabSection" not in txt:
    txt = txt + "\n" + extra_sections
    txt = txt.replace(
        "            AppMenuTab.UPDATES -> {\n                item { UpdatesTabSection(theme) }\n            }",
        """            AppMenuTab.UPDATES -> {
                item { UpdatesTabSection(theme) }
            }

            AppMenuTab.PORTONES -> {
                item { PortonesTabSection(theme) }
            }

            AppMenuTab.DIAGNOSTICO -> {
                item { DiagnosticoTabSection(theme) }
            }"""
    )

p.write_text(txt, encoding="utf-8")

# 4. Añade botón de copiar reporte de jornada en HistoryTabSection.kt
hp = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
if hp.exists():
    htxt = hp.read_text(encoding="utf-8")
    if "Copiar reporte" not in htxt and "Ganancia Neta y Analítica" in htxt:
        htxt = htxt.replace(
            'Text("+$5 Peaje", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)\n                        }',
            '''Text("+$5 Peaje", color = theme.secondaryAccent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                val report = "Hoy: $${"%.2f".format(todayEarnings)} | Semana: $${"%.2f".format(weeklyEarnings)} | Neto: $${"%.2f".format(netRealEarnings)} | $/mi: ${"%.2f".format(avgDpm)} | $/h: ${"%.2f".format(avgDph)}"
                                try {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Reporte", report))
                                } catch (_: Exception) {}
                            },
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                        ) {
                            Text("Copiar", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }'''
        )
        hp.write_text(htxt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.2 y guardando copia nombrada DashPilotAuto-v3.22.2-debug.apk..."
./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

BUILT_APK="app/build/outputs/apk/debug/app-debug.apk"
NAMED_APK="app/build/outputs/apk/debug/DashPilotAuto-v3.22.2-debug.apk"
cp "$BUILT_APK" "$NAMED_APK"
cp "$NAMED_APK" "backups/DashPilotAuto-v3.22.2-debug.apk"

if [ -n "$ADB_BIN" ]; then
  "$ADB_BIN" -d install -r -d "$NAMED_APK" || log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
else
  log_yellow "APK compilado en $NAMED_APK. Instálalo con adb o RUN en Android Studio."
fi

git add -A
git commit -m "FEAT v3.22.2: All-in-one polish, Portones and Diagnostico tabs, TTS test, and quick shift report copy" || true
git push origin main || true
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.2 COMPILADO"
log_green "Respaldo v3.22.1: backups/DashPilotAuto-v3.22.1-backup.apk (tag: backup-v3.22.1)"
log_green "APK v3.22.2: $NAMED_APK"
log_green "=========================================================="
