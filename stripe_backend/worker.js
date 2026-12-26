/**
 * Cloudflare Worker para DashPilotAuto + Stripe + KV (LICENSES_KV) + D1 (DB)
 * Variables en Cloudflare:
 *  - STRIPE_SECRET_KEY (Secret)
 *  - ADMIN_KEY (Secret: tu contraseña para entrar a /admin)
 * Bindings:
 *  - LICENSES_KV (KV Namespace)
 *  - DB (D1 Database: dashpilot_db)
 */
const PRICE_MAP = {
  // BÁSICO
  basic_hourly:  { tier: "basic", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 99,   badge: "",            name: "DashPilotAuto Básico - 1 Hora" },
  basic_daily:   { tier: "basic", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 199,  badge: "",            name: "DashPilotAuto Básico - 1 Día" },
  basic_weekly:  { tier: "basic", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 299,  badge: "",            name: "DashPilotAuto Básico - Semanal" },
  basic_monthly: { tier: "basic", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 399,  badge: "Popular",     name: "DashPilotAuto Básico - Mensual" },
  basic_annual:  { tier: "basic", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 499,  badge: "Ahorra 30%",  name: "DashPilotAuto Básico - Anual" },

  // PRO AUTOCLICK
  pro_hourly:    { tier: "pro",   duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 149,  badge: "",            name: "DashPilotAuto PRO - 1 Hora" },
  pro_daily:     { tier: "pro",   duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 249,  badge: "",            name: "DashPilotAuto PRO - 1 Día" },
  pro_weekly:    { tier: "pro",   duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 349,  badge: "",            name: "DashPilotAuto PRO - Semanal" },
  pro_monthly:   { tier: "pro",   duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 449,  badge: "Más vendido", name: "DashPilotAuto PRO - Mensual" },
  pro_annual:    { tier: "pro",   duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 549,  badge: "Ahorra 33%",  name: "DashPilotAuto PRO - Anual" },

  // ÉLITE TOTAL
  elite_hourly:  { tier: "elite", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 299,  badge: "",            name: "DashPilotAuto Élite - 1 Hora" },
  elite_daily:   { tier: "elite", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 399,  badge: "",            name: "DashPilotAuto Élite - 1 Día" },
  elite_weekly:  { tier: "elite", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 499,  badge: "",            name: "DashPilotAuto Élite - Semanal" },
  elite_monthly: { tier: "elite", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 599,  badge: "Full",        name: "DashPilotAuto Élite - Mensual" },
  elite_annual:  { tier: "elite", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 1099, badge: "Mejor valor", name: "DashPilotAuto Élite - Anual" }
};

async function hashPassword(password) {
  const data = new TextEncoder().encode("dp_salt_v1::" + password);
  const hashBuffer = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(hashBuffer)).map(b => b.toString(16).padStart(2, "0")).join("");
}

function isAdmin(request, env) {
  const key = request.headers.get("x-admin-key") || "";
  return Boolean(env.ADMIN_KEY && key === env.ADMIN_KEY);
}

async function syncKvAndDb(env, { deviceId, email, tier, expiresAtMs, trialUsed, isTrial, isBlocked }) {
  if (deviceId) {
    if (isBlocked) {
      await env.LICENSES_KV.put(`dev:${deviceId}`, JSON.stringify({
        tier: "none", expiresAtMs: 0, trialUsed: true, isTrial: false, blocked: true
      }));
    } else {
      await env.LICENSES_KV.put(`dev:${deviceId}`, JSON.stringify({
        tier, expiresAtMs, trialUsed: !!trialUsed, isTrial: !!isTrial, blocked: false
      }));
    }
  }
  if (env.DB) {
    if (email) {
      await env.DB.prepare(
        `UPDATE users SET tier = ?, expires_at_ms = ?, trial_used = ?, is_blocked = ? WHERE email = ?`
      ).bind(tier, expiresAtMs, trialUsed ? 1 : 0, isBlocked ? 1 : 0, email.toLowerCase()).run();
    } else if (deviceId) {
      await env.DB.prepare(
        `UPDATE users SET tier = ?, expires_at_ms = ?, trial_used = ?, is_blocked = ? WHERE device_id = ?`
      ).bind(tier, expiresAtMs, trialUsed ? 1 : 0, isBlocked ? 1 : 0, deviceId).run();
    }
  }
}

