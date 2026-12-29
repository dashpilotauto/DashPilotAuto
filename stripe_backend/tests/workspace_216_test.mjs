import assert from 'node:assert/strict';
import fs from 'node:fs';
import {DatabaseSync} from 'node:sqlite';
import {totp215} from '../src/safety214.mjs';
const source=fs.readFileSync(new URL('../worker.js',import.meta.url),'utf8');
const {default:worker}=await import('data:text/javascript;base64,'+Buffer.from(source).toString('base64'));
const sql=new DatabaseSync(':memory:');
sql.exec("CREATE TABLE users(id INTEGER PRIMARY KEY,email TEXT,session_token TEXT,is_blocked INTEGER DEFAULT 0,blocked_until_ms INTEGER DEFAULT 0); CREATE TABLE dp_clan_members(user_id INTEGER,clan_id INTEGER,role TEXT); CREATE TABLE dp_clan_notice_212(clan_id INTEGER PRIMARY KEY,notice TEXT,updated_at_ms INTEGER);");
for(const file of ['0214_safety_foundation.sql','0215_governance.sql','0215r2_driver_pulse.sql','0216_workspace.sql']){const data=fs.readFileSync(new URL('../migrations/'+file,import.meta.url),'utf8');sql.exec(data);sql.exec(data);}
const notice=Date.now();
sql.exec("INSERT INTO users VALUES(1,'a@example.invalid','token1',0,0),(2,'b@example.invalid','token2',0,0); INSERT INTO dp_clan_members VALUES(1,10,'member'),(2,20,'member');");
sql.prepare("INSERT INTO dp_clan_notice_212 VALUES(10,'welcome',?)").run(notice);
const DB={prepare(query){let args=[];return {bind(...a){args=a;return this},async first(){return sql.prepare(query).get(...args)||null},async all(){return {results:sql.prepare(query).all(...args)}},async run(){const x=sql.prepare(query).run(...args);return {meta:{changes:Number(x.changes),last_row_id:Number(x.lastInsertRowid)}}}}}};
DB.batch=async list=>{sql.exec('BEGIN');try{const rows=[];for(const s of list)rows.push(await s.run());sql.exec('COMMIT');return rows;}catch(e){sql.exec('ROLLBACK');throw e;}};
const env={DB,ADMIN_KEY:'owner-test',ADMIN_FINANCE_KEY:'finance-test-xxxxxxxxxxxxxxxxx',ADMIN_OPERATIONS_KEY:'operations-test-xxxxxxxxxxxxx',ADMIN_SUPPORT_KEY:'support-test-xxxxxxxxxxxxxxxxx',ACCOUNT_TOTP_KEY:'a'.repeat(64)};
async function req(path,{token='',key='',body,method=body===undefined?'GET':'POST',cookie='',origin='https://test.invalid',otp='',ip='test'}={}){
 const r=await worker.fetch(new Request('https://test.invalid'+path,{method,headers:{Authorization:token?'Bearer '+token:'','x-admin-key':key,'Content-Type':'application/json','Cookie':cookie,'Origin':origin,'X-DP-Intent':'admin214','X-DP-OTP':otp,'CF-Connecting-IP':ip},body:body===undefined?undefined:JSON.stringify(body)}),env);
 return {status:r.status,headers:r.headers,data:r.headers.get('content-type').includes('application/json')?await r.json():await r.text()};
}


