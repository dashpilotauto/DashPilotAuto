from pathlib import Path

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

# 1. Helper para generar session_token y código OTP de 6 dígitos
if "function generateSessionToken()" not in s:
    helpers = '''
function generateSessionToken() {
  return "st_" + Date.now().toString(36) + "_" + Math.random().toString(36).substring(2, 12);
}

function generateOtpCode() {
  return String(Math.floor(100000 + Math.random() * 900000));
}
'''
    s = s.replace("function generateUsername() {", helpers + "\nfunction generateUsername() {", 1)

# 2. Panel Admin HTML: mostrar insignia azul de verificado y código OTP activo + selector en modal Editar
if 'id="eVerified"' not in s:
    s = s.replace(
        '<div><label>Cantidad de Referidos</label><input id="eRefCount" type="number" style="width:100%"></div>',
        '<div><label>Cantidad de Referidos</label><input id="eRefCount" type="number" style="width:100%"></div>\n'
        '      <div><label>Cuenta Verificada (Insignia Azul)</label><select id="eVerified" style="width:100%"><option value="0">No</option><option value="1">Sí (Verificado ✓)</option></select></div>',
        1
    )
    s = s.replace(
        'const roleTag = u.role === "admin" ? \' <span class="badge adm">ADMIN</span>\' : \'\';',
        'const roleTag = u.role === "admin" ? \' <span class="badge adm">ADMIN</span>\' : \'\';\n'
        '    const verTag = u.is_verified ? \' <span class="badge" style="background:#0369a1;color:#e0f2fe">✓ VERIFICADO</span>\' : \'\';\n'
        '    const otpTag = (u.reset_code && Number(u.reset_expires_ms || 0) > Date.now()) ? `<br><span class="badge warn">OTP: ${u.reset_code}</span>` : \'\';',
        1
    )
    s = s.replace(
        '<td><b>${u.username || "DP-" + u.id}</b>${roleTag}<br><small>${u.email}</small>',
        '<td><b>${u.username || "DP-" + u.id}</b>${roleTag}${verTag}${otpTag}<br><small>${u.email}</small>',
        1
    )
    s = s.replace(
        '$("eRefCount").value = u.referral_count || 0;',
        '$("eRefCount").value = u.referral_count || 0;\n  $("eVerified").value = u.is_verified ? "1" : "0";',
        1
    )
    s = s.replace(
        'referralCount: Number($("eRefCount").value || 0)',
        'referralCount: Number($("eRefCount").value || 0),\n    isVerified: $("eVerified").value === "1"',
        1
    )

# 3. Guardar is_verified en /admin/edit-user
s = s.replace(
    'referral_code=?, referral_count=? WHERE id=?',
    'referral_code=?, referral_count=?, is_verified=? WHERE id=?'
)
s = s.replace(
    'b.referralCode || u.referral_code || "", Number(b.referralCount || 0), b.id',
    'b.referralCode || u.referral_code || "", Number(b.referralCount || 0), b.isVerified ? 1 : 0, b.id'
)

# 4. Guardar session_token en /register y /login
if "const sessionToken = generateSessionToken();" not in s:
    # En /register
    s = s.replace(
        'const myCode = generateReferralCode(cleanUser);',
        'const myCode = generateReferralCode(cleanUser);\n      const sessionToken = generateSessionToken();',
        1
    )
    s = s.replace(
        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Bronce I', 1, 0, 'user', ?)",
        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Bronce I', 1, 0, 'user', ?)"
    )
    # Actualizar session_token justo después del INSERT en /register
    s = s.replace(
        'return json({\n        ok: true, username: cleanUser, email: cleanEmail,',
        'await env.DB.prepare("UPDATE users SET session_token = ? WHERE email = ?").bind(sessionToken, cleanEmail).run();\n      return json({\n        ok: true, username: cleanUser, email: cleanEmail, sessionToken, isVerified: false,',
        1
    )

    # En /login
    s = s.replace(
        'const isMainAdmin = user.role === "admin";',
        'const loginToken = generateSessionToken();\n      await env.DB.prepare("UPDATE users SET session_token = ? WHERE id = ?").bind(loginToken, user.id).run();\n      const isMainAdmin = user.role === "admin";',
        1
    )
    s = s.replace(
        'ok: true, username: myUsername, email: user.email, name: user.name, role: user.role || "user",',
        'ok: true, username: myUsername, email: user.email, name: user.name, role: user.role || "user", sessionToken: loginToken, isVerified: Boolean(user.is_verified),',
        1
    )

