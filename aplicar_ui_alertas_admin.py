from pathlib import Path
import re

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Pestaña en la barra de navegación
tab_old = '<div class="tab active" onclick="showTab(\'users\',this)">Usuarios y Control</div>'
tab_new = (
    '<div class="tab active" onclick="showTab(\'users\',this)">Usuarios y Control</div>\n'
    '      <div class="tab" id="alertsTabBtn" onclick="showTab(\'alerts\',this)">Centro de Alertas</div>'
)
if 'id="alertsTabBtn"' not in s:
    assert tab_old in s, "No se encontró la pestaña Usuarios y Control."
    s = s.replace(tab_old, tab_new, 1)

# 2. Sección #tab-alerts justo después de #tab-users
users_end = '    </div>\n\n    <!-- TAB ANUNCIOS -->'
alerts_sec = '''    </div>

    <!-- TAB ALERTAS -->
    <div id="tab-alerts" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:12px">
          <h2 style="margin:0">Centro de Alertas en Vivo (Anti-Trampa / Seguridad)</h2>
          <button class="blue" onclick="loadAlerts()">Actualizar Alertas</button>
        </div>
        <div id="alertsList">Cargando alertas...</div>
      </div>
    </div>

    <!-- TAB ANUNCIOS -->'''
if 'id="tab-alerts"' not in s:
    assert users_end in s, "No se encontró el cierre de #tab-users."
    s = s.replace(users_end, alerts_sec, 1)

# 3. Badge ● En línea en renderUsers()
ver_anchor = 'const verTag = u.is_verified ? \' <span class="badge" style="background:#0369a1;color:#e0f2fe">✓ VERIFICADO</span>\' : \'\';'
online_snippet = '''
    const lastSeen = Number(u.last_seen_ms || 0);
    const diffSec = lastSeen > 0 ? Math.floor((Date.now() - lastSeen) / 1000) : -1;
    const onlineTag = (diffSec >= 0 && diffSec <= 45)
      ? ' <span class="badge" style="background:#065f46;color:#6ee7b7">● En línea</span>'
      : (diffSec > 45 ? ' <span class="badge" style="background:#1e293b;color:#94a3b8">Hace ' + Math.max(1, Math.floor(diffSec / 60)) + 'm</span>' : '');'''
if "const onlineTag =" not in s:
    assert ver_anchor in s, "No se encontró verTag en renderUsers()."
    s = s.replace(ver_anchor, ver_anchor + online_snippet, 1)
    s = s.replace("${verTag}${otpTag}", "${verTag}${onlineTag}${otpTag}", 1)

# 4. Actualizar showTab() para cargar alertas al abrir la pestaña
show_old = '''function showTab(name, el) {
  document.querySelectorAll(".section").forEach(s => s.classList.remove("active"));
  document.querySelectorAll(".tab").forEach(t => t.classList.remove("active"));
  $("tab-" + name).classList.add("active");
  el.classList.add("active");
}'''
show_new = '''function showTab(name, el) {
  document.querySelectorAll(".section").forEach(s => s.classList.remove("active"));
  document.querySelectorAll(".tab").forEach(t => t.classList.remove("active"));
  $("tab-" + name).classList.add("active");
  el.classList.add("active");
  if (name === "alerts") loadAlerts();
}'''
if show_old in s:
    s = s.replace(show_old, show_new, 1)

# 5. Funciones JS de alertas (nivel superior, usando api() y escape seguro)
if "async function loadAlerts()" not in s:
    js_block = '''
async function loadAlerts() {
  const box = $("alertsList");
  if (!box) return;
  try {
    const d = await api("/admin/alerts");
    const list = d.alerts || [];
    const openCount = list.filter(a => !a.resolved).length;
    const btn = $("alertsTabBtn");
    if (btn) btn.textContent = openCount > 0 ? `Centro de Alertas (${openCount})` : "Centro de Alertas";
    if (!list.length) {
      box.innerHTML = "<p style=\\"color:#94a3b8\\">Sin alertas de seguridad registradas.</p>";
      return;
    }
    box.innerHTML = list.map(a => {
      const dateStr = a.created_at ? new Date(Number(a.created_at)).toLocaleString() : "";
      const statusBadge = a.resolved
        ? '<span class="badge gray">RESUELTA</span>'
        : '<span class="badge off">ACTIVA</span>';
      const safeUser = String(a.user_id || "").replace(/[^a-zA-Z0-9_-]/g, "");
      const safeReason = String(a.alert_type || "Anti-Trampa").replace(/[^a-zA-Z0-9 _-]/g, "");
      return `<div style="border:1px solid #334155;border-radius:10px;padding:12px;margin-bottom:10px;background:#081020">
        <div class="row" style="justify-content:space-between">
          <div><b>${a.alert_type || "ALERTA"}</b> · Usuario: <code>${a.user_id || "-"}</code> ${statusBadge}</div>
          <small style="color:#94a3b8">${dateStr}</small>
        </div>
        <div style="margin-top:6px;color:#e2e8f0;font-size:13px">${a.details || ""}</div>
        <div class="row" style="margin-top:10px">
          ${!a.resolved ? `<button class="blue" onclick="resolveAlert(${Number(a.id) || 0})">Marcar Resuelta</button>` : ""}
          <button class="red" onclick="quickBanAlert('${safeUser}','${safeReason}')">Bloqueo Permanente (1 clic)</button>
        </div>
      </div>`;
    }).join("");
  } catch (e) {
    box.innerHTML = `<p style="color:#f87171">Error cargando alertas: ${e.message}</p>`;
  }
}

async function resolveAlert(id) {
  await api("/admin/resolve-alert", { id });
  loadAlerts();
}

async function quickBanAlert(userId, reason) {
  if (!userId || userId === "UNKNOWN") return;
  if (!confirm(`¿Aplicar bloqueo permanente a ${userId}?`)) return;
  await api("/admin/quick-ban", { userId, reason });
  loadAlerts();
  loadData();
}

setInterval(() => {
  if ($("panel") && $("panel").style.display !== "none") loadAlerts();
}, 20000);
'''
    anchor_cfg = "async function saveConfig() {"
    assert anchor_cfg in s, "No se encontró saveConfig()."
    s = s.replace(anchor_cfg, js_block + "\n" + anchor_cfg, 1)

# Disparar loadAlerts() al cargar el dashboard
render_line = "renderUsers(); renderRanked(); renderAnnouncements(); renderPayments(); renderCoupons(); renderMissions();"
if render_line in s and "renderUsers(); renderRanked(); renderAnnouncements(); renderPayments(); renderCoupons(); renderMissions(); loadAlerts();" not in s:
    s = s.replace(render_line, render_line + " loadAlerts();", 1)

p.write_text(s, encoding="utf-8")
print("✅ UI de Centro de Alertas y badge ● En línea aplicada.")
