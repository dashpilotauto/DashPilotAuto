from pathlib import Path
import re

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

# 1. Limpiar .bak_ota* dentro de app/src
for bak in (root / "app/src").rglob("*.bak_ota*"):
    if bak.is_file():
        bak.unlink()
print("🧹 Archivos temporales .bak_ota* eliminados.")

# 2. Conectar tarjeta GitHub OTA al inicio de la pestaña UPDATES en DashPilotScreen.kt
p_ui = base / "ui/DashPilotScreen.kt"
s_ui = p_ui.read_text(encoding="utf-8")

if "GitHub Releases OTA (Automático)" not in s_ui:
    ota_card = '''
                val otaUi by com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.state.collectAsState()
                Surface(
                    color = Color(0xFF0F172A),
                    border = BorderStroke(1.2.dp, Color(0xFF0284C7)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "🚀 GitHub Releases OTA (Automático)",
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.Black,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Fuente: ${com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.VERSION_JSON_URL}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                        if (otaUi.isDownloading) {
                            LinearProgressIndicator(
                                progress = { otaUi.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (otaUi.statusMessage.isNotBlank()) {
                            Text(
                                text = otaUi.statusMessage,
                                color = Color(0xFF7DD3FC),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Button(
                            onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkManually(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("🔄 Buscar actualizaciones OTA (GitHub)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                        }
                    }
                }
'''

    # Buscar el caso `...UPDATES -> {` o `...UPDATES -> ComposableCall(...)`
    m_block = re.search(r"(\b\w+\.UPDATES\s*->\s*\{)", s_ui)
    if m_block:
        pos = m_block.end()
        s_ui = s_ui[:pos] + ota_card + s_ui[pos:]
        p_ui.write_text(s_ui, encoding="utf-8")
        print("✅ Tarjeta GitHub OTA inyectada en el bloque UPDATES de DashPilotScreen.kt.")
    else:
        m_single = re.search(r"(\b\w+\.UPDATES\s*->\s*)([^\n]+)", s_ui)
        if not m_single:
            raise RuntimeError("No se encontró el branch 'UPDATES ->' en DashPilotScreen.kt")
        wrapped = (
            f"{m_single.group(1)}{{\n"
            f"            Column(modifier = Modifier.fillMaxWidth()) {{\n"
            f"{ota_card}\n"
            f"                {m_single.group(2).strip()}\n"
            f"            }}\n"
            f"        }}"
        )
        s_ui = s_ui[:m_single.start()] + wrapped + s_ui[m_single.end():]
        p_ui.write_text(s_ui, encoding="utf-8")
        print("✅ Tarjeta GitHub OTA envuelta en el branch UPDATES de DashPilotScreen.kt.")
else:
    print("ℹ️ La pantalla Actualizaciones ya tenía la tarjeta GitHub OTA.")
