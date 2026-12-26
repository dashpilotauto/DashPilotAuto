from pathlib import Path

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Agregar tarjeta "Crear Usuario" en el HTML del Panel Admin
create_card = '''
    <div class="card">
      <h2>Crear nuevo usuario manualmente</h2>
      <div class="row">
        <input id="cEmail" placeholder="Correo electrónico" style="flex:1;min-width:170px">
        <input id="cPass" placeholder="Contraseña (mín 6)" style="width:150px">
        <input id="cName" placeholder="Nombre" style="width:140px">
        <input id="cPhone" placeholder="Teléfono" style="width:130px">
        <select id="cTier"><option value="none">Sin plan</option><option value="pro">PRO</option><option value="basic">BÁSICO</option><option value="elite">ÉLITE</option></select>
        <input id="cHours" type="number" value="0" style="width:85px" placeholder="Horas">
        <button onclick="createUser()">+ Crear Usuario</button>
      </div>
    </div>
'''

if 'id="cEmail"' not in s:
    s = s.replace('<div class="card">\n      <h2>Dar tiempo / Activar licencia manual</h2>',
                  create_card + '\n    <div class="card">\n      <h2>Dar tiempo / Activar licencia manual</h2>', 1)

# 2. Agregar botón Eliminar en cada fila y función JS createUser / deleteUser
if "function createUser()" not in s:
    s = s.replace(
        '<button class="red" onclick="toggleBlock(\'${u.email}\',\'${u.device_id}\',${u.is_blocked ? 0 : 1})">${u.is_blocked ? "Desbloquear" : "Bloquear"}</button>',
        '<button class="red" onclick="toggleBlock(\'${u.email}\',\'${u.device_id}\',${u.is_blocked ? 0 : 1})">${u.is_blocked ? "Desbloquear" : "Bloquear"}</button>\n'
        '          <button style="background:#475569;color:#fff" onclick="deleteUser(\'${u.email}\',\'${u.device_id}\')">Eliminar</button>',
        1
    )
    js_add = '''
async function createUser() {
  const email = $("cEmail").value.trim();
  const password = $("cPass").value.trim();
  const name = $("cName").value.trim();
  const phone = $("cPhone").value.trim();
  const tier = $("cTier").value;
  const hours = Number($("cHours").value || 0);
  if (!email || password.length < 6) return alert("Correo válido y contraseña de al menos 6 caracteres.");
  await api("/admin/create-user", { email, password, name, phone, tier, hours });
  $("cEmail").value = ""; $("cPass").value = ""; $("cName").value = ""; $("cPhone").value = "";
  loadData();
}

async function deleteUser(email, deviceId) {
  if (!confirm("¿Eliminar definitivamente a " + email + "?")) return;
  await api("/admin/delete-user", { email, deviceId });
  loadData();
}
'''
    s = s.replace("async function toggleBlock(", js_add + "\nasync function toggleBlock(", 1)

# 3. Agregar endpoints /admin/create-user y /admin/delete-user
if 'url.pathname === "/admin/create-user"' not in s:
    admin_endpoints = '''
      if (request.method === "POST" && url.pathname === "/admin/create-user") {
        const { email, password, name = "", phone = "", deviceId = "", tier = "none", hours = 0 } = await request.json();
        if (!email || !password || password.length < 6) {
          return json({ error: "Correo y contraseña (mín 6 caracteres) requeridos." }, 400);
        }
        const cleanEmail = email.trim().toLowerCase();
        const exists = await env.DB.prepare("SELECT id FROM users WHERE email = ?").bind(cleanEmail).first();
        if (exists) return json({ error: "Ese correo ya existe." }, 409);

        const passHash = await hashPassword(password);
        const expiresAtMs = hours > 0 ? Date.now() + Number(hours) * 60 * 60 * 1000 : 0;
        const activeTier = hours > 0 ? (tier === "none" ? "pro" : tier) : "none";

        await env.DB.prepare(
          `INSERT INTO users (email, password_hash, name, phone, device_id, tier, expires_at_ms, trial_used, is_blocked, created_at_ms)
           VALUES (?, ?, ?, ?, ?, ?, ?, 0, 0, ?)`
        ).bind(cleanEmail, passHash, name.trim(), phone.trim(), deviceId.trim(), activeTier, expiresAtMs, Date.now()).run();

        if (deviceId && expiresAtMs > 0) {
          await syncKvAndDb(env, { deviceId: deviceId.trim(), email: cleanEmail, tier: activeTier, expiresAtMs, trialUsed: false, isTrial: false, isBlocked: false });
        }
        return json({ ok: true, email: cleanEmail });
      }

      if (request.method === "POST" && url.pathname === "/admin/delete-user") {
        const { email = "", deviceId = "" } = await request.json();
        if (email) {
          await env.DB.prepare("DELETE FROM users WHERE email = ?").bind(email.toLowerCase()).run();
        }
        if (deviceId) {
          await env.LICENSES_KV.delete(`dev:${deviceId}`);
        }
        return json({ ok: true });
      }
'''
    s = s.replace('if (request.method === "POST" && url.pathname === "/admin/block")',
                  admin_endpoints + '\n      if (request.method === "POST" && url.pathname === "/admin/block")', 1)

p.write_text(s, encoding="utf-8")
print("✅ stripe_backend/worker.js actualizado con Crear y Eliminar Usuario.")