# 5. Validar sessionToken (dispositivo único) y devolver isVerified en /sync-profile
if "sessionReplaced" not in s:
    s = s.replace(
        'const deviceId = (url.searchParams.get("deviceId") || "").trim();',
        'const deviceId = (url.searchParams.get("deviceId") || "").trim();\n      const clientToken = (url.searchParams.get("sessionToken") || "").trim();',
        1
    )
    s = s.replace(
        'const tempBlocked = Number(user.blocked_until_ms || 0) > Date.now();',
        'if (user.role !== "admin" && user.session_token && clientToken && user.session_token !== clientToken) {\n        return json({ ok: false, sessionReplaced: true, error: "Tu cuenta se abrió en otro dispositivo." }, 401);\n      }\n      const tempBlocked = Number(user.blocked_until_ms || 0) > Date.now();',
        1
    )
    s = s.replace(
        'isBlocked: Boolean(user.is_blocked),',
        'isVerified: Boolean(user.is_verified),\n        isBlocked: Boolean(user.is_blocked),',
        1
    )

# 6. Agregar endpoints /request-reset y /confirm-reset
if 'url.pathname === "/request-reset"' not in s:
    reset_eps = '''
    // Solicitar código OTP de recuperación de contraseña (válido 15 min)
    if (request.method === "POST" && url.pathname === "/request-reset") {
      const { identifier = "" } = await request.json();
      const key = identifier.trim();
      if (!key) return json({ error: "Ingresa tu ID de usuario o correo." }, 400);
      const user = await env.DB.prepare(
        "SELECT id, username, email FROM users WHERE LOWER(email) = ? OR UPPER(username) = ?"
      ).bind(key.toLowerCase(), key.toUpperCase()).first();
      if (!user) return json({ error: "No encontramos una cuenta con ese ID o correo." }, 404);

      const code = generateOtpCode();
      const exp = Date.now() + 15 * 60 * 1000;
      await env.DB.prepare("UPDATE users SET reset_code = ?, reset_expires_ms = ? WHERE id = ?").bind(code, exp, user.id).run();
      return json({
        ok: true,
        username: user.username || `DP-${String(user.id).padStart(4, "0")}`,
        message: "Código generado. Solicítalo por WhatsApp al soporte para verificar tu identidad."
      });
    }

    // Confirmar código OTP y cambiar contraseña
    if (request.method === "POST" && url.pathname === "/confirm-reset") {
      const { identifier = "", code = "", newPassword = "" } = await request.json();
      const key = identifier.trim();
      const cleanCode = code.trim();
      const passOk = newPassword && newPassword.length >= 8 && /[A-Z]/.test(newPassword) && /[0-9]/.test(newPassword);
      if (!key || cleanCode.length !== 6) return json({ error: "Ingresa tu ID/correo y el código de 6 dígitos." }, 400);
      if (!passOk) return json({ error: "Nueva contraseña: mínimo 8 caracteres, 1 mayúscula y 1 número." }, 400);

      const user = await env.DB.prepare(
        "SELECT * FROM users WHERE LOWER(email) = ? OR UPPER(username) = ?"
      ).bind(key.toLowerCase(), key.toUpperCase()).first();
      if (!user) return json({ error: "Cuenta no encontrada." }, 404);
      if (!user.reset_code || user.reset_code !== cleanCode || Number(user.reset_expires_ms || 0) < Date.now()) {
        return json({ error: "Código inválido o expirado. Solicita uno nuevo." }, 400);
      }

      const newHash = await hashPassword(newPassword);
      const newToken = generateSessionToken();
      await env.DB.prepare(
        "UPDATE users SET password_hash = ?, reset_code = '', reset_expires_ms = 0, session_token = ? WHERE id = ?"
      ).bind(newHash, newToken, user.id).run();
      return json({ ok: true, message: "Contraseña actualizada. Ya puedes iniciar sesión." });
    }
'''
    s = s.replace("    // Login por ID de Usuario O Correo", reset_eps + "\n    // Login por ID de Usuario O Correo", 1)

p.write_text(s, encoding="utf-8")
print("✅ worker.js actualizado con Fase 1 (Dispositivo único, Verificado y Recuperación OTP).")
