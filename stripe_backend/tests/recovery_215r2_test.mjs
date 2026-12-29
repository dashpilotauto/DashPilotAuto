import assert from 'node:assert/strict';
import fs from 'node:fs';
import {DatabaseSync} from 'node:sqlite';
import {totp215} from '../src/safety214.mjs';
const source=fs.readFileSync(new URL('../worker.js',import.meta.url),'utf8');
const {default:worker}=await import('data:text/javascript;base64,'+Buffer.from(source).toString('base64'));
const sql=new DatabaseSync(':memory:');
sql.exec("CREATE TABLE users(id INTEGER PRIMARY KEY,email TEXT,session_token TEXT,is_blocked INTEGER DEFAULT 0,blocked_until_ms INTEGER DEFAULT 0); CREATE TABLE dp_clan_members(user_id INTEGER,clan_id INTEGER,role TEXT); CREATE TABLE dp_clan_notice_212(clan_id INTEGER PRIMARY KEY,notice TEXT,updated_at_ms INTEGER);");
for(const file of ['0214_safety_foundation.sql','0215_governance.sql','0215r2_driver_pulse.sql']){const data=fs.readFileSync(new URL('../migrations/'+file,import.meta.url),'utf8');sql.exec(data);sql.exec(data);}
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

sql.exec("INSERT INTO users VALUES(3,'c@example.invalid','token3',0,0),(4,'d@example.invalid','token4',0,0)");
for(const path of ['/community/moderation-215','/user/moderation-215','/community/pulse-215r2','/user/moderation-215/']){
 const r=await req(path);assert.equal(r.status,401);assert.equal(r.headers.get('X-DP-Route'),'215r2-protected');assert.ok(r.data.error);
}
assert.equal((await req('/user/moderation-215',{token:'invalid'})).status,401);
assert.equal((await req('/user/moderation-215',{token:'token1'})).status,200);
assert.equal((await req('/user/moderation-215/',{token:'token1'})).status,404);
const path='/community/pulse-215r2',body={area:'Dallas–Fort Worth',platform:'DoorDash',level:'high',confirm:true};
assert.equal((await req(path,{token:'token1',body:{...body,confirm:false}})).status,400);
for(let i=1;i<=3;i++){
 const r=await req(path,{token:'token'+i,body});assert.equal(r.status,200,JSON.stringify(r.data));
 assert.equal(r.data.rows.length,i===3?1:0);
}
let r=await req(path,{token:'token1',body});assert.equal(r.data.rows[0].reports,3);assert.equal(r.data.rows[0].signal,'high');assert.equal(r.data.rows[0].user_id,undefined);
r=await req(path,{token:'token4',body:{...body,area:'Houston'}});assert.equal(r.data.rows.length,1);
sql.exec('UPDATE users SET is_blocked=1 WHERE id=2');
r=await req(path,{token:'token1'});assert.equal(r.data.rows.length,0);
assert.equal((await req('/admin/pro-214/audit-page')).status,401);
const owner=await req('/admin/pro-214/login',{key:env.ADMIN_KEY,method:'POST'});
const support=await req('/admin/pro-214/login',{key:env.ADMIN_SUPPORT_KEY,method:'POST'});
assert.equal(owner.status,200);assert.equal(support.status,200);
const oc=owner.headers.get('set-cookie').split(';')[0],sc=support.headers.get('set-cookie').split(';')[0];
assert.equal((await req('/admin/pro-214/audit-page',{cookie:sc})).status,403);
for(let i=0;i<55;i++)sql.prepare("INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) VALUES(?,?,?,?,?,?,?,?)").run('synthetic-'+i,'owner','test','target','before','after','test',i);
const page=await req('/admin/pro-214/audit-page',{cookie:oc});assert.equal(page.status,200);assert.equal(page.data.rows.length,50);
const previous=await req('/admin/pro-214/audit-page?before='+page.data.next,{cookie:oc});assert.equal(previous.data.rows.length,5);assert.equal(previous.data.next,null);
assert.equal((await req('/admin/pro-214/audit-page?before=bad',{cookie:oc})).status,400);
sql.close();
console.log('OK 215R2: proteccion rutas y marcas, alias, sesión, agregación mínima, deduplicación, exclusión de bloqueados y auditoría protegida.');
