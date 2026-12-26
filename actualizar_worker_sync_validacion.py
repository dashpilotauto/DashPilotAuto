from pathlib import Path

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Agregar endpoint /sync-profile justo antes de // Registro con ID de usuario
if 'url.pathname === "/sync-profile"' not in s:
    sync_ep = '''
    // Sincronización en tiempo real del perfil desde Admin hacia la App
    if (request.method === "GET" && url.pathname === "/sync-profile") {
      const username = (url.searchParams.get("username") || "").trim();
      const email = (url.searchParams.get("email") || "").trim().toLowerCase();
      const deviceId = (url.searchParams.get("deviceId") || "").trim();
      const user = username
        ? await env.DB.prepare("SELECT * FROM users WHERE UPPER(username) = ?").bind(username.toUpperCase()).first()
        : email
          ? await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email).first()
          : await env.DB.prepare("SELECT * FROM users WHERE device_id = ?").bind(deviceId).first();
      if (!user) return json({ ok: false, deleted: true, error: "Cuenta no encontrada" }, 404);

      const tempBlocked = Number(user.blocked_until_ms || 0) > Date.now();
      const isMainAdmin = user.role === "admin";
      const active = !user.is_blocked && !tempBlocked && (isMainAdmin || Number(user.expires_at_ms || 0) > Date.now());
      return json({
        ok: true,
        username: user.username || `DP-${String(user.id).padStart(4, "0")}`,
        email: user.email,
        name: user.name || "",
        phone: user.phone || "",
        role: user.role || "user",
        referralCode: user.referral_code || "",
        referralCount: user.referral_count || 0,
        totalEarnings: Number(user.total_earnings || 0),
        acceptedOrders: Number(user.accepted_orders || 0),
        xpPoints: Number(user.xp_points || 0),
        userLevel: Number(user.user_level || 1),
        diamonds: Number(user.diamonds || 0),
        rankTier: user.rank_tier || "Bronce I",
        tier: active ? (isMainAdmin ? "elite" : user.tier) : "none",
        expiresAtMs: isMainAdmin ? 0 : Number(user.expires_at_ms || 0),
        isBlocked: Boolean(user.is_blocked),
        blockedUntilMs: Number(user.blocked_until_ms || 0),
        active
      });
    }
'''
    s = s.replace("    // Registro con ID de usuario (username)", sync_ep + "\n    // Registro con ID de usuario (username)", 1)

# 2. Reforzar validaciones y unicidad en /register
old_reg_check = '''      if (!email || !password || password.length < 6) {
        return json({ error: "Correo válido y contraseña de al menos 6 caracteres requeridos." }, 400);
      }
      const cleanEmail = email.trim().toLowerCase();
      const cleanUser = (username.trim() || generateUsername()).toUpperCase();

      const exists = await env.DB.prepare("SELECT id FROM users WHERE email = ? OR UPPER(username) = ?").bind(cleanEmail, cleanUser).first();
      if (exists) return json({ error: "Ese correo o ID de usuario ya está registrado." }, 409);'''

new_reg_check = '''      const cleanEmail = (email || "").trim().toLowerCase();
      const cleanPhone = (phone || "").replace(/[^0-9+]/g, "");
      const phoneDigits = cleanPhone.replace(/[^0-9]/g, "");
      const cleanUser = (username.trim() || generateUsername()).toUpperCase();
      const emailOk = /^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$/.test(cleanEmail);
      const passOk = password && password.length >= 8 && /[A-Z]/.test(password) && /[0-9]/.test(password);

      if (!emailOk) return json({ error: "Ingresa un correo electrónico válido." }, 400);
      if (phoneDigits.length < 10) return json({ error: "Ingresa un número de teléfono válido (mínimo 10 dígitos)." }, 400);
      if (!passOk) return json({ error: "La contraseña debe tener mínimo 8 caracteres, 1 mayúscula y 1 número." }, 400);

      const exists = await env.DB.prepare(
        "SELECT id, email, phone, username FROM users WHERE email = ? OR UPPER(username) = ? OR (phone != '' AND phone = ?)"
      ).bind(cleanEmail, cleanUser, cleanPhone).first();
      if (exists) {
        if (exists.email === cleanEmail) return json({ error: "Ese correo ya está registrado en otra cuenta." }, 409);
        if ((exists.username || "").toUpperCase() === cleanUser) return json({ error: "Ese ID de usuario ya existe." }, 409);
        return json({ error: "Ese número de teléfono ya está registrado en otra cuenta." }, 409);
      }'''

if old_reg_check in s:
    s = s.replace(old_reg_check, new_reg_check, 1)
    s = s.replace("phone.trim()", "cleanPhone")
    print("✅ Validación estricta y unicidad aplicadas en /register.")
else:
    print("ℹ️ /register ya estaba actualizado o requiere revisión.")

p.write_text(s, encoding="utf-8")
