import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
import { createHmac } from 'node:crypto';
import fs from 'node:fs';

const source = fs.readFileSync(new URL('../worker.js', import.meta.url), 'utf8');
const { default: worker } = await import(
  'data:text/javascript;base64,' + Buffer.from(source).toString('base64')
);

const db = new DatabaseSync(':memory:');
db.exec(`
CREATE TABLE users(
  id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT, email TEXT UNIQUE, device_id TEXT DEFAULT '',
  session_token TEXT DEFAULT '', tier TEXT DEFAULT 'none', expires_at_ms INTEGER DEFAULT 0,
  trial_used INTEGER DEFAULT 0, is_blocked INTEGER DEFAULT 0, blocked_until_ms INTEGER DEFAULT 0,
  total_earnings REAL DEFAULT 0, accepted_orders INTEGER DEFAULT 0, xp_points INTEGER DEFAULT 0,
  user_level INTEGER DEFAULT 1, diamonds INTEGER DEFAULT 0, rank_tier TEXT DEFAULT 'Bronce',
  role TEXT DEFAULT 'user', name TEXT DEFAULT '', is_verified INTEGER DEFAULT 0
);
CREATE TABLE app_config(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE announcements(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, message TEXT, target TEXT, action_url TEXT, style TEXT, expires_at_ms INTEGER DEFAULT 0, starts_at_ms INTEGER DEFAULT 0, active INTEGER DEFAULT 1, created_at_ms INTEGER);
INSERT INTO users(id,username,email,device_id,session_token,tier,expires_at_ms,xp_points,accepted_orders,diamonds) VALUES
  (1,'DP-GOLD','gold@test.invalid','dev-1','tok-1','none',0,500,10,200),
  (2,'DP-ALLY','ally@test.invalid','dev-2','tok-2','none',0,100,2,0);
`);

const DB = {
  prepare(sql) {
    let args = [];
    const q = db.prepare(sql);
    return {
      bind(...a) { args = a; return this; },
      async first() { return q.get(...args) || null; },
      async all() { return { results: q.all(...args) }; },
      async run() { const m = q.run(...args); return { meta: { changes: Number(m.changes || 0), last_row_id: Number(m.lastInsertRowid || 0) } }; },
      execute() { return q.run(...args); }
    };
  },
  async batch(stmts) {
    db.exec('BEGIN');
    try { const r = stmts.map(s => s.execute()); db.exec('COMMIT'); return r; }
    catch (e) { db.exec('ROLLBACK'); throw e; }
  }
};
const kv = new Map();
const KV = {
  async get(k, opt) { const v = kv.get(k); return v ? (opt?.type === 'json' ? JSON.parse(v) : v) : null; },
  async put(k, v) { kv.set(k, String(v)); }
};
const ADMIN = 'admin-secret-220-key';
const WHSEC = 'whsec_test_wallet_220_secret';
const env = { DB, LICENSES_KV: KV, ADMIN_KEY: ADMIN, STRIPE_WEBHOOK_SECRET: WHSEC };

const call = (path, { token = '', admin = false, body = null } = {}) =>
  worker.fetch(new Request('https://test.invalid' + path, {
    method: body ? 'POST' : 'GET',
    headers: {
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...(admin ? { 'x-admin-key': ADMIN } : {}),
      ...(body ? { 'Content-Type': 'application/json' } : {})
    },
    body: body ? JSON.stringify(body) : undefined
  }), env);

// 1. Recarga Wallet via Stripe Webhook (idempotente + bonos)
const topEv = { type: 'checkout.session.completed', livemode: true, data: { object: { id: 'cs_topup_220', currency: 'usd', payment_status: 'paid', amount_total: 2500, metadata: { kind: 'wallet_topup', userId: '1', email: 'gold@test.invalid', expectedAmountCents: '2500' } } } };
const raw = JSON.stringify(topEv), ts = Math.floor(Date.now() / 1000);
const sig = createHmac('sha256', WHSEC).update(ts + '.' + raw).digest('hex');
let r = await worker.fetch(new Request('https://test.invalid/stripe-webhook', { method: 'POST', body: raw, headers: { 'Stripe-Signature': `t=${ts},v1=${sig}` } }), env);
assert.equal(r.status, 200);
// Repetir mismo webhook -> idempotente, no duplica saldo
r = await worker.fetch(new Request('https://test.invalid/stripe-webhook', { method: 'POST', body: raw, headers: { 'Stripe-Signature': `t=${ts},v1=${sig}` } }), env);
assert.equal((await r.json()).duplicate, true);

