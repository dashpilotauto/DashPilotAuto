from pathlib import Path
import shutil

base = Path.cwd() / "app/src/main/java/com/dashpilotauto/app"

# 1. Agregar checkManually() con feedback Toast en OtaAutoUpdaterEngine.kt
p_ota = base / "engine/OtaAutoUpdaterEngine.kt"
s_ota = p_ota.read_text(encoding="utf-8")
shutil.copy2(p_ota, p_ota.with_suffix(".kt.bak_ota_btn"))

if "fun checkManually(" not in s_ota:
    if "import android.widget.Toast" not in s_ota:
        s_ota = s_ota.replace(
            "import android.provider.Settings",
            "import android.os.Handler\nimport android.os.Looper\nimport android.provider.Settings\nimport android.widget.Toast",
            1
        )

    manual_fn = '''
    fun checkManually(context: Context) {
        val appCtx = context.applicationContext
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            Toast.makeText(appCtx, "🔄 Buscando actualizaciones OTA...", Toast.LENGTH_SHORT).show()
        }
        scope.launch {
            val result = runCatching {
                val currentCode = getInstalledVersionCode(appCtx)
                val conn = (URL(VERSION_JSON_URL).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 8000
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/json")
                }
                if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
                val raw = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(raw)

                val remoteCode = json.optInt("versionCode", 0)
                val apkUrl = json.optString("apkUrl", "").trim()
                if (remoteCode > currentCode && apkUrl.startsWith("http")) {
                    val notesArr = json.optJSONArray("changelog")
                    val notes = mutableListOf<String>()
                    if (notesArr != null) {
                        for (i in 0 until notesArr.length()) {
                            notes.add(notesArr.optString(i))
                        }
                    }
                    val info = OtaReleaseInfo(
                        versionCode = remoteCode,
                        versionName = json.optString("versionName", remoteCode.toString()),
                        title = json.optString("title", "Nueva actualización disponible"),
                        apkUrl = apkUrl,
                        sha256 = json.optString("sha256", "").trim().lowercase(),
                        forceUpdate = json.optBoolean("forceUpdate", false),
                        changelog = notes
                    )
                    _state.value = OtaUiState(updateAvailable = info, dismissed = false)
                    "UPDATE"
                } else {
                    "UP_TO_DATE"
                }
            }
            mainHandler.post {
                when (result.getOrNull()) {
                    "UPDATE" -> Unit
                    "UP_TO_DATE" -> Toast.makeText(appCtx, "✅ Ya tienes la última versión instalada.", Toast.LENGTH_SHORT).show()
                    else -> Toast.makeText(appCtx, "⚠️ No se pudo verificar OTA (revisa tu conexión).", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
'''
    anchor = "    fun dismissUpdate() {"
    if anchor not in s_ota:
        raise RuntimeError("No se encontró 'fun dismissUpdate()' en OtaAutoUpdaterEngine.kt")
    s_ota = s_ota.replace(anchor, manual_fn + "\n" + anchor, 1)
    p_ota.write_text(s_ota, encoding="utf-8")
    print("✅ checkManually() agregado en OtaAutoUpdaterEngine.kt.")

# 2. Agregar botón manual al final del panel 2G en DashPilotScreen.kt
p_ui = base / "ui/DashPilotScreen.kt"
s_ui = p_ui.read_text(encoding="utf-8")
shutil.copy2(p_ui, p_ui.with_suffix(".kt.bak_ota_btn"))

if "Buscar actualizaciones OTA" not in s_ui:
    target = '''            ToggleOnlyRow(theme, "Botones rápidos Semáforo de Tienda en burbuja", autoCfg.quickWaitLogEnabled, Color(0xFF22C55E)) { v ->
                com.dashpilotauto.app.engine.SamsungHealthAndAutoEngine.update(context) { it.copy(quickWaitLogEnabled = v) }
            }'''
    replacement = target + '''
            Button(
                onClick = { com.dashpilotauto.app.engine.OtaAutoUpdaterEngine.checkManually(context) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("🔄 Buscar actualizaciones OTA", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }'''
    if target not in s_ui:
        raise RuntimeError("No se encontró el bloque final del panel 2G en DashPilotScreen.kt")
    s_ui = s_ui.replace(target, replacement, 1)
    p_ui.write_text(s_ui, encoding="utf-8")
    print("✅ Botón 'Buscar actualizaciones OTA' agregado al panel 2G en DashPilotScreen.kt.")
