from pathlib import Path

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Agregar sección de Cupones en la pestaña Pagos del Panel Admin
if 'id="cpCode"' not in s:
    coupon_card = '''
      <div class="card">
        <h2>Crear Cupón de Descuento</h2>
        <div class="row">
          <input id="cpCode" placeholder="Código (ej. PROMO20)" style="width:160px">
          <input id="cpPct" type="number" value="20" min="5" max="90" style="width:100px" placeholder="% Desc">
          <input id="cpMax" type="number" value="50" min="1" style="width:100px" placeholder="Usos máx">
          <input id="cpDays" type="number" value="7" min="0" style="width:120px" placeholder="Días (0=sin fin)">
          <button onclick="createCoupon()">+ Crear Cupón</button>
        </div>
        <table style="margin-top:12px">
          <thead><tr><th>Código</th><th>Descuento</th><th>Usos</th><th>Expira</th><th>Acción</th></tr></thead>
          <tbody id="cpBody"></tbody>
        </table>
      </div>
'''
    s = s.replace(
        '<!-- TAB PAGOS -->\n    <div id="tab-payments" class="section">',
        '<!-- TAB PAGOS -->\n    <div id="tab-payments" class="section">' + coupon_card,
        1
    )

    s = s.replace(
        'renderUsers(); renderRanked(); renderAnnouncements(); renderPayments();',
        'renderUsers(); renderRanked(); renderAnnouncements(); renderPayments(); renderCoupons();',
        1
    )

    js_coupons = '''
function renderCoupons() {
  $("cpBody").innerHTML = (CACHE.coupons || []).map(c => {
    const exp = c.expires_at_ms > 0 ? new Date(c.expires_at_ms).toLocaleDateString() : "Sin límite";
    return \`<tr>
      <td><b><code>\${c.code}</code></b></td>
      <td><b>\${c.discount_percent}% OFF</b></td>
      <td>\${c.used_count} / \${c.max_uses}</td>
      <td>\${exp}</td>
      <td><button class="red" onclick="deleteCoupon(\${c.id})">Borrar</button></td>
    </tr>\`;
  }).join("");
}
async function createCoupon() {
  const code = $("cpCode").value.trim().toUpperCase();
  const discountPercent = Number($("cpPct").value || 20);
  const maxUses = Number($("cpMax").value || 50);
  const days = Number($("cpDays").value || 0);
  if (!code) return alert("Escribe un código de cupón.");
  await api("/admin/coupon", { code, discountPercent, maxUses, days });
  $("cpCode").value = "";
  loadData();
}
async function deleteCoupon(deleteId) {
  if (confirm("¿Eliminar cupón?")) { await api("/admin/coupon", { deleteId }); loadData(); }
}
'''
    s = s.replace("function renderPayments() {", js_coupons + "\nfunction renderPayments() {", 1)

# 2. Devolver coupons en /admin/dashboard
s = s.replace(
    'const config = await getConfigMap(env);\n        return json({ users, payments, announcements, config });',
    'const coupons = (await env.DB.prepare("SELECT * FROM coupons ORDER BY id DESC LIMIT 100").all()).results || [];\n        const config = await getConfigMap(env);\n        return json({ users, payments, announcements, coupons, config });',
    1
)

# 3. Endpoint /admin/coupon
if 'url.pathname === "/admin/coupon"' not in s:
    admin_cp = '''
      if (request.method === "POST" && url.pathname === "/admin/coupon") {
        const { deleteId = 0, code = "", discountPercent = 10, maxUses = 50, days = 0 } = await request.json();
        if (deleteId > 0) {
          await env.DB.prepare("DELETE FROM coupons WHERE id = ?").bind(deleteId).run();
          return json({ ok: true });
        }
        const cleanCode = code.trim().toUpperCase();
        const pct = Math.min(90, Math.max(5, Number(discountPercent || 10)));
        if (!cleanCode) return json({ error: "Código requerido." }, 400);
        const expMs = Number(days || 0) > 0 ? Date.now() + Number(days) * 86400000 : 0;
        await env.DB.prepare(
          `INSERT INTO coupons (code, discount_percent, max_uses, used_count, expires_at_ms, active, created_at_ms)
           VALUES (?, ?, ?, 0, ?, 1, ?)
           ON CONFLICT(code) DO UPDATE SET discount_percent=excluded.discount_percent, max_uses=excluded.max_uses, expires_at_ms=excluded.expires_at_ms, active=1`
        ).bind(cleanCode, pct, Math.max(1, Number(maxUses || 50)), expMs, Date.now()).run();
        return json({ ok: true, code: cleanCode, discountPercent: pct });
      }
'''
    s = s.replace('if (request.method === "POST" && url.pathname === "/admin/config")',
                  admin_cp + '\n      if (request.method === "POST" && url.pathname === "/admin/config")', 1)

