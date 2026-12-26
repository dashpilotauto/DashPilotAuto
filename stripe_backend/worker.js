/**
 * Cloudflare Worker PRO para DashPilotAuto
 * Incluye: Stripe + KV (LICENSES_KV) + D1 (DB) + Auth + Referidos + Anuncios Globales + Ranked/Niveles + Panel Admin PRO
 */
const PRICE_MAP = {
  basic_hourly:  { tier: "basic", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 99,   badge: "",            name: "DashPilotAuto Básico - 1 Hora" },
  basic_daily:   { tier: "basic", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 199,  badge: "",            name: "DashPilotAuto Básico - 1 Día" },
  basic_weekly:  { tier: "basic", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 299,  badge: "",            name: "DashPilotAuto Básico - Semanal" },
  basic_monthly: { tier: "basic", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 399,  badge: "Popular",     name: "DashPilotAuto Básico - Mensual" },
  basic_annual:  { tier: "basic", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 499,  badge: "Ahorra 30%",  name: "DashPilotAuto Básico - Anual" },

  pro_hourly:    { tier: "pro",   duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 149,  badge: "",            name: "DashPilotAuto PRO - 1 Hora" },
  pro_daily:     { tier: "pro",   duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 249,  badge: "",            name: "DashPilotAuto PRO - 1 Día" },
  pro_weekly:    { tier: "pro",   duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 349,  badge: "",            name: "DashPilotAuto PRO - Semanal" },
  pro_monthly:   { tier: "pro",   duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 449,  badge: "Más vendido", name: "DashPilotAuto PRO - Mensual" },
  pro_annual:    { tier: "pro",   duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 549,  badge: "Ahorra 33%",  name: "DashPilotAuto PRO - Anual" },

  elite_hourly:  { tier: "elite", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 299,  badge: "",            name: "DashPilotAuto Élite - 1 Hora" },
  elite_daily:   { tier: "elite", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 399,  badge: "",            name: "DashPilotAuto Élite - 1 Día" },
  elite_weekly:  { tier: "elite", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 499,  badge: "",            name: "DashPilotAuto Élite - Semanal" },
  elite_monthly: { tier: "elite", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 599,  badge: "Full",        name: "DashPilotAuto Élite - Mensual" },
  elite_annual:  { tier: "elite", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 1099, badge: "Mejor valor", name: "DashPilotAuto Élite - Anual" }
};

function computeRankTier(xp, earnings) {
  const score = Number(xp || 0) + Math.floor(Number(earnings || 0));
  if (score >= 10000) return "Leyenda";
  if (score >= 5000)  return "Diamante";
  if (score >= 2500)  return "Platino";
  if (score >= 1000)  return "Oro";
  if (score >= 300)   return "Plata";
  return "Bronce";
}

function generateReferralCode(email) {
  const prefix = (email || "DP").replace(/[^a-zA-Z0-9]/g, "").slice(0, 3).toUpperCase() || "DP";
  const rand = Math.random().toString(36).substring(2, 6).toUpperCase();
  return `DP-${prefix}${rand}`;
}

async function hashPassword(password) {
  const data = new TextEncoder().encode("dp_salt_v1::" + password);
  const hashBuffer = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(hashBuffer)).map(b => b.toString(16).padStart(2, "0")).join("");
}

function isAdmin(request, env) {
  const key = request.headers.get("x-admin-key") || "";
  return Boolean(env.ADMIN_KEY && key === env.ADMIN_KEY);
}

