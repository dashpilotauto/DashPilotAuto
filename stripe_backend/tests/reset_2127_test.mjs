import assert from 'node:assert/strict';
import fs from 'node:fs';
import {webcrypto} from 'node:crypto';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
const source=fs.readFileSync(new URL('../worker.js', import.meta.url),'utf8')
 .replace("./src/commercial213.mjs",new URL("../src/commercial213.mjs",import.meta.url).href);
const {default:worker}=await import('data:text/javascript;base64,'+Buffer.from(source).toString('base64'));
import {DatabaseSync} from 'node:sqlite';
const db=new DatabaseSync(':memory:');
db.exec("CREATE TABLE users(id INTEGER PRIMARY KEY,email TEXT,username TEXT,reset_code TEXT,reset_expires_ms INTEGER,password_hash TEXT,session_token TEXT); INSERT INTO users VALUES(1,'sample@example.invalid','DP-TEST','',0,'','old')");
const env={DB:{prepare(sql){let args=[];return {bind(...a){args=a;return this},async first(){return db.prepare(sql).get(...args)},async run(){return {meta:db.prepare(sql).run(...args)}}}}}};
const id='sample@example.invalid';
async function call(identifier,code){
 const res=await worker.fetch(new Request('https://example.invalid/'+(code===undefined?'request':'confirm')+'-reset',{method:'POST',body:JSON.stringify({identifier,code,newPassword:'SamplePass123'})}),env);
 return [res.status,await res.json()];
}
const state=()=>db.prepare('SELECT * FROM users').get();
const ok=await call(id);
assert.equal(ok[0],200);assert.equal(ok[1].ok,true);
assert.deepEqual(Object.keys(ok[1]).sort(),['message','ok']);
assert.deepEqual(await call('missing'),ok);
const first=state();assert.match(first.reset_code,/^[0-9]{6}$/);
await call('DP-TEST');assert.deepEqual(state(),first);
assert.equal((await call({}))[0],400);
assert.equal((await call(id,'abcdef'))[0],400);
assert.deepEqual(await call('missing','000000'),await call(id,'000000'));
db.exec('UPDATE users SET reset_expires_ms=1');
assert.equal((await call(id,first.reset_code))[0],400);
await call(id);const code=state().reset_code;
assert.ok(state().reset_expires_ms>Date.now());
assert.equal((await call(id,code))[0],200);
assert.equal(state().reset_code,'');assert.notEqual(state().session_token,'old');
assert.equal((await call(id,code))[0],400);
console.log('OK 2127 recuperación, respuestas, vencimiento, sesión y uso único');
