#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/4] Actualizando versión a v3.22.2 (versionCode 32202)..."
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

log_green "[2/4] Restaurando DashPilotScreen.kt desde HEAD para eliminar cortes rotos..."
git checkout HEAD -- app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt 2>/dev/null || true

log_green "[3/4] Aplicando menú 3-columnas deslizable limpio con Updates y creador de cuadros en DashPilotScreen.kt..."
python3 - <<'PYEOF'
import re
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace("3.21.7", "3.22.2").replace("32107", "32202")
txt = txt.replace("3.22.0", "3.22.2").replace("32200", "32202")
txt = txt.replace("3.22.1", "3.22.2").replace("32201", "32202")

# Asegura imports mínimos requeridos
req_imports = [
    "import androidx.compose.foundation.lazy.grid.GridCells",
    "import androidx.compose.foundation.lazy.grid.LazyVerticalGrid",
    "import androidx.compose.foundation.lazy.grid.items",
    "import androidx.compose.material.icons.rounded.Add",
    "import androidx.compose.material.icons.rounded.SystemUpdate",
    "import androidx.compose.material.icons.rounded.Bolt",
    "import androidx.compose.material.icons.rounded.Key",
    "import androidx.compose.material.icons.rounded.RecordVoiceOver",
    "import androidx.compose.material.icons.rounded.LocalGasStation",
    "import com.dashpilotauto.app.util.DashPilotAdvancedStore",
    "import com.dashpilotauto.app.util.DashPilotVoiceCopilot",
    "import com.dashpilotauto.app.util.ApkReleaseInfo"
]
for imp in req_imports:
    if imp not in txt:
        txt = re.sub(r"(package\s+[^\n]+\n)", r"\1" + imp + "\n", txt, count=1)

