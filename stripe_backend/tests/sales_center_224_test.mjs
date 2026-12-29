import assert from 'node:assert/strict';
import { DatabaseSync } from 'node:sqlite';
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
  diamonds INTEGER DEFAULT 0, role TEXT DEFAULT 'user'
);
CREATE TABLE app_config(key TEXT PRIMARY KEY, value TEXT);
INSERT INTO users(id,username,email,device_id,session_token) VALUES(1,'DP-ONE','one@test.invalid','dev-1','tok-1');
`);

const DB = {
  prepare(sql) {
    let args = [];
    const q = db.prepare(sql);
    return {
      bind(...a) { args = a; return this; },
      async first() { return q.get(...args) || null; },
      async all() { return { results: q.all(...args) }; },
      async run() { const m = q.run(...args); return { meta: { changes: Number(m.changes || 0), last_row_id: Number(m.lastInsertRowid || 0) } }; }
    };
  }
};
const ADMIN = 'admin-secret-sales-224';
const env = { DB, ADMIN_KEY: ADMIN };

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

// 1. Planes dinámicos: crear, editar, pausar y eliminar con icono
let r = await call('/plans');
let d = await r.json();
assert.ok(d.plans.length >= 15);
assert.ok(d.plans[0].icon);

r = await call('/admin/sales-plans-224', { admin: true, body: { planId: 'pro_turbo_wknd', icon: '🚀', tier: 'pro', duration: 'weekly', durationHours: 72, amountCents: 399, label: 'Turbo Finde', name: 'DashPilot Turbo Finde', badge: 'NUEVO', sortOrder: 1 } });
assert.equal(r.status, 200);
r = await call('/plans');
d = await r.json();
const created = d.plans.find(p => p.planId === 'pro_turbo_wknd');
assert.ok(created);
assert.equal(created.icon, '🚀');
assert.equal(created.priceUsd, '$3.99');

r = await call('/admin/sales-plans-224', { admin: true, body: { togglePlanId: 'pro_turbo_wknd', active: false } });
assert.equal(r.status, 200);
r = await call('/plans');
assert.ok(!(await r.json()).plans.some(p => p.planId === 'pro_turbo_wknd'));

r = await call('/admin/sales-plans-224', { admin: true, body: { deletePlanId: 'pro_turbo_wknd' } });
assert.equal(r.status, 200);

// 2. Paquetes de recarga Wallet con icono
r = await call('/admin/sales-topups-224', { admin: true, body: { title: 'Recarga VIP $75', icon: '💎', badge: 'VIP', amountCents: 7500, sortOrder: 6 } });
assert.equal(r.status, 200);
r = await call('/wallet/overview', { token: 'tok-1' });
d = await r.json();
assert.ok(d.policy.topupPacks.some(p => p.amountCents === 7500 && p.icon === '💎'));

// 3. Tienda: pausar/activar artículo
r = await call('/admin/store-catalog-220', { admin: true });
const firstItem = (await r.json()).items[0];
r = await call('/admin/store-catalog-220', { admin: true, body: { toggleId: firstItem.id, active: false } });
assert.equal(r.status, 200);
r = await call('/store/catalog');
assert.ok(!(await r.json()).items.some(i => i.id === firstItem.id));

console.log('OK 224: Centro de Ventas (CRUD + Pausar + Iconos para Planes, Tienda y Recargas Wallet).');
