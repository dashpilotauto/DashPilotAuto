from pathlib import Path
import re

p = Path("app/src/main/java/com/dashpilotauto/app/ui/GamificationTabScreen.kt")
s = p.read_text(encoding="utf-8")
orig = s

# 1. Inyectar authSync (estado en vivo desde Cloudflare /admin) justo después de val state by ...
if "AuthManager.state.collectAsState()" not in s:
    s, n = re.subn(
        r'(val\s+state\s+by\s+[^\n]+collectAsState\(\))',
        r'\1\n    val authSync by com.dashpilotauto.app.billing.AuthManager.state.collectAsState()',
        s,
        count=1
    )
    if n:
        print("✅ authSync inyectado en GamificationTabScreen.kt.")

# 2. Quitar la pestaña "Admin" de la lista de tabs
s_tab = re.sub(r',\s*"Admin"', '', s)
s_tab = re.sub(r',\s*\d+\s+to\s+"Admin"', '', s_tab)
if s_tab != s:
    s = s_tab
    print("✅ Botón/pestaña 'Admin' eliminado de la barra de pestañas.")

# 3. Sincronizar el título de Rango · Nivel y el XP con authSync
s_sync = re.sub(
    r'text\s*=\s*"\$\{[^}]+\}\s*·\s*NIVEL\s*\$\{[^}]+\}"',
    'text = "${authSync.rankTier.uppercase()} · NIVEL ${authSync.userLevel}"',
    s
)
if s_sync != s:
    s = s_sync
    print("✅ Encabezado Rango · Nivel sincronizado con /admin.")

s_xp = re.sub(
    r'text\s*=\s*"\$\{[^}]+\}\s*/\s*\$\{[^}]+\}\s*XP"',
    'text = "${authSync.xpPoints} XP • 💎 ${authSync.diamonds}"',
    s
)
if s_xp != s:
    s = s_xp
    print("✅ Contador de XP y Diamantes sincronizado con /admin.")

s_canje = re.sub(
    r'text\s*=\s*"XP Canjeable:\s*\$\{[^}]+\}"',
    'text = "Diamantes: ${authSync.diamonds} 💎"',
    s
)
if s_canje != s:
    s = s_canje
    print("✅ Texto de XP Canjeable actualizado a Diamantes sincronizados.")

if s != orig:
    p.write_text(s, encoding="utf-8")
    print("✅ GamificationTabScreen.kt guardado.")
else:
    print("⚠️ No se aplicaron cambios automáticos. Mostrando líneas clave:")
    for idx, line in enumerate(s.splitlines(), 1):
        if any(k in line for k in ['"Admin"', "NIVEL", "XP Canjeable", "collectAsState"]):
            print(f"{idx}: {line}")