# Añade el componente independiente al final del archivo (nunca dentro de otra función)
standalone_grid_fn = """

@Composable
fun OpenScrollable3ColLauncherGrid(
    theme: AppThemeStyle,
    onSelectOriginalTabIndex: (Int) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showUpdatesModal by remember { mutableStateOf(false) }
    var showAddTileDialog by remember { mutableStateOf(false) }
    var newTileTitle by remember { mutableStateOf("") }
    var newTileTarget by remember { mutableStateOf("UPDATES") }
    var feedbackBanner by remember { mutableStateOf("") }

    var customExtraList by remember {
        mutableStateOf(
            DashPilotAdvancedStore.getCustomGridTiles(context)
                .filter { it.id.startsWith("user_") }
                .map { Triple(it.label, it.iconKey, it.tabKey) }
        )
    }

    data class LauncherBox(
        val title: String,
        val icon: androidx.compose.ui.graphics.vector.ImageVector,
        val action: () -> Unit
    )

    val baseBoxes = listOf(
        LauncherBox("Inicio", Icons.Rounded.Home) { onSelectOriginalTabIndex(0) },
        LauncherBox("Filtros", Icons.Rounded.Tune) { onSelectOriginalTabIndex(1) },
        LauncherBox("Mensajes", Icons.Rounded.Chat) { onSelectOriginalTabIndex(2) },
        LauncherBox("Historial", Icons.Rounded.History) { onSelectOriginalTabIndex(3) },
        LauncherBox("Usuarios", Icons.Rounded.Group) { onSelectOriginalTabIndex(4) },
        LauncherBox("Burbuja", Icons.Rounded.BubbleChart) { onSelectOriginalTabIndex(5) },
        LauncherBox("Paquetes", Icons.Rounded.Apps) { onSelectOriginalTabIndex(6) },
        LauncherBox("Temas", Icons.Rounded.Palette) { onSelectOriginalTabIndex(7) },
        LauncherBox("Simulador", Icons.Rounded.Speed) { onSelectOriginalTabIndex(8) },
        LauncherBox("Updates", Icons.Rounded.SystemUpdate) { showUpdatesModal = true },
        LauncherBox("Sniper", Icons.Rounded.Bolt) {
            val next = !DashPilotAdvancedStore.isFastSniperEnabled(context)
            DashPilotAdvancedStore.setFastSniperEnabled(context, next)
            feedbackBanner = "Acelerador Sniper: ${if (next) "ACTIVADO" else "APAGADO"}"
        },
        LauncherBox("Voz TTS", Icons.Rounded.RecordVoiceOver) {
            val next = !DashPilotAdvancedStore.isVoiceTtsEnabled(context)
            DashPilotAdvancedStore.setVoiceTtsEnabled(context, next)
            if (next) DashPilotVoiceCopilot.speak(context, "Copiloto por voz activado", force = true)
            feedbackBanner = "Copiloto Voz TTS: ${if (next) "ACTIVADO" else "APAGADO"}"
        },
        LauncherBox("PIN Portón", Icons.Rounded.Key) {
            val pin = DashPilotAdvancedStore.getLastDetectedPin(context)
            if (pin.isNotBlank()) {
                try {
                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("PIN", pin))
                } catch (_: Exception) {}
                feedbackBanner = "PIN copiado: $pin"
            } else {
                feedbackBanner = "Sin PIN detectado aún"
            }
        },
        LauncherBox("+$15 Gas", Icons.Rounded.LocalGasStation) {
            DashPilotAdvancedStore.addRouteExpense(context, "Gasolina", 15.0, "Acceso rápido")
            feedbackBanner = "Gasto +$15 Gasolina registrado"
        }
    )

    val userBoxes = customExtraList.map { (title, _, targetKey) ->
        val ic = when (targetKey) {
            "UPDATES" -> Icons.Rounded.SystemUpdate
            "BURBUJA" -> Icons.Rounded.BubbleChart
            "FILTROS" -> Icons.Rounded.Tune
            "MENSAJES" -> Icons.Rounded.Chat
            "HISTORIAL" -> Icons.Rounded.History
            else -> Icons.Rounded.Bolt
        }
        LauncherBox(title, ic) {
            when (targetKey) {
                "UPDATES" -> showUpdatesModal = true
                "FILTROS" -> onSelectOriginalTabIndex(1)
                "MENSAJES" -> onSelectOriginalTabIndex(2)
                "HISTORIAL" -> onSelectOriginalTabIndex(3)
                "BURBUJA" -> onSelectOriginalTabIndex(5)
                else -> showUpdatesModal = true
            }
        }
    }

    val allBoxes = baseBoxes + userBoxes + LauncherBox("+ Agregar", Icons.Rounded.Add) {
        showAddTileDialog = !showAddTileDialog
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (feedbackBanner.isNotBlank()) {
            Surface(
                color = theme.elevatedSurface,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            ) {
                Text(
                    text = feedbackBanner,
                    color = Color(0xFF4ADE80),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        if (showAddTileDialog) {
            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).border(1.dp, theme.borderColor, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Agregar Nuevo Cuadro al Menú", color = theme.secondaryAccent, fontWeight = FontWeight.Black, fontSize = 13.sp)
                    OutlinedTextField(
                        value = newTileTitle,
                        onValueChange = { newTileTitle = it },
                        label = { Text("Nombre del cuadro", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("UPDATES" to "Updates", "BURBUJA" to "Burbuja", "FILTROS" to "Filtros", "HISTORIAL" to "Caja").forEach { (k, lbl) ->
                            Button(
                                onClick = { newTileTarget = k },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (newTileTarget == k) theme.primaryAccent else theme.elevatedSurface)
                            ) { Text(lbl, fontSize = 10.sp, color = Color.White) }
                        }
                    }
                    Button(
                        onClick = {
                            val clean = newTileTitle.trim().ifBlank { "Updates" }
                            val updated = customExtraList + Triple(clean, "update", newTileTarget)
                            customExtraList = updated
                            DashPilotAdvancedStore.saveCustomGridTiles(
                                context,
                                updated.mapIndexed { idx, t -> DashPilotAdvancedStore.CustomGridTile("user_$idx", t.first, t.third, t.second) }
                            )
                            newTileTitle = ""
                            showAddTileDialog = false
                            feedbackBanner = "Cuadro '$clean' agregado (desliza abajo)"
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                    ) { Text("Crear Cuadro", color = Color.White, fontWeight = FontWeight.Bold) }
                }
            }
        }

        if (showUpdatesModal) {
            var manifestUrl by remember { mutableStateOf(DashPilotAdvancedStore.getSavedUpdateManifestUrl(context)) }
            var updStatus by remember { mutableStateOf("Versión actual: v3.22.2 (32202)") }
            var checking by remember { mutableStateOf(false) }
            var relInfo by remember { mutableStateOf<ApkReleaseInfo?>(null) }

            Card(
                colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp).border(1.dp, Color(0xFF4ADE80), RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Updates APK (Actualizar / Omitir)", color = Color(0xFF4ADE80), fontWeight = FontWeight.Black, fontSize = 14.sp)
                        TextButton(onClick = { showUpdatesModal = false }) { Text("Cerrar", color = theme.textSecondary, fontSize = 11.sp) }
                    }
                    Text(updStatus, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = manifestUrl,
                        onValueChange = { manifestUrl = it; DashPilotAdvancedStore.setSavedUpdateManifestUrl(context, it) },
                        label = { Text("URL version.json", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            checking = true
                            updStatus = "Buscando nueva versión..."
                            Thread {
                                val res = DashPilotAdvancedStore.fetchLatestReleaseSync(manifestUrl)
                                android.os.Handler(android.os.Looper.getMainLooper()).post {
                                    checking = false
                                    res.onSuccess { info ->
                                        relInfo = info
                                        updStatus = if (info.latestVersionCode > 32202) "Disponible: v${info.latestVersionName}" else "Estás al día (v${info.latestVersionName})"
                                    }.onFailure { e ->
                                        updStatus = "Error: ${e.message ?: "Sin red"}"
                                    }
                                }
                            }.start()
                        },
                        enabled = !checking,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = theme.primaryAccent)
                    ) { Text(if (checking) "Comprobando..." else "Comprobar Actualización", color = Color.White, fontWeight = FontWeight.Bold) }

                    val r = relInfo
                    if (r != null) {
                        Text(r.changelog, color = theme.textSecondary, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    if (r.apkUrl.isNotBlank()) {
                                        DashPilotAdvancedStore.enqueueApkDownload(context, r.apkUrl, r.latestVersionName)
                                        updStatus = "Descargando APK en notificaciones..."
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A))
                            ) { Text("Actualizar", color = Color.White, fontWeight = FontWeight.Bold) }
                            OutlinedButton(onClick = { relInfo = null }, modifier = Modifier.weight(1f)) {
                                Text("Omitir", color = theme.textSecondary)
                            }
                        }
                    }
                }
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            items(allBoxes) { box ->
                Surface(
                    color = theme.cardSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
                        .clickable { box.action() }
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(color = theme.elevatedSurface, shape = RoundedCornerShape(12.dp)) {
                            Icon(
                                imageVector = box.icon,
                                contentDescription = box.title,
                                tint = theme.secondaryAccent,
                                modifier = Modifier.padding(10.dp).size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = box.title,
                            color = theme.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
"""

if "fun OpenScrollable3ColLauncherGrid(" not in txt:
    txt = txt.rstrip() + "\n" + standalone_grid_fn

p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/4] Compilando APK v3.22.2 e instalando..."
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
git commit -m "FIX v3.22.2: Restore clean DashPilotScreen.kt and add standalone OpenScrollable3ColLauncherGrid" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.22.2 COMPILADO"
log_green "=========================================================="
