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
  role TEXT DEFAULT 'user'
);
CREATE TABLE app_config(key TEXT PRIMARY KEY, value TEXT);
CREATE TABLE payments(id INTEGER PRIMARY KEY AUTOINCREMENT, user_email TEXT, device_id TEXT, plan_id TEXT, tier TEXT, amount_cents INTEGER, duration_hours INTEGER, stripe_session_id TEXT UNIQUE, created_at_ms INTEGER);
CREATE TABLE coupons(id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT UNIQUE, discount_percent INTEGER, reward_type TEXT, reward_value REAL, time_unit TEXT, reward_tier TEXT, max_uses INTEGER, used_count INTEGER, expires_at_ms INTEGER, active INTEGER, created_at_ms INTEGER);
CREATE TABLE announcements(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, message TEXT, target TEXT, action_url TEXT, style TEXT, expires_at_ms INTEGER DEFAULT 0, starts_at_ms INTEGER DEFAULT 0, active INTEGER DEFAULT 1, created_at_ms INTEGER);
CREATE TABLE dp_metrics_hour_214(hour INTEGER, route TEXT, status_group INTEGER, samples INTEGER, total_ms INTEGER, max_ms INTEGER, PRIMARY KEY(hour, route, status_group));
CREATE TABLE dp_webhook_dlq_214(event_hash TEXT PRIMARY KEY, event_type TEXT, status INTEGER, attempts INTEGER, first_at_ms INTEGER, last_at_ms INTEGER, resolved_at_ms INTEGER);
CREATE TABLE dp_incidents_215(id INTEGER PRIMARY KEY AUTOINCREMENT, creation_ref TEXT, service TEXT, state TEXT, reason TEXT, created_at_ms INTEGER, updated_at_ms INTEGER, revision INTEGER DEFAULT 0);
CREATE TABLE dp_moderation_215(id INTEGER PRIMARY KEY AUTOINCREMENT, reporter_id INTEGER, clan_id INTEGER, notice_at_ms INTEGER, reason TEXT, state TEXT, created_at_ms INTEGER, revision INTEGER DEFAULT 0);
INSERT INTO users(id,username,email,device_id,session_token,tier,expires_at_ms,xp_points,accepted_orders,total_earnings) VALUES
  (1,'DP-LIDER','lider@test.invalid','dev-1','tok-1','pro',${Date.now() + 86400000},500,10,220),
  (2,'DP-MEM','mem@test.invalid','dev-2','tok-2','none',0,250,4,90),
  (3,'DP-RIVAL','rival@test.invalid','dev-3','tok-3','pro',${Date.now() + 86400000},400,8,180);
INSERT INTO dp_webhook_dlq_214 VALUES('hash_abc123','checkout.session.completed',503,2,1000,2000,NULL);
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
const kvMap = new Map();
const KV = {
  async get(k, opt) { const v = kvMap.get(k); return v ? (opt?.type === 'json' ? JSON.parse(v) : v) : null; },
  async put(k, v) { kvMap.set(k, String(v)); }
};
const ADMIN = 'super-secret-admin-key-218';
const WHSEC = 'whsec_test_218_secret_key';
const env = { DB, LICENSES_KV: KV, ADMIN_KEY: ADMIN, STRIPE_WEBHOOK_SECRET: WHSEC };

const call = (path, { method = 'GET', token = '', admin = false, body = null } = {}) =>
  worker.fetch(new Request('https://test.invalid' + path, {
    method: body ? 'POST' : method,
    headers: {
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...(admin ? { 'x-admin-key': ADMIN } : {}),
      ...(body ? { 'Content-Type': 'application/json' } : {})
    },
    body: body ? JSON.stringify(body) : undefined
  }), env);

// 1. Inspector D1 <-> KV + Repair 1 click + Ops Center DLQ resolve
let r = await call('/admin/ops-kv-inspect-218', { admin: true });
assert.equal(r.status, 200);
let d = await r.json();
assert.ok(d.items.some(x => x.id === 1 && x.mismatch === true));

r = await call('/admin/ops-kv-repair-218', { admin: true, body: { userId: 1 } });
assert.equal(r.status, 200);
r = await call('/admin/ops-kv-inspect-218?q=lider@test.invalid', { admin: true });
d = await r.json();
assert.equal(d.items[0].mismatch, false);

