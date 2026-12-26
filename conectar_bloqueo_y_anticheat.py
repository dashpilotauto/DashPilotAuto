from pathlib import Path
import re

base = Path("app/src/main/java/com/dashpilotauto/app")
am_s = (base / "billing/AuthManager.kt").read_text(encoding="utf-8")
dp_path = base / "ui/DashPilotScreen.kt"
dp_s = dp_path.read_text(encoding="utf-8")

# Detectar funciones reales en AuthManager para re-sincronizar y cerrar sesión
m_sync = re.search(r'fun\s+(syncProfile|refresh\w*|check\w*)\s*\(\s*context\s*:', am_s)
sync_call = f"com.dashpilotauto.app.billing.AuthManager.{m_sync.group(1)}(context)" if m_sync else ""
m_logout = re.search(r'fun\s+(logout|signOut)\s*\(\s*(?:context\s*:)?', am_s)
if m_logout:
    logout_fn = m_logout.group(1)
    has_ctx = bool(re.search(rf'fun\s+{logout_fn}\s*\(\s*context\s*:', am_s))
    logout_call = f"com.dashpilotauto.app.billing.AuthManager.{logout_fn}({'context' if has_ctx else ''})"
else:
    logout_call = ""

# Detectar el nombre de la variable de AuthManager.state.collectAsState() en DashPilotScreen.kt
lines = dp_s.splitlines()
idx_auth_screen = next(i for i, l in enumerate(lines) if "AuthScreen(scrollable = true)" in l)
window = "\n".join(lines[max(0, idx_auth_screen - 40):idx_auth_screen])
m_var = re.search(r'val\s+(\w+)\s+by\s+(?:com\.dashpilotauto\.app\.billing\.)?AuthManager\.state\.collectAsState\(\)', window)
auth_var = m_var.group(1) if m_var else "authState"

# Buscar la línea del `if (!...isLoggedIn)` justo encima de AuthScreen(scrollable = true)
insert_idx = idx_auth_screen
for j in range(idx_auth_screen, max(0, idx_auth_screen - 6), -1):
    if "if (" in lines[j] or "if(" in lines[j]:
        insert_idx = j
        break

indent = lines[insert_idx][:len(lines[insert_idx]) - len(lines[insert_idx].lstrip())]

guard_block = f'''{indent}LaunchedEffect({auth_var}.isLoggedIn) {{
{indent}    if ({auth_var}.isLoggedIn) {{
{indent}        com.dashpilotauto.app.billing.AntiCheatGuard.runCheck(context)
{indent}    }}
{indent}}}
{indent}val isTempBlockedNow = {auth_var}.tempBlockedUntilMs > System.currentTimeMillis()
{indent}if ({auth_var}.isPermanentlyBlocked || isTempBlockedNow) {{
{indent}    com.dashpilotauto.app.billing.AccountBlockedScreen(
{indent}        isPermanent = {auth_var}.isPermanentlyBlocked,
{indent}        blockedUntilMs = {auth_var}.tempBlockedUntilMs,
{indent}        reason = {auth_var}.banReason.ifBlank {{ {auth_var}.error ?: "" }},
{indent}        onRetrySync = {{ {sync_call} }},
{indent}        onLogout = {{ {logout_call} }}
{indent}    )
{indent}    return
{indent}}}'''

if "AccountBlockedScreen(" not in dp_s:
    lines.insert(insert_idx, guard_block)
    dp_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"✅ AccountBlockedScreen y AntiCheatGuard conectados en DashPilotScreen.kt (var={auth_var}).")
else:
    print("ℹ️ AccountBlockedScreen ya estaba conectado en DashPilotScreen.kt.")