r = await call('/wallet/overview', { token: 'tok-1' });
let d = await r.json();
assert.equal(d.account.usdCents, 2500);
assert.equal(d.account.promoCents, 250);
assert.equal(d.account.dpTokens, 250);

// 2. Comprar DashPass PRO desde Wallet -> desbloquea ruta PRO en /dashpass/overview
r = await call('/wallet/buy', { token: 'tok-1', body: { itemKey: 'dashpass_pro', payWith: 'usd' } });
assert.equal(r.status, 200);
r = await call('/dashpass/overview', { token: 'tok-1' });
d = await r.json();
assert.equal(d.proUnlocked, true);

// 3. Comprar Pase 12h PRO -> guardar en Bóveda -> activar pase -> sincroniza KV y D1
r = await call('/wallet/buy', { token: 'tok-1', body: { itemKey: 'pass_12h_pro', payWith: 'tokens' } });
assert.equal(r.status, 200);
r = await call('/wallet/overview', { token: 'tok-1' });
const passId = (await r.json()).passes[0].id;
r = await call('/wallet/activate-pass', { token: 'tok-1', body: { passId } });
assert.equal(r.status, 200);
assert.equal(kv.get('dev:dev-1') ? JSON.parse(kv.get('dev:dev-1')).tier : '', 'pro');

// 4. PIN de Wallet + Transferencia P2P de DP Tokens (USD P2P bloqueado por default hasta activar en admin)
r = await call('/wallet/set-pin', { token: 'tok-1', body: { pin: '2580' } });
assert.equal(r.status, 200);
r = await call('/wallet/transfer', { token: 'tok-1', body: { toUsername: 'DP-ALLY', asset: 'usd_cents', amount: 500, pin: '2580' } });
assert.equal(r.status, 403);
r = await call('/wallet/transfer', { token: 'tok-1', body: { toUsername: 'DP-ALLY', asset: 'dp_tokens', amount: 50, pin: '0000' } });
assert.equal(r.status, 401);
r = await call('/wallet/transfer', { token: 'tok-1', body: { toUsername: 'DP-ALLY', asset: 'dp_tokens', amount: 50, pin: '2580', note: 'Buen turno' } });
assert.equal(r.status, 200);
r = await call('/wallet/overview', { token: 'tok-2' });
assert.equal((await r.json()).account.dpTokens, 50);

// 5. Admin Gift Drop + Canje único + Admin UX Config en /app-config
r = await call('/admin/gift-drop-220', { admin: true, body: { code: 'VIP-DROP', title: 'Lluvia Viernes', rewardType: 'pass_hours', rewardValue: 6, maxClaims: 5, days: 7 } });
assert.equal(r.status, 200);
r = await call('/wallet/redeem-gift', { token: 'tok-2', body: { code: 'VIP-DROP' } });
assert.equal(r.status, 200);
r = await call('/wallet/redeem-gift', { token: 'tok-2', body: { code: 'VIP-DROP' } });
assert.equal(r.status, 409);

r = await call('/admin/ux-config-220', { admin: true, body: { enabled: true, tourVersion: 2, welcomeTitleEs: 'Bienvenido PRO', welcomeTitleEn: 'Welcome PRO' } });
assert.equal(r.status, 200);
r = await call('/app-config');
d = await r.json();
assert.equal(d.onboardingUx.tourVersion, 2);
assert.equal(d.walletPolicy.p2pTokensEnabled, true);

console.log('OK 220: Admin PRO v4, Wallet TopUp Stripe idempotente, DashPass PRO, Bóveda Pases, P2P con PIN, Gift Drops y UX Config.');
