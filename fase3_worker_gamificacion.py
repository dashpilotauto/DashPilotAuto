from pathlib import Path

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Agregar controles de Tienda de Diamantes, Misiones Diarias y Nueva Temporada en el Panel Admin (pestaña Ranked)
if 'id="mTitle"' not in s:
    ranked_extras = '''
      <div class="card">
        <h2>Temporada Actual del Ranked (<span id="sSeason">Temporada 1</span>)</h2>
        <p style="color:var(--muted);font-size:13px">Al cerrar temporada, el Top 3 recibe días gratis automáticos (+72h, +48h, +24h), +1 corona de campeón y se reinician las ganancias/órdenes para la nueva temporada.</p>
        <button class="amber" onclick="closeSeason()">🏆 Cerrar Temporada y Premiar Top 3</button>
      </div>

      <div class="card">
        <h2>Tienda de Diamantes (Precios en 💎)</h2>
        <div class="row">
          <div><label>+6 horas PRO (💎)</label><input id="cfgShop6h" type="number" value="200" style="width:120px"></div>
          <div><label>+24 horas PRO (💎)</label><input id="cfgShop24h" type="number" value="500" style="width:120px"></div>
          <div><label>+72 horas PRO (💎)</label><input id="cfgShop72h" type="number" value="1200" style="width:120px"></div>
          <button onclick="saveShopConfig()" style="margin-top:16px">Guardar Precios</button>
        </div>
      </div>

      <div class="card">
        <h2>Misiones Diarias</h2>
        <div class="row">
          <input id="mTitle" placeholder="Título (ej. Racha Express)" style="flex:1;min-width:160px">
          <input id="mDesc" placeholder="Descripción" style="flex:1;min-width:160px">
          <input id="mTarget" type="number" value="5" style="width:90px" placeholder="Órdenes">
          <input id="mXp" type="number" value="100" style="width:85px" placeholder="XP">
          <input id="mDia" type="number" value="25" style="width:85px" placeholder="💎">
          <button onclick="createMission()">+ Crear Misión</button>
        </div>
        <table style="margin-top:10px">
          <thead><tr><th>Misión</th><th>Meta</th><th>Premio</th><th>Acción</th></tr></thead>
          <tbody id="mBody"></tbody>
        </table>
      </div>
'''
    s = s.replace(
        '<!-- TAB RANKED / NIVELES / DIAMANTES -->\n    <div id="tab-ranked" class="section">',
        '<!-- TAB RANKED / NIVELES / DIAMANTES -->\n    <div id="tab-ranked" class="section">' + ranked_extras,
        1
    )

    s = s.replace(
        'renderUsers(); renderRanked(); renderAnnouncements(); renderPayments(); renderCoupons();',
        'renderUsers(); renderRanked(); renderAnnouncements(); renderPayments(); renderCoupons(); renderMissions();'
        '\n    $("sSeason").textContent = "Temporada " + (CACHE.config.season_number || "1");'
        '\n    $("cfgShop6h").value = CACHE.config.shop_6h_diamonds || "200";'
        '\n    $("cfgShop24h").value = CACHE.config.shop_24h_diamonds || "500";'
        '\n    $("cfgShop72h").value = CACHE.config.shop_72h_diamonds || "1200";',
        1
    )

    js_fase3 = '''
function renderMissions() {
  $("mBody").innerHTML = (CACHE.missions || []).map(function(m) {
    return "<tr>" +
      "<td><b>" + m.title + "</b><br><small>" + (m.description || "") + "</small></td>" +
      "<td>" + m.target_orders + " órdenes</td>" +
      "<td>+" + m.reward_xp + " XP • +" + m.reward_diamonds + " 💎</td>" +
      "<td><button class='red' onclick='deleteMission(" + m.id + ")'>Borrar</button></td>" +
      "</tr>";
  }).join("");
}
async function createMission() {
  const title = $("mTitle").value.trim();
  if (!title) return alert("Escribe el título de la misión.");
  await api("/admin/mission", {
    title, description: $("mDesc").value.trim(),
    targetOrders: Number($("mTarget").value || 5),
    rewardXp: Number($("mXp").value || 100),
    rewardDiamonds: Number($("mDia").value || 25)
  });
  $("mTitle").value = ""; $("mDesc").value = "";
  loadData();
}
async function deleteMission(deleteId) {
  if (confirm("¿Eliminar misión?")) { await api("/admin/mission", { deleteId }); loadData(); }
}
async function saveShopConfig() {
  await api("/admin/config", {
    shop_6h_diamonds: String($("cfgShop6h").value || "200"),
    shop_24h_diamonds: String($("cfgShop24h").value || "500"),
    shop_72h_diamonds: String($("cfgShop72h").value || "1200")
  });
  alert("Precios de la Tienda de Diamantes guardados.");
  loadData();
}
async function closeSeason() {
  if (!confirm("¿Cerrar la temporada actual, premiar al Top 3 (+72h/+48h/+24h) y reiniciar el Ranked?")) return;
  const r = await api("/admin/new-season", {});
  alert("¡Nueva Temporada " + r.newSeason + " iniciada! Top 3 premiado.");
  loadData();
}
'''
    s = s.replace("function renderCoupons() {", js_fase3 + "\nfunction renderCoupons() {", 1)

