from pathlib import Path
import re

src_dir = Path("app/src/main/java/com/dashpilotauto/app")
target_file = None
target_text = None

for kt in src_dir.rglob("*.kt"):
    txt = kt.read_text(encoding="utf-8")
    if "Actualizador APK en la App" in txt:
        target_file = kt
        target_text = txt
        break

if not target_file:
    raise SystemExit("❌ No se encontró 'Actualizador APK en la App' en el proyecto.")

print(f"🎯 Pantalla encontrada en: {target_file}")

# Localizar la función @Composable que contiene "Actualizador APK en la App"
idx = target_text.index("Actualizador APK en la App")
fun_matches = list(re.finditer(r"fun\s+[A-Za-z0-9_]+\s*\([^)]*\)\s*\{", target_text[:idx]))
if not fun_matches:
    raise SystemExit("❌ No se encontró la declaración 'fun ... {' contenedora.")

fun_match = fun_matches[-1]
body_start = fun_match.end()  # justo después de '{'

# Balancear llaves para encontrar el cierre exacto de la función
depth = 1
pos = body_start
while pos < len(target_text) and depth > 0:
    ch = target_text[pos]
    if ch == "{":
        depth += 1
    elif ch == "}":
        depth -= 1
    pos += 1

if depth != 0:
    raise SystemExit("❌ No se pudo balancear las llaves de la función.")

body_end = pos - 1  # posición de la '}' de cierre

new_body = '''
    val otaCtx = androidx.compose.ui.platform.LocalContext.current
    val otaUi by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.syncInstalledInfo(otaCtx)
    }

    androidx.compose.material3.Surface(
        color = androidx.compose.ui.graphics.Color(0xFF0B1220),
        border = androidx.compose.foundation.BorderStroke(1.3.dp, androidx.compose.ui.graphics.Color(0xFF0284C7)),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        modifier = androidx.compose.ui.Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = androidx.compose.ui.Modifier.padding(16.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.material3.Text(
                text = "🚀 Actualizador OTA Oficial (GitHub Releases)",
                color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                fontSize = 15.sp
            )
            androidx.compose.material3.Text(
                text = "Instalada: v${otaUi.installedVersionName} (${otaUi.installedVersionCode})" +
                    if (otaUi.remoteVersionCode > 0) "  •  Remota: v${otaUi.remoteVersionName} (${otaUi.remoteVersionCode})" else "",
                color = androidx.compose.ui.graphics.Color(0xFFE2E8F0),
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                fontSize = 12.5.sp
            )
            androidx.compose.material3.Text(
                text = "Fuente: ${com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.VERSION_JSON_URL}",
                color = androidx.compose.ui.graphics.Color(0xFF94A3B8),
                fontSize = 11.sp
            )

            if (otaUi.isDownloading) {
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { otaUi.progress },
                    color = androidx.compose.ui.graphics.Color(0xFF38BDF8),
                    trackColor = androidx.compose.ui.graphics.Color(0xFF1E293B),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                )
            }

            if (otaUi.statusMessage.isNotBlank()) {
                androidx.compose.material3.Text(
                    text = otaUi.statusMessage,
                    color = androidx.compose.ui.graphics.Color(0xFF7DD3FC),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }

            if (otaUi.errorMessage.isNotBlank()) {
                androidx.compose.material3.Text(
                    text = otaUi.errorMessage,
                    color = androidx.compose.ui.graphics.Color(0xFFF87171),
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            val pending = otaUi.updateAvailable
            if (pending != null) {
                androidx.compose.material3.Surface(
                    color = androidx.compose.ui.graphics.Color(0xFF111C33),
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                ) {
                    androidx.compose.foundation.layout.Column(
                        modifier = androidx.compose.ui.Modifier.padding(12.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = "Nueva versión disponible: v${pending.versionName}",
                            color = androidx.compose.ui.graphics.Color(0xFF4ADE80),
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                            fontSize = 13.5.sp
                        )
                        pending.changelog.take(5).forEach { line ->
                            androidx.compose.material3.Text(
                                text = "• $line",
                                color = androidx.compose.ui.graphics.Color(0xFFCBD5E1),
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            if (otaUi.downloadCompleted) {
                androidx.compose.material3.Button(
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.installDownloadedApk(otaCtx) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF16A34A)
                    ),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text(
                        text = "📲 Instalar nueva actualización",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
                        fontSize = 13.sp
                    )
                }
            } else if (pending != null) {
                androidx.compose.material3.Button(
                    enabled = !otaUi.isDownloading,
                    onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.downloadUpdate(otaCtx) },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = androidx.compose.ui.graphics.Color(0xFF0284C7)
                    ),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Text(
                        text = if (otaUi.isDownloading) "Descargando ${(otaUi.progress * 100).toInt()}%..." else "⬇️ Descargar v${pending.versionName}",
                        color = androidx.compose.ui.graphics.Color.White,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            androidx.compose.material3.Button(
                enabled = !otaUi.isChecking && !otaUi.isDownloading,
                onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkManually(otaCtx) },
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = androidx.compose.ui.graphics.Color(0xFF1E293B)
                ),
                modifier = androidx.compose.ui.Modifier.fillMaxWidth()
            ) {
                androidx.compose.material3.Text(
                    text = if (otaUi.isChecking) "Buscando..." else "🔄 Buscar actualizaciones OTA",
                    color = androidx.compose.ui.graphics.Color.White,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    fontSize = 12.5.sp
                )
            }
        }
    }
'''

# Asegurar imports de collectAsState / getValue si faltan
updated = target_text[:body_start] + new_body + target_text[body_end:]
for imp in [
    "import androidx.compose.runtime.collectAsState",
    "import androidx.compose.runtime.getValue",
]:
    if imp not in updated:
        updated = re.sub(r"(package\s+[^\n]+\n)", rf"\1{imp}\n", updated, count=1)

target_file.write_text(updated, encoding="utf-8")
print(f"✅ Pantalla de Actualizaciones reemplazada por el panel OTA oficial en {target_file}.")
