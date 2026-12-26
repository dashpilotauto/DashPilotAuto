from pathlib import Path

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Escalera de premios por hitos (5 referidos = +168h, 10 referidos = +720h) en /register
old_ref_block = '''          const invNewExp = Math.max(Date.now(), Number(inviter.expires_at_ms || 0)) + rewardMs;
          const invTier = inviter.tier && inviter.tier !== "none" ? inviter.tier : "pro";
          await env.DB.prepare("UPDATE users SET referral_count = referral_count + 1, xp_points = xp_points + 150, diamonds = diamonds + 50 WHERE id = ?").bind(inviter.id).run();'''

new_ref_block = '''          const newRefCount = Number(inviter.referral_count || 0) + 1;
          let milestoneMs = 0;
          if (newRefCount === 5) milestoneMs = 168 * 3600000;      // +1 semana al llegar a 5
          else if (newRefCount === 10) milestoneMs = 720 * 3600000; // +1 mes al llegar a 10
          const invNewExp = Math.max(Date.now(), Number(inviter.expires_at_ms || 0)) + rewardMs + milestoneMs;
          const invTier = inviter.tier && inviter.tier !== "none" ? inviter.tier : "pro";
          await env.DB.prepare("UPDATE users SET referral_count = ?, xp_points = xp_points + 150, diamonds = diamonds + 50 WHERE id = ?").bind(newRefCount, inviter.id).run();'''

if old_ref_block in s:
    s = s.replace(old_ref_block, new_ref_block, 1)
    print("✅ Escalera de referidos (5 = +1 semana, 10 = +1 mes) agregada en /register.")
else:
    print("ℹ️ Bloque de referidos ya actualizado o con formato distinto.")

# 2. Endpoint /update-profile (editar nombre, teléfono y contraseña)
if 'url.pathname === "/update-profile"' not in s:
    update_ep = '''
    // Fase 5: Editar perfil del usuario (nombre, teléfono único y contraseña)
    if (request.method === "POST" && url.pathname === "/update-profile") {
      const { username = "", email = "", name = "", phone = "", currentPassword = "", newPassword = "" } = await request.json();
      const user = username
        ? await env.DB.prepare("SELECT * FROM users WHERE UPPER(username) = ?").bind(username.toUpperCase()).first()
        : await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email.toLowerCase()).first();
      if (!user) return json({ error: "Usuario no encontrado." }, 404);

      const cleanName = name.trim();
      const cleanPhone = phone.replace(/[^0-9+]/g, "");
      const phoneDigits = cleanPhone.replace(/[^0-9]/g, "");
      if (cleanPhone && phoneDigits.length < 10) {
        return json({ error: "El teléfono debe tener al menos 10 dígitos." }, 400);
      }
      if (cleanPhone && cleanPhone !== (user.phone || "")) {
        const dup = await env.DB.prepare("SELECT id FROM users WHERE phone = ? AND id != ?").bind(cleanPhone, user.id).first();
        if (dup) return json({ error: "Ese número de teléfono ya pertenece a otra cuenta." }, 409);
      }

      let passHash = user.password_hash;
      if (newPassword) {
        if (!currentPassword) return json({ error: "Ingresa tu contraseña actual para cambiarla." }, 400);
        const curHash = await hashPassword(currentPassword);
        if (curHash !== user.password_hash) return json({ error: "La contraseña actual es incorrecta." }, 401);
        const passOk = newPassword.length >= 8 && /[A-Z]/.test(newPassword) && /[0-9]/.test(newPassword);
        if (!passOk) return json({ error: "Nueva contraseña: mínimo 8 caracteres, 1 mayúscula y 1 número." }, 400);
        passHash = await hashPassword(newPassword);
      }

      await env.DB.prepare(
        "UPDATE users SET name = ?, phone = ?, password_hash = ? WHERE id = ?"
      ).bind(cleanName || user.name || "", cleanPhone || user.phone || "", passHash, user.id).run();

      return json({ ok: true, name: cleanName || user.name || "", phone: cleanPhone || user.phone || "", message: "Perfil actualizado correctamente." });
    }
'''
    s = s.replace("    // Login por ID de Usuario O Correo", update_ep + "\n    // Login por ID de Usuario O Correo", 1)
    print("✅ Endpoint /update-profile agregado a worker.js.")

p.write_text(s, encoding="utf-8")