# 2. Devolver missions en /admin/dashboard
s = s.replace(
    'const coupons = (await env.DB.prepare("SELECT * FROM coupons ORDER BY id DESC LIMIT 100").all()).results || [];',
    'const coupons = (await env.DB.prepare("SELECT * FROM coupons ORDER BY id DESC LIMIT 100").all()).results || [];\n        const missions = (await env.DB.prepare("SELECT * FROM daily_missions ORDER BY id DESC LIMIT 50").all()).results || [];',
    1
)
s = s.replace(
    'return json({ users, payments, announcements, coupons, config });',
    'return json({ users, payments, announcements, coupons, missions, config });',
    1
)

# 3. Endpoints Admin: /admin/mission y /admin/new-season
if 'url.pathname === "/admin/mission"' not in s:
    admin_f3 = '''
      if (request.method === "POST" && url.pathname === "/admin/mission") {
        const { deleteId = 0, title = "", description = "", targetOrders = 5, rewardXp = 100, rewardDiamonds = 25 } = await request.json();
        if (deleteId > 0) {
          await env.DB.prepare("DELETE FROM daily_missions WHERE id = ?").bind(deleteId).run();
          return json({ ok: true });
        }
        if (!title.trim()) return json({ error: "Título requerido." }, 400);
        await env.DB.prepare(
          `INSERT INTO daily_missions (title, description, target_orders, reward_xp, reward_diamonds, active, created_at_ms)
           VALUES (?, ?, ?, ?, ?, 1, ?)`
        ).bind(title.trim(), description.trim(), Math.max(1, Number(targetOrders)), Math.max(0, Number(rewardXp)), Math.max(0, Number(rewardDiamonds)), Date.now()).run();
        return json({ ok: true });
      }

      if (request.method === "POST" && url.pathname === "/admin/new-season") {
        const cfg = await getConfigMap(env);
        const curSeason = Number(cfg.season_number || 1);
        const top3 = (await env.DB.prepare(
          "SELECT * FROM users WHERE is_blocked = 0 AND total_earnings > 0 ORDER BY total_earnings DESC, xp_points DESC LIMIT 3"
        ).all()).results || [];
        const bonusHours = [72, 48, 24];
        for (let i = 0; i < top3.length; i++) {
          const u = top3[i];
          const addMs = bonusHours[i] * 3600000;
          const newExp = Math.max(Date.now(), Number(u.expires_at_ms || 0)) + addMs;
          const tier = u.tier && u.tier !== "none" ? u.tier : "pro";
          await env.DB.prepare("UPDATE users SET season_wins = season_wins + 1, diamonds = diamonds + 100 WHERE id = ?").bind(u.id).run();
          await syncKvAndDb(env, { deviceId: u.device_id, email: u.email, tier, expiresAtMs: newExp, trialUsed: !!u.trial_used, isTrial: false, isBlocked: !!u.is_blocked });
        }
        await env.DB.prepare("UPDATE users SET total_earnings = 0, accepted_orders = 0").run();
        const nextSeason = curSeason + 1;
        await env.DB.prepare(
          "INSERT INTO app_config (key, value) VALUES ('season_number', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value"
        ).bind(String(nextSeason)).run();
        return json({ ok: true, newSeason: nextSeason, rewarded: top3.length });
      }
'''
    s = s.replace('if (request.method === "POST" && url.pathname === "/admin/coupon")',
                  admin_f3 + '\n      if (request.method === "POST" && url.pathname === "/admin/coupon")', 1)

