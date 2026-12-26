from pathlib import Path
import re

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Auto-migración segura de tabla security_alerts y columnas last_seen_ms / ban_reason
migration_helper = '''
async function ensureSecuritySchema(db) {
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS security_alerts (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id TEXT,
      device_id TEXT,
      alert_type TEXT,
      severity TEXT DEFAULT 'HIGH',
      details TEXT,
      resolved INTEGER DEFAULT 0,
      created_at INTEGER
    )`).run();
  } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN last_seen_ms INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN ban_reason TEXT DEFAULT ''").run(); } catch (_) {}
}
'''

if "async function ensureSecuritySchema(" not in s:
    s = s.replace("export default {", migration_helper + "\nexport default {", 1)
    print("✅ Helper ensureSecuritySchema agregado.")

# 2. Actualizar last_seen_ms en /sync-profile
if 'url.pathname === "/sync-profile"' in s and "last_seen_ms" not in s.split('url.pathname === "/sync-profile"')[1][:1200]:
    s = s.replace(
        'if (request.method === "GET" && url.pathname === "/sync-profile") {',
        '''if (request.method === "GET" && url.pathname === "/sync-profile") {
      await ensureSecuritySchema(env.DB);
      const hbUser = url.searchParams.get("userId") || "";
      if (hbUser) {
        try { await env.DB.prepare("UPDATE users SET last_seen_ms = ? WHERE user_id = ?").bind(Date.now(), hbUser).run(); } catch (_) {}
      }''',
        1
    )
    print("✅ Heartbeat last_seen_ms conectado en /sync-profile.")

# 3. Endpoint POST /security-alert + validación anti-trampa en /sync-stats
if 'url.pathname === "/security-alert"' not in s:
    sec_endpoint = '''    if (request.method === "POST" && url.pathname === "/security-alert") {
      await ensureSecuritySchema(env.DB);
      const b = await request.json().catch(() => ({}));
      const uid = String(b.userId || "UNKNOWN").trim();
      const did = String(b.deviceId || "").trim();
      const atype = String(b.alertType || "ANTI_CHEAT").trim();
      const sev = String(b.severity || "HIGH").trim();
      const det = String(b.details || "").slice(0, 500);
      await env.DB.prepare(
        "INSERT INTO security_alerts (user_id, device_id, alert_type, severity, details, resolved, created_at) VALUES (?, ?, ?, ?, ?, 0, ?)"
      ).bind(uid, did, atype, sev, det, Date.now()).run();
      if (b.autoBlock === true && uid && uid !== "UNKNOWN") {
        await env.DB.prepare("UPDATE users SET is_banned = 1, ban_reason = ? WHERE user_id = ?")
          .bind(atype + ": " + det, uid).run();
      }
      return json({ ok: true });
    }

'''
    s = s.replace('    if (request.method === "POST" && url.pathname === "/sync-stats") {', sec_endpoint + '    if (request.method === "POST" && url.pathname === "/sync-stats") {', 1)
    print("✅ Endpoint POST /security-alert creado.")

# 4. Endpoints admin: /admin/alerts, /admin/resolve-alert, /admin/quick-ban
if 'url.pathname === "/admin/alerts"' not in s:
    admin_sec_routes = '''      if (request.method === "GET" && url.pathname === "/admin/alerts") {
        await ensureSecuritySchema(env.DB);
        const rows = await env.DB.prepare("SELECT * FROM security_alerts ORDER BY resolved ASC, created_at DESC LIMIT 80").all();
        return json({ ok: true, alerts: rows.results || [] });
      }
      if (request.method === "POST" && url.pathname === "/admin/resolve-alert") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        await env.DB.prepare("UPDATE security_alerts SET resolved = 1 WHERE id = ?").bind(Number(b.id || 0)).run();
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/quick-ban") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        const uid = String(b.userId || "").trim();
        const reason = String(b.reason || "Bloqueo por seguridad / Anti-Trampa").trim();
        if (uid) {
          await env.DB.prepare("UPDATE users SET is_banned = 1, ban_reason = ? WHERE user_id = ?").bind(reason, uid).run();
        }
        return json({ ok: true });
      }
'''
    s = s.replace(
        '      if (request.method === "POST" && url.pathname === "/admin/config") {',
        admin_sec_routes + '      if (request.method === "POST" && url.pathname === "/admin/config") {',
        1
    )
    print("✅ Rutas /admin/alerts, /admin/resolve-alert y /admin/quick-ban agregadas.")

p.write_text(s, encoding="utf-8")
print("✅ worker.js actualizado correctamente.")
