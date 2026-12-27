from pathlib import Path

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Agregar pestaña Alertas junto a Usuarios y Control
tab_old = '<div class="tab active" onclick="showTab(\'users\',this)">Usuarios y Control</div>'
tab_new = (
    '<div class="tab active" onclick="showTab(\'users\',this)">Usuarios y Control</div>\n'
    '      <div class="tab" onclick="showTab(\'alerts\',this)" id="alertsTabBtn">Centro de Alertas</div>'
)
assert tab_old in s, "No se encontró la pestaña Usuarios y Control."
s = s.replace(tab_old, tab_new, 1)

# 2. Agregar contenedor #tab-alerts justo después del cierre de #tab-users
if 'id="tab-alerts"' not in s:
    alerts_panel = '''
  <div id="tab-alerts" class="panel" style="display:none">
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px">
        <h3 style="margin:0">Centro de Alertas en Vivo (Anti-Trampa / Seguridad)</h3>
        <button class="btn" onclick="loadAlerts()">Actualizar Alertas</button>
      </div>
      <div id="alertsList">Cargando alertas...</div>
    </div>
  </div>
'''
    idx_load = s.find("async function loadData()")
    assert idx_load != -1, "No se encontró loadData()."
    # Buscar el cierre del contenedor de pestañas previo a loadData()
    panel_anchor = s.rfind("</div>", 0, idx_load)
    s = s[:panel_anchor] + "</div>\n" + alerts_panel + s[panel_anchor + 6:]

# 3. Agregar indicador ● En línea / última conexión en la fila del usuario
ver_old = "const verTag = u.is_verified ? ' <span class=\"badge\" style=\"background:#0369a1;color:#e0f2fe\">✓ VERIFICADO</span>' : '';"
ver_new = (
    ver_old + "\n"
    "    const lastSeen = Number(u.last_seen_ms || 0);\n"
    "    const diffSec = lastSeen > 0 ? Math.floor((Date.now() - lastSeen) / 1000) : -1;\n"
    "    const onlineTag = (diffSec >= 0 && diffSec <= 45)\n"
    "      ? ' <span class=\"badge\" style=\"background:#065f46;color:#6ee7b7\">● En línea</span>'\n"
    "      : (diffSec > 45 ? ` <span class=\"badge\" style=\"background:#1e293b;color:#94a3b8\">Hace ${Math.max(1, Math.floor(diffSec/60))}m</span>` : '');"
)
assert ver_old in s, "No se encontró verTag."
s = s.replace(ver_old, ver_new, 1)
s = s.replace("${verTag}", "${verTag}${onlineTag}", 1)

# 4. Inyectar showTab hook + loadAlerts() + resolveAlert() + quickBan()
if "async function loadAlerts()" not in s:
    js_alerts = '''
async function loadAlerts() {
  const box = document.getElementById("alertsList");
  if (!box) return;
  try {
    const r = await fetch("/admin/alerts", { headers: { "x-admin-secret": adminSecret() } });
    const d = await r.json();
    const list = d.alerts || [];
    const openCount = list.filter(a => !a.resolved).length;
    const btn = document.getElementById("alertsTabBtn");
    if (btn) btn.textContent = openCount > 0 ? `Centro de Alertas (${openCount})` : "Centro de Alertas";
    if (!list.length) {
      box.innerHTML = "<p style=\\"color:#94a3b8\\">Sin alertas de seguridad registradas.</p>";
      return;
    }
    box.innerHTML = list.map(a => {
      const dateStr = a.created_at ? new Date(Number(a.created_at)).toLocaleString() : "";
      const statusBadge = a.resolved
        ? '<span class="badge" style="background:#1e293b;color:#94a3b8">RESUELTA</span>'
        : '<span class="badge" style="background:#7f1d1d;color:#fecaca">ACTIVA</span>';
      return `<div style="border:1px solid #334155;border-radius:10px;padding:12px;margin-bottom:10px;background:#0f172a">
        <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
          <div><b>${a.alert_type || "ALERTA"}</b> · Usuario: <code>${a.user_id || "-"}</code> ${statusBadge}</div>
          <small style="color:#94a3b8">${dateStr}</small>
        </div>
        <div style="margin-top:6px;color:#e2e8f0;font-size:13px">${a.details || ""}</div>
        <div style="margin-top:10px;display:flex;gap:8px;flex-wrap:wrap">
          ${!a.resolved ? `<button class="btn" onclick="resolveAlert(${a.id})">Marcar Resuelta</button>` : ""}
          <button class="btn" style="background:#dc2626;color:#fff" onclick="quickBanAlert('${a.user_id || ""}','${(a.alert_type || "Anti-Trampa").replace(/'/g, "")}')">Bloqueo Permanente (1 clic)</button>
        </div>
      </div>`;
    }).join("");
  } catch (e) {
    box.innerHTML = "<p style=\\"color:#f87171\\">Error cargando alertas.</p>";
  }
}
async function resolveAlert(id) {
  await fetch("/admin/resolve-alert", {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-admin-secret": adminSecret() },
    body: JSON.stringify({ id })
  });
  loadAlerts();
}
async function quickBanAlert(userId, reason) {
  if (!userId || userId === "UNKNOWN") return;
  if (!confirm(`¿Aplicar bloqueo permanente a ${userId}?`)) return;
  await fetch("/admin/quick-ban", {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-admin-secret": adminSecret() },
    body: JSON.stringify({ userId, reason })
  });
  loadAlerts();
  loadData();
}
const _origShowTab = typeof showTab === "function" ? showTab : null;
if (_origShowTab) {
  const _wrappedShowTab = showTab;
  window.showTab = function(name, el) {
    _wrappedShowTab(name, el);
    const alertsPanel = document.getElementById("tab-alerts");
    if (alertsPanel) alertsPanel.style.display = name === "alerts" ? "block" : "none";
    if (name === "alerts") loadAlerts();
  };
}
setInterval(() => { loadAlerts(); }, 20000);
'''
    s = s.replace("loadData();", "loadData();\nloadAlerts();" + js_alerts, 1)

p.write_text(s, encoding="utf-8")
print("✅ Centro de Alertas y badge ● En línea agregados a /admin en worker.js.")