r = await call('/admin/ops-center-218', { admin: true });
assert.equal(r.status, 200);
assert.equal((await r.json()).dlq.length, 1);
r = await call('/admin/ops-dlq-resolve-218', { admin: true, body: { eventHash: 'hash_abc123' } });
assert.equal(r.status, 200);
r = await call('/admin/ops-center-218', { admin: true });
assert.equal((await r.json()).dlq.length, 0);

// 2. Clanes: Chat + Fijar solo lider + Duelo 1v1
r = await call('/clans/create', { token: 'tok-1', body: { name: 'Halcones DFW', tag: 'HLC' } });
assert.equal(r.status, 200);
const inv = (await r.json()).inviteCode;
r = await call('/clans/join', { token: 'tok-2', body: { inviteCode: inv } });
assert.equal(r.status, 200);
r = await call('/clans/create', { token: 'tok-3', body: { name: 'Lobos TX', tag: 'LBS' } });
assert.equal(r.status, 200);

r = await call('/clans/messages', { token: 'tok-2', body: { message: 'Hola equipo, vamos con todo!' } });
assert.equal(r.status, 200);
const msgId = (await r.json()).id;
r = await call('/clans/messages/moderate', { token: 'tok-2', body: { messageId: msgId, action: 'pin' } });
assert.equal(r.status, 403);
r = await call('/clans/messages/moderate', { token: 'tok-1', body: { messageId: msgId, action: 'pin' } });
assert.equal(r.status, 200);
r = await call('/clans/messages', { token: 'tok-1' });
d = await r.json();
assert.equal(d.messages[0].isPinned, true);

r = await call('/admin/clan-duels-218', { admin: true, body: { autoMatch: true } });
assert.equal(r.status, 200);
assert.equal((await r.json()).created, 1);
db.prepare('UPDATE users SET total_earnings = total_earnings + 55 WHERE id = 1').run();
r = await call('/clans/overview', { token: 'tok-1' });
d = await r.json();
assert.ok(d.activeDuel);
assert.equal(d.activeDuel.clanA.score, 55);

// 3. DashPass 25 niveles + idempotencia + bloqueo PRO en usuario FREE
r = await call('/dashpass/overview', { token: 'tok-1' });
d = await r.json();
assert.equal(d.levels.length, 25);
assert.equal(d.proUnlocked, true);
r = await call('/dashpass/claim', { token: 'tok-1', body: { level: 1, track: 'free' } });
assert.equal(r.status, 200);
r = await call('/dashpass/claim', { token: 'tok-1', body: { level: 1, track: 'free' } });
assert.equal(r.status, 409);
r = await call('/dashpass/claim', { token: 'tok-2', body: { level: 1, track: 'pro' } });
assert.equal(r.status, 403);

// 4. Flash Events + Abandoned Checkout Webhook
r = await call('/admin/flash-events-218', { admin: true, body: { title: 'Happy Hour Nocturno', badge: 'VIP', discountPercent: 25, xpMultiplier: 2, diamondsBonus: 30, durationHours: 6 } });
assert.equal(r.status, 200);
r = await call('/app-config');
d = await r.json();
assert.equal(d.activeFlashEvent.discountPercent, 25);

const expEv = { type: 'checkout.session.expired', livemode: true, data: { object: { id: 'cs_exp_218', amount_total: 449, metadata: { email: 'lider@test.invalid', deviceId: 'dev-1', planId: 'pro_monthly' } } } };
const raw = JSON.stringify(expEv), ts = Math.floor(Date.now() / 1000);
const sig = createHmac('sha256', WHSEC).update(ts + '.' + raw).digest('hex');
r = await worker.fetch(new Request('https://test.invalid/stripe-webhook', { method: 'POST', body: raw, headers: { 'Stripe-Signature': `t=${ts},v1=${sig}` } }), env);
assert.equal(r.status, 200);
r = await call('/billing/abandoned-offer', { token: 'tok-1' });
d = await r.json();
assert.equal(d.offer.planId, 'pro_monthly');

console.log('OK 218: Cmd+K/Ops/D1-KV, Clan Chat/Duelos 1v1, DashPass 25L, Flash Events y Carritos Abandonados.');
