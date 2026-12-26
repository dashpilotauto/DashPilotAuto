from pathlib import Path
import re
import subprocess

root = Path.cwd()
base = root / "app/src/main/java/com/dashpilotauto/app"

# 1. Asegurar URL real del Worker y ANDROID_ID del Samsung en LicenseManager.kt
lm_path = base / "billing/LicenseManager.kt"
s_lm = lm_path.read_text(encoding="utf-8")

s_lm = s_lm.replace(
    "https://dashpilot-billing.TU-SUBDOMINIO.workers.dev",
    "https://dashpilot-billing.ofrankandrade.workers.dev"
)

# Verificar si el Samsung está conectado por ADB para garantizar que su ID esté en OWNER_DEVICE_IDS
try:
    adb_id = subprocess.check_output(
        ["adb", "shell", "settings", "get", "secure", "android_id"],
        text=True,
        stderr=subprocess.DEVNULL
    ).strip()
    if adb_id and adb_id.lower() != "null" and adb_id not in s_lm:
        if "emptySet()" in s_lm:
            s_lm = s_lm.replace("emptySet()", f'setOf("{adb_id}")')
        else:
            s_lm = re.sub(
                r'setOf\(([^)]*)\)',
                lambda m: f'setOf({m.group(1)}, "{adb_id}")',
                s_lm,
                count=1
            )
        print(f"👑 ANDROID_ID {adb_id} confirmado en lista blanca de dueño.")
except Exception:
    print("ℹ️ ADB no conectado; se conserva la lista blanca actual en LicenseManager.kt.")

lm_path.write_text(s_lm, encoding="utf-8")
print("✅ LicenseManager.kt verificado con URL real de Cloudflare.")

# 2. Conectar pestaña PAGOS y bloqueo de pantalla en DashPilotScreen.kt
screen_path = base / "ui/DashPilotScreen.kt"
s_sc = screen_path.read_text(encoding="utf-8")

# 2a. Agregar entrada PAGOS al enum de pestañas junto a BURBUJA
if "PAGOS(" not in s_sc:
    m_burbuja = re.search(r'(BURBUJA\([^\n]+\),)', s_sc)
    if m_burbuja:
        pagos_entry = (
            '\n    PAGOS("Pagos PRO", "PRO", "Licencia, planes y 3 días gratis", '
            'Icons.Rounded.Star, Color(0xFF22C55E)),'
        )
        s_sc = s_sc.replace(m_burbuja.group(1), m_burbuja.group(1) + pagos_entry, 1)
        print("✅ Pestaña PAGOS agregada al enum en DashPilotScreen.kt.")
    else:
        print("⚠️ No se encontró la línea del enum BURBUJA en DashPilotScreen.kt.")

# 2b. Conectar el contenido de la pestaña PAGOS en el when(...)
if "StripePaywallScreen()" not in s_sc:
    # Buscar rama del when que termina con -> BubbleTabSection(
    m_when = re.search(r'(\.BURBUJA\s*->\s*\{?[^\n]*)', s_sc)
    if m_when:
        # Insertar la rama PAGOS justo antes de .BURBUJA
        branch = 'PAGOS -> com.dashpilotauto.app.billing.StripePaywallScreen()\n'
        # Detectar si usa prefijo de enum (ej. DashTab.BURBUJA ->)
        prefix_match = re.search(r'([A-Za-z0-9_]+)\.BURBUJA\s*->', s_sc)
        if prefix_match:
            enum_name = prefix_match.group(1)
            target = f"{enum_name}.BURBUJA ->"
            s_sc = s_sc.replace(
                target,
                f"{enum_name}.PAGOS -> com.dashpilotauto.app.billing.StripePaywallScreen()\n                {target}",
                1
            )
            print(f"✅ Rama {enum_name}.PAGOS conectada a StripePaywallScreen().")
        else:
            print("⚠️ No se detectó el prefijo del enum en el when de DashPilotScreen.kt.")

# 2c. Inicializar LicenseManager y activar bloqueo visual para dispositivos sin licencia
if "LicenseManager.initAndSync(" not in s_sc:
    # Buscar el primer @Composable fun DashPilotScreen(
    m_fun = re.search(r'(@Composable\s+fun\s+DashPilotScreen\s*\([^)]*\)\s*\{)', s_sc)
    if m_fun:
        gate_init = '''
    val licenseCtx = androidx.compose.ui.platform.LocalContext.current
    val licenseUi by com.dashpilotauto.app.billing.LicenseManager.state.collectAsState()
    LaunchedEffect(Unit) {
        com.dashpilotauto.app.billing.LicenseManager.initAndSync(licenseCtx)
    }
    if (!licenseUi.isUnlocked) {
        com.dashpilotauto.app.billing.StripePaywallScreen()
        return
    }
'''
        s_sc = s_sc.replace(m_fun.group(1), m_fun.group(1) + gate_init, 1)
        print("✅ Candado de interfaz (LicenseGate) activado en DashPilotScreen.kt.")
    else:
        print("⚠️ No se encontró la firma '@Composable fun DashPilotScreen('.")

screen_path.write_text(s_sc, encoding="utf-8")

# 3. Activar candado en FloatingOfferBubbleService.kt (no abre burbuja si no hay licencia)
fb_path = base / "service/FloatingOfferBubbleService.kt"
s_fb = fb_path.read_text(encoding="utf-8")
if "LicenseManager.isFeatureAllowed" not in s_fb:
    m_start = re.search(r'(override\s+fun\s+onStartCommand\s*\([^)]*\)\s*:\s*Int\s*\{)', s_fb)
    if m_start:
        guard = '''
        com.dashpilotauto.app.billing.LicenseManager.initAndSync(applicationContext)
        if (!com.dashpilotauto.app.billing.LicenseManager.isFeatureAllowed(com.dashpilotauto.app.billing.LicenseTier.BASIC)) {
            stopSelf()
            return START_NOT_STICKY
        }
'''
        s_fb = s_fb.replace(m_start.group(1), m_start.group(1) + guard, 1)
        fb_path.write_text(s_fb, encoding="utf-8")
        print("✅ Candado de licencia activado en FloatingOfferBubbleService.kt.")

# 4. Activar candado en DashPilotAccessibilityService.kt (no ejecuta autoclick si no hay licencia PRO)
acc_path = base / "service/DashPilotAccessibilityService.kt"
s_acc = acc_path.read_text(encoding="utf-8")
if "LicenseManager.isFeatureAllowed" not in s_acc:
    m_acc = re.search(r'(override\s+fun\s+onAccessibilityEvent\s*\([^)]*\)\s*\{)', s_acc)
    if m_acc:
        acc_guard = '''
        if (!com.dashpilotauto.app.billing.LicenseManager.isFeatureAllowed(com.dashpilotauto.app.billing.LicenseTier.PRO)) {
            return
        }
'''
        s_acc = s_acc.replace(m_acc.group(1), m_acc.group(1) + acc_guard, 1)
        # Inicializar en onServiceConnected
        m_conn = re.search(r'(override\s+fun\s+onServiceConnected\s*\(\s*\)\s*\{)', s_acc)
        if m_conn:
            s_acc = s_acc.replace(
                m_conn.group(1),
                m_conn.group(1) + "\n        com.dashpilotauto.app.billing.LicenseManager.initAndSync(applicationContext)\n",
                1
            )
        acc_path.write_text(s_acc, encoding="utf-8")
        print("✅ Candado de licencia PRO activado en DashPilotAccessibilityService.kt.")