sql.exec("INSERT INTO users VALUES(3,'c@example.invalid','token3',0,0),(4,'d@example.invalid','token4',0,0); INSERT INTO dp_clan_members VALUES(3,10,'member'),(4,10,'member')");
for(const path of ['/user/journal-sync-216','/community/filters-216','/community/challenge-216','/user/fleet-216','/user/entitlements-216']){
 let r=await req(path);assert.equal(r.status,401);assert.equal(r.headers.get('X-DP-Route'),'216-protected');
 r=await req(path+'/',{token:'token1'});assert.equal(r.status,404);
}
const e={v:1,kdf:'PBKDF2-SHA256-310000',salt:'A'.repeat(22),iv:'A'.repeat(16),data:'A'.repeat(32)};
const journal='/user/journal-sync-216',save={action:'save',expectedRevision:null,confirm:true,envelope:e};
assert.equal((await req(journal,{token:'token1',body:{...save,envelope:{...e,data:'plain text'}}})).status,400);
let r=await req(journal,{token:'token1',body:save});assert.equal(r.status,200);const rev=r.data.revision;
assert.equal((await req(journal,{token:'token2'})).data.envelope,null);
assert.deepEqual((await req(journal,{token:'token1'})).data.envelope,e);
assert.equal((await req(journal,{token:'token1',body:save})).status,409);
assert.equal((await req(journal,{token:'token1',body:{action:'delete',expectedRevision:rev,confirm:true}})).status,200);
assert.equal((await req(journal,{token:'token1'})).data.envelope,null);
assert.equal((await req(journal,{token:'token1',body:{...save,expectedRevision:rev}})).status,409);
const filters='/community/filters-216',p={action:'publish',profile:'city',minPayCents:700,minMileCents:150,maxMiles:8,confirm:true};
assert.equal((await req(filters,{token:'token1',body:{...p,maxMiles:0}})).status,400);
assert.equal((await req(filters,{token:'token1',body:p})).status,200);
assert.equal((await req(filters,{token:'token1',body:p})).status,200);
r=await req(filters,{token:'token2'});assert.equal(r.data.rows.length,1);assert.equal(r.data.rows[0].user_id,undefined);assert.equal(r.data.own.length,0);
let own=(await req(filters,{token:'token1'})).data.own[0];
assert.equal((await req(filters,{token:'token2',body:{action:'archive',id:own.id,revision:own.revision,confirm:true}})).status,409);
const owner=await req('/admin/pro-214/login',{key:env.ADMIN_KEY,method:'POST'});
const finance=await req('/admin/pro-214/login',{key:env.ADMIN_FINANCE_KEY,method:'POST'});
const oc=owner.headers.get('set-cookie').split(';')[0],fc=finance.headers.get('set-cookie').split(';')[0];
assert.equal((await req('/admin/pro-214/workspace-216')).status,401);
assert.equal((await req('/admin/pro-214/workspace-216',{cookie:fc})).status,403);
assert.equal((await req('/admin/pro-214/workspace-216',{cookie:oc})).data.counts.presets,1);
const review={id:own.id,revision:own.revision,next:'hidden',confirm:true};
assert.equal((await req('/admin/pro-214/filter-review-216',{cookie:oc,body:review,origin:'https://evil.invalid'})).status,403);
assert.equal((await req('/admin/pro-214/filter-review-216',{cookie:fc,body:review})).status,403);
assert.equal((await req('/admin/pro-214/filter-review-216',{cookie:oc,body:review})).status,200);
assert.equal((await req(filters,{token:'token2'})).data.rows.length,0);
assert.equal((await req(filters,{token:'token1',body:p})).status,409);
assert.equal((await req('/admin/pro-214/filter-review-216',{cookie:oc,body:{...review,revision:own.revision+1,next:'active'}})).status,200);
assert.equal(sql.prepare("SELECT COUNT(*) n FROM dp_governance_audit_215 WHERE action='filter-review-216'").get().n,2);
const challenge='/community/challenge-216',answer={answer:'verify_before_action',confirm:true};
assert.equal((await req(challenge,{token:'token1',body:{...answer,answer:'guess'}})).status,400);
for(const token of ['token1','token3','token4','token1'])assert.equal((await req(challenge,{token,body:answer})).status,200);
assert.equal((await req(challenge,{token:'token1'})).data.clanCompleted,3);
assert.equal((await req(challenge,{token:'token2'})).data.clanCompleted,null);
const fleet='/user/fleet-216',vehicle={action:'save',slot:1,type:'car',odometer:1000,maintenanceAt:2000,confirm:true};
assert.equal((await req(fleet,{token:'token1',body:vehicle})).data.vehicles.length,1);
assert.equal((await req(fleet,{token:'token2'})).data.vehicles.length,0);
assert.equal((await req(fleet,{token:'token2',body:{action:'delete',slot:1,confirm:true}})).status,200);
assert.equal((await req(fleet,{token:'token1'})).data.vehicles.length,1);
assert.equal((await req('/user/entitlements-216',{token:'token1'})).data.monetaryOperations,false);
sql.close();
console.log('OK 216: rutas protegidas, cifrado opaco y CAS, aislamiento, perfiles moderados, auditoría, reto idempotente, inventario y derechos sin operaciones monetarias.');
