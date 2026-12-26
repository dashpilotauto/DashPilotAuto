from pathlib import Path
import shutil

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

def backup_and_read(rel_path: str):
    p = base / rel_path
    if not p.is_file():
        raise FileNotFoundError(f"No se encontró: {p}")
    shutil.copy2(p, p.with_suffix(p.suffix + ".bak_accept_delay"))
    return p, p.read_text(encoding="utf-8")

def replace_exact(src: str, old: str, new: str, label: str) -> str:
    if old not in src:
        raise RuntimeError(f"No se encontró el bloque esperado en {label}")
    return src.replace(old, new, 1)

# 1. AppPrefs.kt: agregar switch de habilitación para Espera Auto-Aceptar
p_prefs, s_prefs = backup_and_read("data/AppPrefs.kt")
if "fun isAutoAcceptDelayEnabled(" not in s_prefs:
    s_prefs = replace_exact(
        s_prefs,
        '''    fun getAutoAcceptDelaySec(context: Context): Int {
        init(context)
        return prefs.getInt("auto_accept_delay_sec", 0).coerceIn(0, 15)
    }''',
        '''    fun isAutoAcceptDelayEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("auto_accept_delay_on", false)
    }

    fun setAutoAcceptDelayEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("auto_accept_delay_on", enabled).apply()
    }

    fun getAutoAcceptDelaySec(context: Context): Int {
        init(context)
        return prefs.getInt("auto_accept_delay_sec", 0).coerceIn(0, 15)
    }''',
        "AppPrefs.kt (isAutoAcceptDelayEnabled)"
    )
    p_prefs.write_text(s_prefs, encoding="utf-8")

# 2. DashPilotScreen.kt: agregar fila "Espera Auto-Aceptar (seg)" arriba de "Espera Capa 1 (seg)"
p_ui, s_ui = backup_and_read("ui/DashPilotScreen.kt")
s_ui = replace_exact(
    s_ui,
    '''    var step1DelayOn by remember { mutableStateOf(AppPrefs.isStep1DelayEnabled(context)) }
    var step1DelayText by remember { mutableStateOf(AppPrefs.getActionDelay(context).toString()) }''',
    '''    var acceptDelayOn by remember { mutableStateOf(AppPrefs.isAutoAcceptDelayEnabled(context)) }
    var acceptDelayText by remember { mutableStateOf(AppPrefs.getAutoAcceptDelaySec(context).toString()) }

    var step1DelayOn by remember { mutableStateOf(AppPrefs.isStep1DelayEnabled(context)) }
    var step1DelayText by remember { mutableStateOf(AppPrefs.getActionDelay(context).toString()) }''',
    "DashPilotScreen.kt (state vars)"
)
s_ui = replace_exact(
    s_ui,
    '''        AppPrefs.setStep1DelayEnabled(context, step1DelayOn)
        step1DelayText.trim().toIntOrNull()?.let { AppPrefs.setActionDelay(context, it) }''',
    '''        AppPrefs.setAutoAcceptDelayEnabled(context, acceptDelayOn)
        acceptDelayText.trim().toIntOrNull()?.let { AppPrefs.setAutoAcceptDelaySec(context, it) }

        AppPrefs.setStep1DelayEnabled(context, step1DelayOn)
        step1DelayText.trim().toIntOrNull()?.let { AppPrefs.setActionDelay(context, it) }''',
    "DashPilotScreen.kt (applyTypedConfig)"
)
s_ui = replace_exact(
    s_ui,
    '''            TypedFilterRow(theme, "Espera Capa 1 (seg)", step1DelayText, step1DelayOn, KeyboardType.Number,
                onValueChange = { step1DelayText = it }, onToggle = { step1DelayOn = it; applyTypedConfig() })''',
    '''            TypedFilterRow(theme, "Espera Auto-Aceptar (seg)", acceptDelayText, acceptDelayOn, KeyboardType.Number,
                onValueChange = { acceptDelayText = it }, onToggle = { acceptDelayOn = it; applyTypedConfig() })
            TypedFilterRow(theme, "Espera Capa 1 (seg)", step1DelayText, step1DelayOn, KeyboardType.Number,
                onValueChange = { step1DelayText = it }, onToggle = { step1DelayOn = it; applyTypedConfig() })''',
    "DashPilotScreen.kt (TypedFilterRow)"
)
p_ui.write_text(s_ui, encoding="utf-8")

# 3. VerifiedRealActionAdapter.kt: usar Espera Auto-Aceptar cuando action == "ACCEPT"
p_adp, s_adp = backup_and_read("service/VerifiedRealActionAdapter.kt")
s_adp = replace_exact(
    s_adp,
    '''        val delay = if (AppPrefs.isStep1DelayEnabled(context)) AppPrefs.getActionDelay(context) * 1000L else 0L''',
    '''        val delay = if (action == "ACCEPT") {
            if (AppPrefs.isAutoAcceptDelayEnabled(context)) AppPrefs.getAutoAcceptDelaySec(context) * 1000L else 0L
        } else {
            if (AppPrefs.isStep1DelayEnabled(context)) AppPrefs.getActionDelay(context) * 1000L else 0L
        }''',
    "VerifiedRealActionAdapter.kt (offer delay)"
)
p_adp.write_text(s_adp, encoding="utf-8")

# 4. DashPilotAccessibilityService.kt: usar Espera Auto-Aceptar en simulador cuando shouldAccept == true
p_acc, s_acc = backup_and_read("service/DashPilotAccessibilityService.kt")
s_acc = replace_exact(
    s_acc,
    '''        val delaySecs = if (AppPrefs.isStep1DelayEnabled(applicationContext)) AppPrefs.getActionDelay(applicationContext) else 0''',
    '''        val acceptDelaySecs = if (AppPrefs.isAutoAcceptDelayEnabled(applicationContext)) AppPrefs.getAutoAcceptDelaySec(applicationContext) else 0
        val rejectDelaySecs = if (AppPrefs.isStep1DelayEnabled(applicationContext)) AppPrefs.getActionDelay(applicationContext) else 0
        val delaySecs = if (shouldAccept) acceptDelaySecs else rejectDelaySecs''',
    "DashPilotAccessibilityService.kt (delaySecs)"
)
p_acc.write_text(s_acc, encoding="utf-8")

print("✅ Espera Auto-Aceptar agregada en Filtros y conectada en motor real y simulador.")
