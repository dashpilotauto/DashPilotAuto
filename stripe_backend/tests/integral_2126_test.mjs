import assert from 'node:assert/strict';
import fs from 'node:fs';
import {webcrypto} from 'node:crypto';
if(!globalThis.crypto)globalThis.crypto=webcrypto;
const source=fs.readFileSync(new URL('../worker.js', import.meta.url),'utf8')
 .replace("./src/commercial213.mjs",new URL("../src/commercial213.mjs",import.meta.url).href);
const {default:worker}=await import('data:text/javascript;base64,'+Buffer.from(source).toString('base64'));
const key='synthetic-test-only-owner';
const db={prepare(sql){return{bind(){return this},async first(){return sql.includes('SELECT reset_code')?
 {reset_code:'987654',reset_expires_ms:Date.now()+60000}:null},
 async run(){return {success:true,meta:{changes:1}}}}}};
const req=(env,auth=key,verified=true)=>worker.fetch(new Request('https://example.invalid/admin/reveal-reset-code',{
 method:'POST',headers:{'x-admin-key':auth,'Content-Type':'application/json'},
 body:JSON.stringify({userId:1,identityVerified:verified})}),{ADMIN_KEY:key,DB:db,...env});
assert.equal((await req({},'wrong')).status,401);
assert.equal((await req({},key,false)).status,400);
const r=await req({});assert.equal(r.status,200);assert.equal((await r.json()).code,'987654');
const need=await req({ADMIN_TOTP_OWNER_215:'JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP'});
assert.equal(need.status,403);
assert.ok(!('code' in await need.json()));
console.log('OK 2126: autorización, confirmación, consulta individual y bloqueo sin TOTP configurado en la solicitud.');