async function getConfigMap(env) {
  const map = {
    referral_reward_hours: "24",
    login_banner_title: "Bienvenido a DashPilotAuto PRO",
    login_banner_text: "Activa tu prueba de 3 días gratis o usa un código de referido."
  };
  if (!env.DB) return map;
  const rows = (await env.DB.prepare("SELECT key, value FROM app_config").all()).results || [];
  for (const r of rows) map[r.key] = r.value;
  return map;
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
<title>DashPilotAuto — Panel Admin PRO</title>
<style>
  :root{--bg:#070b14;--card:#0f172a;--border:#1e293b;--accent:#22c55e;--blue:#38bdf8;--red:#ef4444;--text:#f8fafc;--muted:#94a3b8}
  *{box-sizing:border-box}
  body{font-family:system-ui,-apple-system,sans-serif;background:var(--bg);color:var(--text);margin:0;padding:16px}
  .wrap{max-width:1200px;margin:0 auto}
  .card{background:var(--card);border:1px solid var(--border);border-radius:16px;padding:18px;margin-bottom:16px}
  h1{margin:0 0 10px;font-size:22px;color:var(--blue)} h2{margin:0 0 12px;font-size:16px}
  .row{display:flex;gap:10px;flex-wrap:wrap;align-items:center}
  .tabs{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:16px}
  .tab{padding:10px 16px;border-radius:12px;background:#111c33;border:1px solid var(--border);color:var(--muted);cursor:pointer;font-weight:700}
  .tab.active{background:var(--blue);color:#04111f;border-color:var(--blue)}
  input,select,textarea,button{padding:10px 12px;border-radius:10px;border:1px solid #334155;background:#091020;color:#fff;font-size:14px}
  button{background:var(--accent);color:#052e16;font-weight:700;border:none;cursor:pointer}
  button.blue{background:var(--blue);color:#04111f}
  button.red{background:var(--red);color:#fff}
  button.gray{background:#334155;color:#fff}
  table{width:100%;border-collapse:collapse;font-size:13px;margin-top:10px}
  th,td{padding:10px 8px;border-bottom:1px solid var(--border);text-align:left;vertical-align:middle}
  .badge{padding:3px 8px;border-radius:999px;font-size:11px;font-weight:700;display:inline-block}
  .ok{background:#14532d;color:#86efac} .off{background:#451a2b;color:#fda4af} .rank{background:#1e3a8a;color:#93c5fd}
  .stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(160px,1fr));gap:12px;margin-bottom:16px}
  .stat{background:#0b1326;border:1px solid var(--border);border-radius:14px;padding:14px}
  .stat b{font-size:22px;display:block;margin-top:4px;color:var(--accent)}
  .modal-bg{position:fixed;inset:0;background:rgba(0,0,0,.75);display:none;align-items:center;justify-content:center;padding:16px;z-index:99}
  .modal{background:var(--card);border:1px solid var(--border);border-radius:16px;padding:20px;width:100%;max-width:520px;max-height:90vh;overflow-y:auto}
  .grid2{display:grid;grid-template-columns:1fr 1fr;gap:10px}
  label{font-size:12px;color:var(--muted);display:block;margin-bottom:4px}
  .section{display:none} .section.active{display:block}
</style>
</head>
<body>
<div class="wrap">
  <div class="card">
    <h1>DashPilotAuto — Panel Admin PRO</h1>
    <div class="row">
      <input id="key" type="password" placeholder="ADMIN_KEY" style="flex:1;min-width:200px">
      <button class="blue" onclick="loadData()">Conectar / Actualizar</button>
    </div>
    <p id="msg" style="color:#94a3b8;font-size:13px;margin:8px 0 0"></p>
  </div>

  <div id="panel" style="display:none">
    <div class="stats">
      <div class="stat"><span>Usuarios</span><b id="sUsers">0</b></div>
      <div class="stat"><span>Activos</span><b id="sActive">0</b></div>
      <div class="stat"><span>Pagos Stripe</span><b id="sPayments">0</b></div>
      <div class="stat"><span>Premio Referido</span><b id="sRefHours">24h</b></div>
    </div>

    <div class="tabs">
      <div class="tab active" onclick="showTab('users',this)">Usuarios</div>
      <div class="tab" onclick="showTab('announcements',this)">Anuncios y Banners</div>
      <div class="tab" onclick="showTab('ranked',this)">Ranked y Niveles</div>
      <div class="tab" onclick="showTab('config',this)">Referidos y Config</div>
      <div class="tab" onclick="showTab('payments',this)">Pagos</div>
    </div>

    <!-- TAB USUARIOS -->
    <div id="tab-users" class="section active">
      <div class="card">
        <h2>Crear nuevo usuario manualmente</h2>
        <div class="row">
          <input id="cEmail" placeholder="Correo electrónico" style="flex:1;min-width:170px">
          <input id="cPass" placeholder="Contraseña (mín 6)" style="width:150px">
          <input id="cName" placeholder="Nombre" style="width:140px">
          <input id="cPhone" placeholder="Teléfono" style="width:130px">
          <select id="cTier"><option value="none">Sin plan</option><option value="pro">PRO</option><option value="basic">BÁSICO</option><option value="elite">ÉLITE</option></select>
          <input id="cHours" type="number" value="0" style="width:85px" placeholder="Horas">
          <button onclick="createUser()">+ Crear</button>
        </div>
      </div>

      <div class="card" style="overflow-x:auto">
        <div class="row" style="justify-content:space-between;margin-bottom:8px">
          <h2 style="margin:0">Control total de usuarios</h2>
          <input id="searchUser" placeholder="Buscar correo, nombre o deviceId..." oninput="renderUsers()" style="min-width:240px">
        </div>
        <table>
          <thead><tr><th>Usuario</th><th>Plan / Expira</th><th>Rango / Stats</th><th>Referido</th><th>Estado</th><th>Acciones</th></tr></thead>
          <tbody id="uBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB ANUNCIOS -->
    <div id="tab-announcements" class="section">
      <div class="card">
        <h2>Lanzar Anuncio Global (aparece en cualquier pantalla de la app)</h2>
        <div class="row" style="flex-direction:column;align-items:stretch">
          <input id="aTitle" placeholder="Título del anuncio (ej. Nueva actualización / Promo Flash)">
          <textarea id="aMsg" rows="3" placeholder="Mensaje que verán todos los drivers en la app..."></textarea>
          <div class="row">
            <input id="aUrl" placeholder="URL opcional al tocar (ej. https://wa.me/16826831558)" style="flex:1">
            <button onclick="publishAnnouncement()">Publicar Anuncio Global</button>
            <button class="red" onclick="clearAnnouncements()">Desactivar Anuncios</button>
          </div>
        </div>
      </div>

      <div class="card">
        <h2>Banner en Pantalla de Inicio de Sesión / Registro</h2>
        <div class="row" style="flex-direction:column;align-items:stretch">
          <input id="bTitle" placeholder="Título del banner en Login">
          <textarea id="bText" rows="2" placeholder="Texto del banner en Login/Registro"></textarea>
          <button class="blue" onclick="saveConfig()" style="align-self:flex-start">Guardar Banner de Login</button>
        </div>
      </div>

      <div class="card">
        <h2>Historial de Anuncios</h2>
        <table>
          <thead><tr><th>Fecha</th><th>Título</th><th>Mensaje</th><th>Estado</th></tr></thead>
          <tbody id="aBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB RANKED -->
    <div id="tab-ranked" class="section">
      <div class="card" style="overflow-x:auto">
        <h2>Top Drivers Global (Ranked por Dinero, Órdenes y XP)</h2>
        <table>
          <thead><tr><th>#</th><th>Driver</th><th>Rango</th><th>Ganancias</th><th>Órdenes</th><th>XP</th></tr></thead>
          <tbody id="rBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB CONFIG / REFERIDOS -->
    <div id="tab-config" class="section">
      <div class="card">
        <h2>Sistema de Referidos</h2>
        <p style="color:var(--muted);font-size:13px">Define cuántas horas gratis recibe el usuario que invita (y el invitado) cuando se registra con un código de referido.</p>
        <div class="row">
          <div>
            <label>Horas de premio por referido (ej. 24 = 1 día, 72 = 3 días)</label>
            <input id="cfgRefHours" type="number" value="24" style="width:180px">
          </div>
          <button onclick="saveConfig()" style="margin-top:18px">Guardar Configuración</button>
        </div>
      </div>
    </div>

    <!-- TAB PAGOS -->
    <div id="tab-payments" class="section">
      <div class="card" style="overflow-x:auto">
        <h2>Últimos Pagos Stripe</h2>
        <table>
          <thead><tr><th>Fecha</th><th>Correo / Device</th><th>Plan</th><th>Monto</th><th>Horas</th></tr></thead>
          <tbody id="pBody"></tbody>
        </table>
      </div>
    </div>
  </div>
</div>

<!-- MODAL EDITAR USUARIO -->
<div class="modal-bg" id="editModal">
  <div class="modal">
    <h2>Editar toda la información del usuario</h2>
    <input type="hidden" id="eId">
    <div class="grid2">
      <div><label>Correo</label><input id="eEmail" style="width:100%"></div>
      <div><label>Nombre</label><input id="eName" style="width:100%"></div>
      <div><label>Teléfono</label><input id="ePhone" style="width:100%"></div>
      <div><label>Nueva Contraseña (opcional)</label><input id="ePass" placeholder="Dejar vacío para no cambiar" style="width:100%"></div>
      <div><label>Device ID</label><input id="eDevice" style="width:100%"></div>
      <div><label>Plan (Tier)</label>
        <select id="eTier" style="width:100%"><option value="none">NONE</option><option value="basic">BASIC</option><option value="pro">PRO</option><option value="elite">ELITE</option></select>
      </div>
      <div><label>Sumar/Restar Horas (ej. 24 o -24)</label><input id="eAddHours" type="number" value="0" style="width:100%"></div>
      <div><label>Bloqueado</label>
        <select id="eBlocked" style="width:100%"><option value="0">No (Activo)</option><option value="1">Sí (Bloqueado)</option></select>
      </div>
      <div><label>Ganancias Totales ($)</label><input id="eEarnings" type="number" step="0.01" style="width:100%"></div>
      <div><label>Órdenes Aceptadas</label><input id="eOrders" type="number" style="width:100%"></div>
      <div><label>Puntos XP</label><input id="eXp" type="number" style="width:100%"></div>
      <div><label>Rango (Bronce..Leyenda)</label><input id="eRank" style="width:100%"></div>
    </div>
    <div class="row" style="margin-top:16px;justify-content:flex-end">
      <button class="gray" onclick="closeEdit()">Cancelar</button>
      <button onclick="saveEditUser()">Guardar Cambios</button>
    </div>
  </div>
</div>

<script>
const $ = id => document.getElementById(id);
let CACHE = { users: [], payments: [], announcements: [], config: {} };
if (localStorage.dp_admin_key) $("key").value = localStorage.dp_admin_key;

function showTab(name, el) {
  document.querySelectorAll(".section").forEach(s => s.classList.remove("active"));
  document.querySelectorAll(".tab").forEach(t => t.classList.remove("active"));
  $("tab-" + name).classList.add("active");
  el.classList.add("active");
}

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
    CACHE = await api("/admin/dashboard");
    $("panel").style.display = "block";
    $("msg").textContent = "Conectado correctamente.";
    $("sUsers").textContent = CACHE.users.length;
    $("sActive").textContent = CACHE.users.filter(u => !u.is_blocked && u.expires_at_ms > Date.now()).length;
    $("sPayments").textContent = CACHE.payments.length;
    $("sRefHours").textContent = (CACHE.config.referral_reward_hours || "24") + "h";
    $("cfgRefHours").value = CACHE.config.referral_reward_hours || "24";
    $("bTitle").value = CACHE.config.login_banner_title || "";
    $("bText").value = CACHE.config.login_banner_text || "";
    renderUsers();
    renderRanked();
    renderAnnouncements();
    renderPayments();
  } catch (e) {
    $("msg").textContent = "Error: " + e.message;
  }
}

function renderUsers() {
  const q = ($("searchUser").value || "").toLowerCase();
  const list = CACHE.users.filter(u =>
    (u.email || "").toLowerCase().includes(q) ||
    (u.name || "").toLowerCase().includes(q) ||
    (u.device_id || "").toLowerCase().includes(q)
  );
  $("uBody").innerHTML = list.map(u => {
    const active = !u.is_blocked && u.expires_at_ms > Date.now();
    const exp = u.expires_at_ms > 0 ? new Date(u.expires_at_ms).toLocaleString() : "-";
    const badge = u.is_blocked ? '<span class="badge off">BLOQUEADO</span>' :
                  active ? '<span class="badge ok">ACTIVO</span>' : '<span class="badge off">SIN PLAN</span>';
    return \`<tr>
      <td><b>\${u.email}</b><br><small>\${u.name || ""} \${u.phone ? "• " + u.phone : ""}</small><br><small style="color:#64748b">\${u.device_id || "-"}</small></td>
      <td><b>\${(u.tier || "none").toUpperCase()}</b><br><small>\${exp}</small></td>
      <td><span class="badge rank">\${u.rank_tier || "Bronce"}</span><br><small>$\${Number(u.total_earnings||0).toFixed(2)} • \${u.accepted_orders||0} ord • \${u.xp_points||0} XP</small></td>
      <td><code>\${u.referral_code || "-"}</code><br><small>Invitados: \${u.referral_count || 0}</small></td>
      <td>\${badge}</td>
      <td class="row">
        <button class="blue" onclick="openEdit(\${u.id})">Editar</button>
        <button onclick="quickGrant('\${u.email}','\${u.device_id}',24)">+24h</button>
        <button class="red" onclick="deleteUser('\${u.email}','\${u.device_id}')">Borrar</button>
      </td>
    </tr>\`;
  }).join("");
}

function renderRanked() {
  const sorted = [...CACHE.users].sort((a,b) => (b.total_earnings||0) - (a.total_earnings||0));
  $("rBody").innerHTML = sorted.map((u, i) => \`<tr>
    <td><b>#\${i+1}</b></td>
    <td><b>\${u.name || u.email}</b><br><small>\${u.email}</small></td>
    <td><span class="badge rank">\${u.rank_tier || "Bronce"}</span></td>
    <td><b>$\${Number(u.total_earnings||0).toFixed(2)}</b></td>
    <td>\${u.accepted_orders||0}</td>
    <td>\${u.xp_points||0} XP</td>
  </tr>\`).join("");
}

function renderAnnouncements() {
  $("aBody").innerHTML = (CACHE.announcements || []).map(a => \`<tr>
    <td>\${new Date(a.created_at_ms).toLocaleString()}</td>
    <td><b>\${a.title}</b></td>
    <td>\${a.message}</td>
    <td>\${a.active ? '<span class="badge ok">ACTIVO</span>' : '<span class="badge off">INACTIVO</span>'}</td>
  </tr>\`).join("");
}

function renderPayments() {
  $("pBody").innerHTML = (CACHE.payments || []).map(p => \`<tr>
    <td>\${new Date(p.created_at_ms).toLocaleString()}</td>
    <td>\${p.user_email || ""}<br><code>\${p.device_id}</code></td>
    <td>\${p.plan_id}</td>
    <td>$\${(p.amount_cents/100).toFixed(2)}</td>
    <td>\${p.duration_hours}h</td>
  </tr>\`).join("");
}

function openEdit(id) {
  const u = CACHE.users.find(x => x.id === id);
  if (!u) return;
  $("eId").value = u.id;
  $("eEmail").value = u.email || "";
  $("eName").value = u.name || "";
  $("ePhone").value = u.phone || "";
  $("ePass").value = "";
  $("eDevice").value = u.device_id || "";
  $("eTier").value = u.tier || "none";
  $("eAddHours").value = 0;
  $("eBlocked").value = u.is_blocked ? "1" : "0";
  $("eEarnings").value = u.total_earnings || 0;
  $("eOrders").value = u.accepted_orders || 0;
  $("eXp").value = u.xp_points || 0;
  $("eRank").value = u.rank_tier || "Bronce";
  $("editModal").style.display = "flex";
}

function closeEdit() { $("editModal").style.display = "none"; }

async function saveEditUser() {
  await api("/admin/edit-user", {
    id: Number($("eId").value),
    email: $("eEmail").value.trim(),
    name: $("eName").value.trim(),
    phone: $("ePhone").value.trim(),
    password: $("ePass").value.trim(),
    deviceId: $("eDevice").value.trim(),
    tier: $("eTier").value,
    addHours: Number($("eAddHours").value || 0),
    isBlocked: $("eBlocked").value === "1",
    totalEarnings: Number($("eEarnings").value || 0),
    acceptedOrders: Number($("eOrders").value || 0),
    xpPoints: Number($("eXp").value || 0),
    rankTier: $("eRank").value.trim() || "Bronce"
  });
  closeEdit();
  loadData();
}

async function createUser() {
  const email = $("cEmail").value.trim();
  const password = $("cPass").value.trim();
  if (!email || password.length < 6) return alert("Correo válido y contraseña de al menos 6 caracteres.");
  await api("/admin/create-user", {
    email, password, name: $("cName").value.trim(), phone: $("cPhone").value.trim(),
    tier: $("cTier").value, hours: Number($("cHours").value || 0)
  });
  $("cEmail").value = ""; $("cPass").value = ""; $("cName").value = ""; $("cPhone").value = "";
  loadData();
}

async function quickGrant(email, deviceId, hours) {
  await api("/admin/grant", { email, deviceId, tier: "pro", hours });
  loadData();
}

async function deleteUser(email, deviceId) {
  if (!confirm("¿Eliminar definitivamente a " + email + "?")) return;
  await api("/admin/delete-user", { email, deviceId });
  loadData();
}

async function publishAnnouncement() {
  const title = $("aTitle").value.trim();
  const message = $("aMsg").value.trim();
  if (!title || !message) return alert("Escribe título y mensaje.");
  await api("/admin/announcement", { title, message, actionUrl: $("aUrl").value.trim(), active: true });
  $("aTitle").value = ""; $("aMsg").value = ""; $("aUrl").value = "";
  loadData();
}

async function clearAnnouncements() {
  await api("/admin/announcement", { clearAll: true });
  loadData();
}

async function saveConfig() {
  await api("/admin/config", {
    referral_reward_hours: String($("cfgRefHours").value || "24"),
    login_banner_title: $("bTitle").value.trim(),
    login_banner_text: $("bText").value.trim()
  });
  alert("Configuración guardada.");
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

    if (request.method === "GET" && url.pathname === "/admin") {
      return new Response(ADMIN_HTML, { headers: { "Content-Type": "text/html; charset=utf-8" } });
    }

    // Catálogo dinámico de planes
    if (request.method === "GET" && url.pathname === "/plans") {
      const plans = Object.entries(PRICE_MAP).map(([planId, item]) => ({
        planId, tier: item.tier, duration: item.duration, durationHours: item.durationHours,
        label: item.label || "", amountCents: item.amountCents,
        priceUsd: `$${(item.amountCents / 100).toFixed(2)}`, badge: item.badge || ""
      }));
      return json({ plans });
    }

    // Configuración global + banner de login + anuncio global activo
    if (request.method === "GET" && url.pathname === "/app-config") {
      const config = await getConfigMap(env);
      const ann = env.DB
        ? await env.DB.prepare("SELECT id, title, message, action_url, created_at_ms FROM announcements WHERE active = 1 ORDER BY id DESC LIMIT 1").first()
        : null;
      return json({
        referralRewardHours: Number(config.referral_reward_hours || 24),
        loginBannerTitle: config.login_banner_title || "",
        loginBannerText: config.login_banner_text || "",
        globalAnnouncement: ann || null
      });
    }

    // Tabla de líderes global (Ranked)
    if (request.method === "GET" && url.pathname === "/leaderboard") {
      const rows = (await env.DB.prepare(
        `SELECT name, email, total_earnings, accepted_orders, xp_points, rank_tier
         FROM users WHERE is_blocked = 0
         ORDER BY total_earnings DESC, xp_points DESC LIMIT 50`
      ).all()).results || [];
      const leaderboard = rows.map((r, idx) => ({
        position: idx + 1,
        displayName: (r.name && r.name.trim()) ? r.name.trim() : (r.email || "Driver").split("@")[0],
        totalEarnings: Number(r.total_earnings || 0),
        acceptedOrders: Number(r.accepted_orders || 0),
        xpPoints: Number(r.xp_points || 0),
        rankTier: r.rank_tier || computeRankTier(r.xp_points, r.total_earnings)
      }));
      return json({ leaderboard });
    }

    // Sincronizar estadísticas persistentes (no se pierden aunque limpie historial local)
    if (request.method === "POST" && url.pathname === "/sync-stats") {
      const { email = "", deviceId = "", deltaEarnings = 0, deltaOrders = 0, deltaXp = 0 } = await request.json();
      if (!email && !deviceId) return json({ error: "Falta email o deviceId" }, 400);
      const user = email
        ? await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email.toLowerCase()).first()
        : await env.DB.prepare("SELECT * FROM users WHERE device_id = ?").bind(deviceId).first();
      if (!user) return json({ error: "Usuario no encontrado" }, 404);

      const newEarnings = Number(user.total_earnings || 0) + Math.max(0, Number(deltaEarnings || 0));
      const newOrders = Number(user.accepted_orders || 0) + Math.max(0, Number(deltaOrders || 0));
      const newXp = Number(user.xp_points || 0) + Math.max(0, Number(deltaXp || 0));
      const newRank = computeRankTier(newXp, newEarnings);

      await env.DB.prepare(
        `UPDATE users SET total_earnings = ?, accepted_orders = ?, xp_points = ?, rank_tier = ? WHERE id = ?`
      ).bind(newEarnings, newOrders, newXp, newRank, user.id).run();

      return json({ ok: true, totalEarnings: newEarnings, acceptedOrders: newOrders, xpPoints: newXp, rankTier: newRank });
    }

    // Registro con soporte de código de referido
    if (request.method === "POST" && url.pathname === "/register") {
      const { email, password, name = "", phone = "", deviceId = "", referralCode = "" } = await request.json();
      if (!email || !password || password.length < 6) {
        return json({ error: "Correo válido y contraseña de al menos 6 caracteres requeridos." }, 400);
      }
      const cleanEmail = email.trim().toLowerCase();
      const exists = await env.DB.prepare("SELECT id FROM users WHERE email = ?").bind(cleanEmail).first();
      if (exists) return json({ error: "Ese correo ya está registrado." }, 409);

      const passHash = await hashPassword(password);
      const myCode = generateReferralCode(cleanEmail);
      const cleanRef = referralCode.trim().toUpperCase();
      let initialExpires = 0;
      let initialTier = "none";
      let usedRef = "";

      if (cleanRef) {
        const inviter = await env.DB.prepare("SELECT * FROM users WHERE referral_code = ?").bind(cleanRef).first();
        if (inviter && inviter.email !== cleanEmail) {
          usedRef = cleanRef;
          const cfg = await getConfigMap(env);
          const rewardHours = Math.max(1, Number(cfg.referral_reward_hours || 24));
          const rewardMs = rewardHours * 60 * 60 * 1000;

          // Premio al que invitó
          const invBase = Math.max(Date.now(), Number(inviter.expires_at_ms || 0));
          const invNewExp = invBase + rewardMs;
          const invTier = inviter.tier && inviter.tier !== "none" ? inviter.tier : "pro";
          await env.DB.prepare(
            `UPDATE users SET referral_count = referral_count + 1, xp_points = xp_points + 150 WHERE id = ?`
          ).bind(inviter.id).run();
          await syncKvAndDb(env, {
            deviceId: inviter.device_id, email: inviter.email, tier: invTier,
            expiresAtMs: invNewExp, trialUsed: !!inviter.trial_used, isTrial: false, isBlocked: !!inviter.is_blocked
          });

          // Premio al nuevo usuario
          initialExpires = Date.now() + rewardMs;
          initialTier = "pro";
        }
      }

      await env.DB.prepare(
        `INSERT INTO users (email, password_hash, name, phone, device_id, tier, expires_at_ms, referral_code, referred_by, created_at_ms)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
      ).bind(cleanEmail, passHash, name.trim(), phone.trim(), deviceId.trim(), initialTier, initialExpires, myCode, usedRef, Date.now()).run();

      if (initialExpires > 0 && deviceId.trim()) {
        await syncKvAndDb(env, {
          deviceId: deviceId.trim(), email: cleanEmail, tier: initialTier,
          expiresAtMs: initialExpires, trialUsed: false, isTrial: false, isBlocked: false
        });
      }

      return json({
        ok: true, email: cleanEmail, name: name.trim(), deviceId: deviceId.trim(),
        referralCode: myCode, referredApplied: Boolean(usedRef), expiresAtMs: initialExpires
      });
    }

    // Login
    if (request.method === "POST" && url.pathname === "/login") {
      const { email, password, deviceId = "" } = await request.json();
      if (!email || !password) return json({ error: "Falta correo o contraseña." }, 400);
      const cleanEmail = email.trim().toLowerCase();
      const user = await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(cleanEmail).first();
      if (!user) return json({ error: "Usuario no encontrado." }, 401);
      if (user.is_blocked) return json({ error: "Tu cuenta está suspendida. Contacta soporte." }, 403);

      const passHash = await hashPassword(password);
      if (user.password_hash !== passHash) return json({ error: "Contraseña incorrecta." }, 401);

      let myCode = user.referral_code;
      if (!myCode) {
        myCode = generateReferralCode(cleanEmail);
        await env.DB.prepare("UPDATE users SET referral_code = ? WHERE id = ?").bind(myCode, user.id).run();
      }
      if (deviceId && deviceId !== user.device_id) {
        await env.DB.prepare("UPDATE users SET device_id = ? WHERE id = ?").bind(deviceId, user.id).run();
      }
      const active = user.expires_at_ms > Date.now();
      return json({
        ok: true, email: user.email, name: user.name, referralCode: myCode,
        referralCount: user.referral_count || 0, totalEarnings: user.total_earnings || 0,
        acceptedOrders: user.accepted_orders || 0, xpPoints: user.xp_points || 0,
        rankTier: user.rank_tier || "Bronce", tier: active ? user.tier : "none",
        expiresAtMs: user.expires_at_ms, active
      });
    }

    // Estado de licencia
    if (request.method === "GET" && url.pathname === "/license-status") {
      const deviceId = url.searchParams.get("deviceId");
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      const record = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (!record || record.blocked) {
        return json({ active: false, tier: "none", expiresAtMs: 0, trialUsed: !!record?.trialUsed, isTrial: false });
      }
      const active = record.expiresAtMs > Date.now();
      return json({
        active, tier: active ? record.tier : "none", expiresAtMs: record.expiresAtMs,
        trialUsed: !!record.trialUsed, isTrial: !!record.isTrial
      });
    }

    // 3 días gratis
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

    // Stripe Checkout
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
        headers: { "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`, "Content-Type": "application/x-www-form-urlencoded" },
        body: form.toString()
      });
      const session = await resp.json();
      if (!resp.ok) return json({ error: session.error?.message || "Error Stripe" }, 500);
      return json({ checkoutUrl: session.url });
    }

    // Webhook Stripe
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

    // Endpoints Admin PRO
    if (url.pathname.startsWith("/admin/")) {
      if (!isAdmin(request, env)) return json({ error: "No autorizado (ADMIN_KEY inválida)" }, 401);

      if (request.method === "GET" && (url.pathname === "/admin/dashboard" || url.pathname === "/admin/users")) {
        const users = (await env.DB.prepare("SELECT * FROM users ORDER BY id DESC LIMIT 300").all()).results || [];
        const payments = (await env.DB.prepare("SELECT * FROM payments ORDER BY id DESC LIMIT 100").all()).results || [];
        const announcements = (await env.DB.prepare("SELECT * FROM announcements ORDER BY id DESC LIMIT 30").all()).results || [];
        const config = await getConfigMap(env);
        return json({ users, payments, announcements, config });
      }

      if (request.method === "POST" && url.pathname === "/admin/create-user") {
        const { email, password, name = "", phone = "", deviceId = "", tier = "none", hours = 0 } = await request.json();
        if (!email || !password || password.length < 6) return json({ error: "Correo y contraseña (mín 6) requeridos." }, 400);
        const cleanEmail = email.trim().toLowerCase();
        const exists = await env.DB.prepare("SELECT id FROM users WHERE email = ?").bind(cleanEmail).first();
        if (exists) return json({ error: "Ese correo ya existe." }, 409);

        const passHash = await hashPassword(password);
        const myCode = generateReferralCode(cleanEmail);
        const expiresAtMs = hours > 0 ? Date.now() + Number(hours) * 60 * 60 * 1000 : 0;
        const activeTier = hours > 0 ? (tier === "none" ? "pro" : tier) : "none";

        await env.DB.prepare(
          `INSERT INTO users (email, password_hash, name, phone, device_id, tier, expires_at_ms, referral_code, created_at_ms)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
        ).bind(cleanEmail, passHash, name.trim(), phone.trim(), deviceId.trim(), activeTier, expiresAtMs, myCode, Date.now()).run();

        if (deviceId && expiresAtMs > 0) {
          await syncKvAndDb(env, { deviceId: deviceId.trim(), email: cleanEmail, tier: activeTier, expiresAtMs, trialUsed: false, isTrial: false, isBlocked: false });
        }
        return json({ ok: true, email: cleanEmail });
      }

      if (request.method === "POST" && url.pathname === "/admin/edit-user") {
        const b = await request.json();
        const u = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(b.id).first();
        if (!u) return json({ error: "Usuario no encontrado" }, 404);

        const newPassHash = b.password ? await hashPassword(b.password) : u.password_hash;
        const baseExp = Math.max(Date.now(), Number(u.expires_at_ms || 0));
        const newExp = Number(b.addHours || 0) !== 0 ? Math.max(0, baseExp + Number(b.addHours) * 60 * 60 * 1000) : Number(u.expires_at_ms || 0);
        const newRank = b.rankTier || computeRankTier(b.xpPoints, b.totalEarnings);

        await env.DB.prepare(
          `UPDATE users SET email=?, password_hash=?, name=?, phone=?, device_id=?, tier=?, expires_at_ms=?, is_blocked=?, total_earnings=?, accepted_orders=?, xp_points=?, rank_tier=? WHERE id=?`
        ).bind(
          b.email.toLowerCase(), newPassHash, b.name, b.phone, b.deviceId,
          b.tier, newExp, b.isBlocked ? 1 : 0, Number(b.totalEarnings || 0),
          Number(b.acceptedOrders || 0), Number(b.xpPoints || 0), newRank, b.id
        ).run();

        if (b.deviceId) {
          await syncKvAndDb(env, {
            deviceId: b.deviceId, email: b.email, tier: b.tier, expiresAtMs: newExp,
            trialUsed: !!u.trial_used, isTrial: false, isBlocked: !!b.isBlocked
          });
        }
        return json({ ok: true });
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

      if (request.method === "POST" && url.pathname === "/admin/delete-user") {
        const { email = "", deviceId = "" } = await request.json();
        if (email) await env.DB.prepare("DELETE FROM users WHERE email = ?").bind(email.toLowerCase()).run();
        if (deviceId) await env.LICENSES_KV.delete(`dev:${deviceId}`);
        return json({ ok: true });
      }

      if (request.method === "POST" && url.pathname === "/admin/announcement") {
        const { title = "", message = "", actionUrl = "", clearAll = false } = await request.json();
        await env.DB.prepare("UPDATE announcements SET active = 0").run();
        if (!clearAll && title && message) {
          await env.DB.prepare(
            `INSERT INTO announcements (title, message, target, action_url, active, created_at_ms) VALUES (?, ?, 'global', ?, 1, ?)`
          ).bind(title, message, actionUrl, Date.now()).run();
        }
        return json({ ok: true });
      }

      if (request.method === "POST" && url.pathname === "/admin/config") {
        const body = await request.json();
        for (const [k, v] of Object.entries(body)) {
          await env.DB.prepare(
            `INSERT INTO app_config (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value`
          ).bind(k, String(v)).run();
        }
        return json({ ok: true });
      }
    }

    return json({ ok: true, service: "DashPilotAuto PRO API" });
  }
};