# 4. Endpoints públicos: /validate-coupon y /my-payments
if 'url.pathname === "/validate-coupon"' not in s:
    pub_eps = '''
    // Validar cupón de descuento
    if (request.method === "GET" && url.pathname === "/validate-coupon") {
      const code = (url.searchParams.get("code") || "").trim().toUpperCase();
      if (!code) return json({ valid: false, error: "Ingresa un código." }, 400);
      const cp = await env.DB.prepare("SELECT * FROM coupons WHERE code = ? AND active = 1").bind(code).first();
      if (!cp) return json({ valid: false, error: "Cupón no encontrado o inactivo." }, 404);
      if (cp.expires_at_ms > 0 && cp.expires_at_ms < Date.now()) return json({ valid: false, error: "Este cupón ya expiró." }, 400);
      if (cp.used_count >= cp.max_uses) return json({ valid: false, error: "Este cupón alcanzó su límite de usos." }, 400);
      return json({ valid: true, code: cp.code, discountPercent: cp.discount_percent });
    }

    // Historial de facturas / pagos del usuario
    if (request.method === "GET" && url.pathname === "/my-payments") {
      const email = (url.searchParams.get("email") || "").trim().toLowerCase();
      const deviceId = (url.searchParams.get("deviceId") || "").trim();
      const rows = email
        ? (await env.DB.prepare("SELECT plan_id, tier, amount_cents, duration_hours, created_at_ms FROM payments WHERE LOWER(user_email) = ? OR device_id = ? ORDER BY id DESC LIMIT 30").bind(email, deviceId).all()).results || []
        : (await env.DB.prepare("SELECT plan_id, tier, amount_cents, duration_hours, created_at_ms FROM payments WHERE device_id = ? ORDER BY id DESC LIMIT 30").bind(deviceId).all()).results || [];
      return json({ payments: rows });
    }
'''
    s = s.replace('if (request.method === "POST" && url.pathname === "/create-checkout")',
                  pub_eps + '\n    if (request.method === "POST" && url.pathname === "/create-checkout")', 1)

# 5. Aplicar descuento del cupón en /create-checkout
if "couponCode = \"\"" not in s:
    s = s.replace(
        'const { deviceId, planId, tier, durationHours, email = "" } = await request.json();',
        'const { deviceId, planId, tier, durationHours, email = "", couponCode = "" } = await request.json();',
        1
    )
    s = s.replace(
        'form.append("line_items[0][price_data][unit_amount]", String(item.amountCents));\n      form.append("line_items[0][price_data][product_data][name]", item.name);',
        '''let finalAmount = item.amountCents;
      let finalName = item.name;
      const cleanCp = (couponCode || "").trim().toUpperCase();
      if (cleanCp && env.DB) {
        const cp = await env.DB.prepare("SELECT * FROM coupons WHERE code = ? AND active = 1").bind(cleanCp).first();
        if (cp && cp.used_count < cp.max_uses && (cp.expires_at_ms === 0 || cp.expires_at_ms > Date.now())) {
          finalAmount = Math.max(50, Math.round(item.amountCents * (100 - cp.discount_percent) / 100));
          finalName = `${item.name} (Cupón ${cp.code} -${cp.discount_percent}%)`;
          await env.DB.prepare("UPDATE coupons SET used_count = used_count + 1 WHERE id = ?").bind(cp.id).run();
        }
      }
      form.append("line_items[0][price_data][unit_amount]", String(finalAmount));
      form.append("line_items[0][price_data][product_data][name]", finalName);''',
        1
    )

p.write_text(s, encoding="utf-8")
print("✅ worker.js actualizado con Fase 2 (Cupones, Descuentos Stripe e Historial Mis Pagos).")