# 4. Endpoints públicos: /shop-and-missions, /redeem-diamonds, /claim-mission
if 'url.pathname === "/shop-and-missions"' not in s:
    pub_f3 = '''
    // Tienda de Diamantes + Misiones Diarias + Temporada actual
    if (request.method === "GET" && url.pathname === "/shop-and-missions") {
      const username = (url.searchParams.get("username") || "").trim();
      const email = (url.searchParams.get("email") || "").trim().toLowerCase();
      const cfg = await getConfigMap(env);
      const user = username
        ? await env.DB.prepare("SELECT * FROM users WHERE UPPER(username) = ?").bind(username.toUpperCase()).first()
        : await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email).first();

      const today = new Date().toISOString().slice(0, 10);
      const missions = (await env.DB.prepare("SELECT * FROM daily_missions WHERE active = 1 ORDER BY id ASC").all()).results || [];
      let claimedIds = new Set();
      if (user) {
        const claims = (await env.DB.prepare("SELECT mission_id FROM mission_claims WHERE user_id = ? AND claim_day = ?").bind(user.id, today).all()).results || [];
        claimedIds = new Set(claims.map(c => c.mission_id));
      }

      return json({
        seasonNumber: Number(cfg.season_number || 1),
        userDiamonds: Number(user?.diamonds || 0),
        userOrders: Number(user?.accepted_orders || 0),
        seasonWins: Number(user?.season_wins || 0),
        shopItems: [
          { id: "pro_6h",  title: "+6 Horas PRO",  hours: 6,  costDiamonds: Number(cfg.shop_6h_diamonds || 200) },
          { id: "pro_24h", title: "+24 Horas PRO", hours: 24, costDiamonds: Number(cfg.shop_24h_diamonds || 500) },
          { id: "pro_72h", title: "+72 Horas PRO", hours: 72, costDiamonds: Number(cfg.shop_72h_diamonds || 1200) }
        ],
        missions: missions.map(m => ({
          id: m.id, title: m.title, description: m.description,
          targetOrders: m.target_orders, rewardXp: m.reward_xp, rewardDiamonds: m.reward_diamonds,
          claimed: claimedIds.has(m.id)
        }))
      });
    }

    // Canjear diamantes por horas PRO
    if (request.method === "POST" && url.pathname === "/redeem-diamonds") {
      const { username = "", email = "", itemId = "" } = await request.json();
      const cfg = await getConfigMap(env);
      const catalog = {
        pro_6h:  { hours: 6,  cost: Number(cfg.shop_6h_diamonds || 200) },
        pro_24h: { hours: 24, cost: Number(cfg.shop_24h_diamonds || 500) },
        pro_72h: { hours: 72, cost: Number(cfg.shop_72h_diamonds || 1200) }
      };
      const item = catalog[itemId];
      if (!item) return json({ error: "Artículo inválido." }, 400);

      const user = username
        ? await env.DB.prepare("SELECT * FROM users WHERE UPPER(username) = ?").bind(username.toUpperCase()).first()
        : await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email.toLowerCase()).first();
      if (!user) return json({ error: "Usuario no encontrado." }, 404);
      if (Number(user.diamonds || 0) < item.cost) return json({ error: `Necesitas ${item.cost} diamantes.` }, 400);

      const newDiamonds = Number(user.diamonds) - item.cost;
      const newExp = Math.max(Date.now(), Number(user.expires_at_ms || 0)) + item.hours * 3600000;
      const tier = user.tier && user.tier !== "none" ? user.tier : "pro";

      await env.DB.prepare("UPDATE users SET diamonds = ? WHERE id = ?").bind(newDiamonds, user.id).run();
      await syncKvAndDb(env, { deviceId: user.device_id, email: user.email, tier, expiresAtMs: newExp, trialUsed: !!user.trial_used, isTrial: false, isBlocked: !!user.is_blocked });
      return json({ ok: true, newDiamonds, addedHours: item.hours, expiresAtMs: newExp, message: `¡Canje exitoso! +${item.hours}h PRO agregadas.` });
    }

    // Reclamar recompensa de misión diaria
    if (request.method === "POST" && url.pathname === "/claim-mission") {
      const { username = "", email = "", missionId = 0 } = await request.json();
      const user = username
        ? await env.DB.prepare("SELECT * FROM users WHERE UPPER(username) = ?").bind(username.toUpperCase()).first()
        : await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email.toLowerCase()).first();
      if (!user) return json({ error: "Usuario no encontrado." }, 404);

      const mission = await env.DB.prepare("SELECT * FROM daily_missions WHERE id = ? AND active = 1").bind(missionId).first();
      if (!mission) return json({ error: "Misión no disponible." }, 404);
      if (Number(user.accepted_orders || 0) < Number(mission.target_orders || 1)) {
        return json({ error: `Aún te faltan órdenes (${user.accepted_orders || 0}/${mission.target_orders}).` }, 400);
      }

      const today = new Date().toISOString().slice(0, 10);
      const already = await env.DB.prepare("SELECT id FROM mission_claims WHERE user_id = ? AND mission_id = ? AND claim_day = ?").bind(user.id, mission.id, today).first();
      if (already) return json({ error: "Ya reclamaste esta misión hoy." }, 409);

      await env.DB.prepare("INSERT INTO mission_claims (user_id, mission_id, claim_day, claimed_at_ms) VALUES (?, ?, ?, ?)").bind(user.id, mission.id, today, Date.now()).run();
      const newXp = Number(user.xp_points || 0) + Number(mission.reward_xp || 0);
      const newDia = Number(user.diamonds || 0) + Number(mission.reward_diamonds || 0);
      const newLvl = Math.max(Number(user.user_level || 1), 1 + Math.floor(newXp / 250));
      await env.DB.prepare("UPDATE users SET xp_points = ?, diamonds = ?, user_level = ? WHERE id = ?").bind(newXp, newDia, newLvl, user.id).run();
      return json({ ok: true, newXp, newDiamonds: newDia, message: `¡Misión reclamada! +${mission.reward_xp} XP y +${mission.reward_diamonds} 💎` });
    }
'''
    s = s.replace('if (request.method === "GET" && url.pathname === "/validate-coupon")',
                  pub_f3 + '\n    if (request.method === "GET" && url.pathname === "/validate-coupon")', 1)

p.write_text(s, encoding="utf-8")
print("✅ worker.js actualizado con Fase 3 (Tienda de Diamantes, Misiones Diarias y Temporadas).")
