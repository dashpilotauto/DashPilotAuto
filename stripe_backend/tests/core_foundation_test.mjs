import assert from 'node:assert/strict';
import fs from 'node:fs';
import {DatabaseSync} from 'node:sqlite';
const source=fs.readFileSync(new URL('../worker.js',import.meta.url),'utf8');
const {default:worker}=await import('data:text/javascript;base64,'+Buffer.from(source.replace("./src/commercial213.mjs",new URL("../src/commercial213.mjs",import.meta.url).href)).toString('base64'));
const sql=new DatabaseSync(':memory:');
sql.exec(`CREATE TABLE users(id INTEGER PRIMARY KEY,session_token TEXT,is_blocked INTEGER DEFAULT 0,blocked_until_ms INTEGER DEFAULT 0,autoclick_accept INTEGER DEFAULT 0,autoclick_reject INTEGER DEFAULT 0,autoclick_nav INTEGER DEFAULT 0,autoclick_msg INTEGER DEFAULT 0);
INSERT INTO users(id,session_token) VALUES(1,'one'),(2,'two');
CREATE TABLE app_config(key TEXT PRIMARY KEY,value TEXT);`);
function statement(q) {
 let args=[];
 return {bind(...a){args=a;return this},async first(){return sql.prepare(q).get(...args)??null},
 async all(){return {results:sql.prepare(q).all(...args)}},
 async run(){return {meta:{changes:Number(sql.prepare(q).run(...args).changes)}}}};
}
const db={prepare:statement,async batch(stmts){
 sql.exec('BEGIN IMMEDIATE');
 try {const result=[];for(const st of stmts)result.push(await st.run());sql.exec('COMMIT');return result}
 catch(e){sql.exec('ROLLBACK');throw e}
}};
const event={eventId:'12345678-1111-4111-8111-123456789abc',accept:2,reject:3,nav:4,msg:5};
const send=async (body,token='one')=>worker.fetch(new Request('https://local.invalid/telemetry/operations',{
 method:'POST',headers:{'Content-Type':'application/json','Authorization':'Bearer '+token},body:JSON.stringify(body)
}),{DB:db},{waitUntil(){}});
const totals=id=>Object.values(sql.prepare('SELECT autoclick_accept,autoclick_reject,autoclick_nav,autoclick_msg FROM users WHERE id=?').get(id));
assert.equal((await send(event,'bad')).status,401);
assert.equal((await send({...event,accept:-1})).status,400);
assert.equal((await send(event)).status,200);
assert.deepEqual(totals(1),[2,3,4,5]);
assert.equal((await send(event)).status,200);
assert.deepEqual(totals(1),[2,3,4,5]);
assert.equal((await send({...event,accept:3})).status,409);
assert.equal((await send(event,'two')).status,200);
assert.deepEqual(totals(2),[2,3,4,5]);
sql.exec('UPDATE users SET is_blocked=1 WHERE id=2');
assert.equal((await send(event,'two')).status,401);
assert.equal((await send({...event,eventId:'12345678-1111-4111-8111-123456789abd'})).status,200);
assert.deepEqual(totals(1),[4,6,8,10]);
assert.equal(sql.prepare('SELECT COUNT(*) n FROM dp_operation_receipts').get().n,3);
console.log('OK: token, límites, reintento idempotente, conflicto, aislamiento de cuentas y bloqueo.');