const ADMIN_HTML = `<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>DashPilotAuto — Panel Admin</title>
<style>
  body{font-family:system-ui,-apple-system,sans-serif;background:#0b1020;color:#e5e7eb;margin:0;padding:16px}
  .card{background:#131b31;border:1px solid #24304d;border-radius:14px;padding:16px;margin-bottom:16px}
  h1,h2{margin:0 0 12px} h1{font-size:20px;color:#38bdf8} h2{font-size:16px}
  input,select,button{padding:10px 12px;border-radius:10px;border:1px solid #334155;background:#0f172a;color:#fff;font-size:14px}
  button{background:#22c55e;color:#052e16;font-weight:700;border:none;cursor:pointer}
  button.red{background:#ef4444;color:#fff} button.blue{background:#3b82f6;color:#fff}
  .row{display:flex;gap:8px;flex-wrap:wrap;align-items:center}
  table{width:100%;border-collapse:collapse;font-size:13px;margin-top:10px}
  th,td{padding:10px 8px;border-bottom:1px solid #1e293b;text-align:left}
  .badge{padding:3px 8px;border-radius:999px;font-size:11px;font-weight:700}
  .ok{background:#14532d;color:#86efac} .off{background:#3f1d2e;color:#fda4af}
</style>
</head>
<body>
  <div class="card">
    <h1>DashPilotAuto — Panel de Control</h1>
    <div class="row">
      <input id="key" type="password" placeholder="ADMIN_KEY" style="flex:1;min-width:180px">
      <button class="blue" onclick="loadData()">Entrar / Actualizar</button>
    </div>
    <p id="msg" style="color:#94a3b8;font-size:13px;margin:8px 0 0"></p>
  </div>

  <div id="panel" style="display:none">
    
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

    <div class="card">
      <h2>Dar tiempo / Activar licencia manual</h2>
      <div class="row">
        <input id="gTarget" placeholder="Correo o deviceId" style="flex:1;min-width:180px">
        <select id="gTier"><option value="pro">PRO</option><option value="basic">BÁSICO</option><option value="elite">ÉLITE</option></select>
        <input id="gHours" type="number" value="24" style="width:90px" placeholder="Horas">
        <button onclick="grantTime()">+ Sumar horas</button>
      </div>
    </div>

    <div class="card" style="overflow-x:auto">
      <h2>Usuarios registrados (<span id="uCount">0</span>)</h2>
      <table>
        <thead><tr><th>Correo / Nombre</th><th>Device ID</th><th>Plan</th><th>Expira</th><th>Estado</th><th>Acciones</th></tr></thead>
        <tbody id="uBody"></tbody>
      </table>
    </div>

    <div class="card" style="overflow-x:auto">
      <h2>Últimos pagos Stripe (<span id="pCount">0</span>)</h2>
      <table>
        <thead><tr><th>Fecha</th><th>Device ID</th><th>Plan</th><th>Monto</th><th>Horas</th></tr></thead>
        <tbody id="pBody"></tbody>
      </table>
    </div>
  </div>

<script>
const $ = id => document.getElementById(id);
if (localStorage.dp_admin_key) $("key").value = localStorage.dp_admin_key;

async function api(path, body) {
  const key = $("key").value.trim();
  localStorage.dp_admin_key = key;
  const res = await fetch(path, {
    method: body ? "POST" : "GET",
    headers: { "Content-Type": "application/json", "x-admin-key": key },
    body: body ? JSON.stringify(body) : undefined
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error || "Error " + res.status);
  return data;
}

async function loadData() {
  try {
    $("msg").textContent = "Cargando...";
    const data = await api("/admin/users");
    $("panel").style.display = "block";
    $("msg").textContent = "Conectado correctamente.";
    $("uCount").textContent = data.users.length;
    $("pCount").textContent = data.payments.length;

    $("uBody").innerHTML = data.users.map(u => {
      const active = !u.is_blocked && u.expires_at_ms > Date.now();
      const exp = u.expires_at_ms > 0 ? new Date(u.expires_at_ms).toLocaleString() : "-";
      const badge = u.is_blocked ? '<span class="badge off">BLOQUEADO</span>' :
                    active ? '<span class="badge ok">ACTIVO</span>' : '<span class="badge off">SIN PLAN</span>';
      return \`<tr>
        <td><b>\${u.email}</b><br><small>\${u.name || ""}</small></td>
        <td><code>\${u.device_id || "-"}</code></td>
        <td>\${(u.tier || "none").toUpperCase()}</td>
        <td>\${exp}</td>
        <td>\${badge}</td>
        <td class="row">
          <button onclick="quickGrant('\${u.email}','\${u.device_id}',24)">+24h</button>
          <button class="red" onclick="toggleBlock('\${u.email}','\${u.device_id}',\${u.is_blocked ? 0 : 1})">\${u.is_blocked ? "Desbloquear" : "Bloquear"}</button>
        </td>
      </tr>\`;
    }).join("");

    $("pBody").innerHTML = data.payments.map(p => \`<tr>
      <td>\${new Date(p.created_at_ms).toLocaleString()}</td>
      <td><code>\${p.device_id}</code></td>
      <td>\${p.plan_id}</td>
      <td>$\${(p.amount_cents/100).toFixed(2)}</td>
      <td>\${p.duration_hours}h</td>
    </tr>\`).join("");
  } catch (e) {
    $("msg").textContent = "Error: " + e.message;
  }
}

async function grantTime() {
  const target = $("gTarget").value.trim();
  const tier = $("gTier").value;
  const hours = Number($("gHours").value || 24);
  if (!target) return alert("Escribe un correo o deviceId");
  const payload = target.includes("@") ? { email: target, tier, hours } : { deviceId: target, tier, hours };
  await api("/admin/grant", payload);
  loadData();
}

async function quickGrant(email, deviceId, hours) {
  await api("/admin/grant", { email, deviceId, tier: "pro", hours });
  loadData();
}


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

async function toggleBlock(email, deviceId, block) {
  await api("/admin/block", { email, deviceId, blocked: !!block });
  loadData();
}
</script>
</body>
</html>`;

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const json = (data, status = 200) =>
      new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json" } });

    // Panel Admin HTML
    if (request.method === "GET" && url.pathname === "/admin") {
      return new Response(ADMIN_HTML, { headers: { "Content-Type": "text/html; charset=utf-8" } });
    }

    // 0. Catálogo dinámico de precios y duraciones
    if (request.method === "GET" && url.pathname === "/plans") {
      const plans = Object.entries(PRICE_MAP).map(([planId, item]) => ({
        planId,
        tier: item.tier,
        duration: item.duration,
        durationHours: item.durationHours,
        label: item.label || "",
        amountCents: item.amountCents,
        priceUsd: `$${(item.amountCents / 100).toFixed(2)}`,
        badge: item.badge || ""
      }));
      return json({ plans });
    }

    // 1. Registro de usuario en D1
    if (request.method === "POST" && url.pathname === "/register") {
      const { email, password, name = "", phone = "", deviceId = "" } = await request.json();
      if (!email || !password || password.length < 6) {
        return json({ error: "Correo válido y contraseña de al menos 6 caracteres requeridos." }, 400);
      }
      const cleanEmail = email.trim().toLowerCase();
      const exists = await env.DB.prepare("SELECT id FROM users WHERE email = ?").bind(cleanEmail).first();
      if (exists) return json({ error: "Ese correo ya está registrado." }, 409);

      const passHash = await hashPassword(password);
      await env.DB.prepare(
        `INSERT INTO users (email, password_hash, name, phone, device_id, created_at_ms) VALUES (?, ?, ?, ?, ?, ?)`
      ).bind(cleanEmail, passHash, name.trim(), phone.trim(), deviceId.trim(), Date.now()).run();

      return json({ ok: true, email: cleanEmail, name: name.trim(), deviceId: deviceId.trim() });
    }

    // 2. Inicio de sesión en D1
    if (request.method === "POST" && url.pathname === "/login") {
      const { email, password, deviceId = "" } = await request.json();
      if (!email || !password) return json({ error: "Falta correo o contraseña." }, 400);
      const cleanEmail = email.trim().toLowerCase();
      const user = await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(cleanEmail).first();
      if (!user) return json({ error: "Usuario no encontrado." }, 401);
      if (user.is_blocked) return json({ error: "Tu cuenta está suspendida. Contacta soporte." }, 403);

      const passHash = await hashPassword(password);
      if (user.password_hash !== passHash) return json({ error: "Contraseña incorrecta." }, 401);

      if (deviceId && deviceId !== user.device_id) {
        await env.DB.prepare("UPDATE users SET device_id = ? WHERE id = ?").bind(deviceId, user.id).run();
      }
      const active = user.expires_at_ms > Date.now();
      return json({
        ok: true,
        email: user.email,
        name: user.name,
        tier: active ? user.tier : "none",
        expiresAtMs: user.expires_at_ms,
        active
      });
    }

    // 3. Consultar estado de licencia por deviceId
    if (request.method === "GET" && url.pathname === "/license-status") {
      const deviceId = url.searchParams.get("deviceId");
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      const record = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (!record || record.blocked) {
        return json({ active: false, tier: "none", expiresAtMs: 0, trialUsed: !!record?.trialUsed, isTrial: false });
      }
      const active = record.expiresAtMs > Date.now();
      return json({
        active,
        tier: active ? record.tier : "none",
        expiresAtMs: record.expiresAtMs,
        trialUsed: !!record.trialUsed,
        isTrial: !!record.isTrial
      });
    }

    // 4. Activar 3 días gratis (1 sola vez por deviceId)
    if (request.method === "POST" && url.pathname === "/start-trial") {
      const { deviceId } = await request.json();
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      const existing = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (existing && existing.trialUsed) {
        return json({ error: "Los 3 días gratis ya fueron usados en este dispositivo.", trialUsed: true }, 403);
      }
      const expiresAtMs = Date.now() + 72 * 60 * 60 * 1000;
      await syncKvAndDb(env, { deviceId, tier: "pro", expiresAtMs, trialUsed: true, isTrial: true, isBlocked: false });
      return json({ active: true, tier: "pro", expiresAtMs, trialUsed: true, isTrial: true });
    }

    // 5. Crear sesión de pago en Stripe Checkout
    if (request.method === "POST" && url.pathname === "/create-checkout") {
      const { deviceId, planId, tier, durationHours, email = "" } = await request.json();
      const item = PRICE_MAP[planId];
      if (!deviceId || !item) return json({ error: "Plan o deviceId inválido" }, 400);

      const finalHours = item.durationHours || durationHours || 24;
      const form = new URLSearchParams();
      form.append("mode", "payment");
      form.append("success_url", "https://dashpilotauto.com/pago-exitoso");
      form.append("cancel_url", "https://dashpilotauto.com/pago-cancelado");
      form.append("line_items[0][price_data][currency]", "usd");
      form.append("line_items[0][price_data][unit_amount]", String(item.amountCents));
      form.append("line_items[0][price_data][product_data][name]", item.name);
      form.append("line_items[0][quantity]", "1");
      form.append("metadata[deviceId]", deviceId);
      form.append("metadata[planId]", planId);
      form.append("metadata[email]", email);
      form.append("metadata[tier]", item.tier || tier || "pro");
      form.append("metadata[durationHours]", String(finalHours));

      const resp = await fetch("https://api.stripe.com/v1/checkout/sessions", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`,
          "Content-Type": "application/x-www-form-urlencoded"
        },
        body: form.toString()
      });
      const session = await resp.json();
      if (!resp.ok) return json({ error: session.error?.message || "Error Stripe" }, 500);
      return json({ checkoutUrl: session.url });
    }

    // 6. Webhook oficial de Stripe (guarda en KV y registra el pago en D1)
    if (request.method === "POST" && url.pathname === "/stripe-webhook") {
      const event = await request.json();
      if (event.type === "checkout.session.completed") {
        const s = event.data.object;
        const deviceId = s.metadata?.deviceId;
        const planId = s.metadata?.planId || "custom";
        const email = s.metadata?.email || s.customer_details?.email || "";
        const tier = s.metadata?.tier || "pro";
        const hours = Number(s.metadata?.durationHours || 24);
        if (deviceId) {
          const prev = (await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" })) || {};
          const baseTime = Math.max(Date.now(), prev.expiresAtMs || 0);
          const expiresAtMs = baseTime + hours * 60 * 60 * 1000;
          await syncKvAndDb(env, { deviceId, email, tier, expiresAtMs, trialUsed: true, isTrial: false, isBlocked: false });

          if (env.DB) {
            await env.DB.prepare(
              `INSERT OR IGNORE INTO payments (user_email, device_id, plan_id, tier, amount_cents, duration_hours, stripe_session_id, created_at_ms)
               VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
            ).bind(email, deviceId, planId, tier, s.amount_total || 0, hours, s.id, Date.now()).run();
          }
        }
      }
      return json({ received: true });
    }

    // 7. Endpoints de Administrador (protegidos con ADMIN_KEY)
    if (url.pathname.startsWith("/admin/")) {
      if (!isAdmin(request, env)) return json({ error: "No autorizado (ADMIN_KEY inválida)" }, 401);

      if (request.method === "GET" && url.pathname === "/admin/users") {
        const users = (await env.DB.prepare("SELECT id,email,name,phone,device_id,tier,expires_at_ms,trial_used,is_blocked,created_at_ms FROM users ORDER BY id DESC LIMIT 200").all()).results;
        const payments = (await env.DB.prepare("SELECT * FROM payments ORDER BY id DESC LIMIT 100").all()).results;
        return json({ users, payments });
      }

      if (request.method === "POST" && url.pathname === "/admin/grant") {
        const { email = "", deviceId = "", tier = "pro", hours = 24 } = await request.json();
        let targetDev = deviceId;
        if (!targetDev && email) {
          const u = await env.DB.prepare("SELECT device_id FROM users WHERE email = ?").bind(email.toLowerCase()).first();
          targetDev = u?.device_id || "";
        }
        const prev = targetDev ? ((await env.LICENSES_KV.get(`dev:${targetDev}`, { type: "json" })) || {}) : {};
        const baseTime = Math.max(Date.now(), prev.expiresAtMs || 0);
        const expiresAtMs = baseTime + Number(hours) * 60 * 60 * 1000;
        await syncKvAndDb(env, { deviceId: targetDev, email, tier, expiresAtMs, trialUsed: true, isTrial: false, isBlocked: false });
        return json({ ok: true, expiresAtMs });
      }

      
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

      if (request.method === "POST" && url.pathname === "/admin/block") {
        const { email = "", deviceId = "", blocked = true } = await request.json();
        await syncKvAndDb(env, { deviceId, email, tier: "none", expiresAtMs: 0, trialUsed: true, isTrial: false, isBlocked: !!blocked });
        return json({ ok: true, blocked: !!blocked });
      }
    }

    return json({ ok: true, service: "DashPilotAuto Billing + D1 API" });
  }
};
