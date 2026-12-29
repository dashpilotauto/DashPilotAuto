import assert from 'node:assert/strict';
import fs from 'node:fs';
import vm from 'node:vm';
import {webcrypto} from 'node:crypto';
if(!globalThis.crypto) globalThis.crypto=webcrypto;
const source=fs.readFileSync(new URL('../worker.js',import.meta.url),'utf8');
const {default:worker,base32Bytes,totpCode}=await import('data:text/javascript;base64,'+Buffer.from(source.replace("./src/commercial213.mjs",new URL("../src/commercial213.mjs",import.meta.url).href)).toString('base64'));
const secret=new TextEncoder().encode('12345678901234567890');
assert.equal(base32Bytes(secret),'GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ');
assert.equal(await totpCode(secret,1),'287082'); // RFC 6238 example truncated to 6 digits
const owner='owner-test-key';const support='support-test-key-24-characters';const finance='finance-test-key-24-characters';const operations='operations-test-key-24-characters';
const pw='TestPassword123';
const password_hash=Buffer.from(await crypto.subtle.digest('SHA-256',new TextEncoder().encode('dp_salt_v1::'+pw))).toString('hex');
const user={id:7,email:'owner@example.invalid',username:'TEST',password_hash,session_token:'session-1',role:'user',tier:'pro',expires_at_ms:Date.now()+86400000,device_id:'sample-device',referral_code:'ref',is_blocked:0};
let factor=null, config={maintenance_mode:'0',minimum_version_code:'0'}, writes=[];
const db={prepare(sql){let a=[];return {bind(...args){a=args;return this},async first(){
 if(sql.includes('SELECT session_token'))return a[0]===user.email?user:null;
 if(sql.includes('FROM dp_totp'))return factor && (!sql.includes('active=1')||factor.active===1)?{...factor}:null;
 if(sql.includes('FROM users'))return a[0]===user.email||a[1]===user.username?{...user}:null;
 if(sql.includes('SELECT 1'))return {ok:1};
 if(sql.includes('updated_at_ms FROM user_settings_backups'))return {updated_at_ms:123};
 return null;
},async all(){
 if(sql.includes('FROM app_config'))return {results:Object.entries(config).map(([key,value])=>({key,value}))};
 return {results:[]};
},async run(){
 writes.push(sql);
 if(sql.startsWith('INSERT INTO dp_totp(')){if(factor?.active===1)return {meta:{changes:0}}; factor={user_id:a[0],sealed:a[1],pending_until:a[2],active:0,last_step:-1,recovery_hash:'',attempt_window:0,attempts:0};}
 if(sql.startsWith('UPDATE dp_totp SET attempts=')){if(!factor||factor.attempt_window>a[4]&&factor.attempts>=5)return {meta:{changes:0}}; if(factor.attempt_window<=a[0]){factor.attempt_window=a[2];factor.attempts=1}else factor.attempts++;}
 if(sql.startsWith('UPDATE dp_totp SET last_step=')){if(!factor||factor.active!==a[2]||factor.sealed!==a[3]||factor.last_step>=a[4])return {meta:{changes:0}};factor.last_step=a[0];factor.attempts=0;}
 if(sql.startsWith('UPDATE dp_totp SET active=1')){if(!factor||factor.active!==0||factor.sealed!==a[2])return {meta:{changes:0}};factor.active=1;factor.recovery_hash=a[0];}
 if(sql.startsWith('DELETE FROM dp_totp')){if(!factor)return {meta:{changes:0}};factor=null;}
 if(sql.startsWith("UPDATE users SET session_token=''")){if(a[0]!==user.id || (a.length>1 && a[1]!==user.session_token))return {meta:{changes:0}};user.session_token='';}
 if(sql.startsWith('UPDATE users SET session_token = ?')){user.session_token=a[0];if(a.length===6){user.password_hash=a[1];user.device_id=a[2];}}
 return {meta:{changes:1}};
}}}};
const env={ADMIN_KEY:owner,ADMIN_SUPPORT_KEY:support,ADMIN_FINANCE_KEY:finance,ADMIN_OPERATIONS_KEY:operations,ACCOUNT_TOTP_KEY:'a'.repeat(64),DB:db,LICENSES_KV:{async get(){return {}},async put(){}}};
async function req(path,{key='',token='',body}={}){
 return worker.fetch(new Request('https://test.invalid'+path,{method:body===undefined?'GET':'POST',headers:{'x-admin-key':key,Authorization:'Bearer '+token,'Content-Type':'application/json'},body:body===undefined?undefined:JSON.stringify(body)}),env);
}
const ej=encodeURIComponent(user.email);
assert.equal((await req('/user/account-pro?email='+ej)).status,401);
assert.equal((await req('/user/account-pro?email='+encodeURIComponent('victim@example.invalid'),{token:user.session_token})).status,401);
let r=await req('/user/account-pro?email='+ej,{token:user.session_token});assert.equal(r.status,200);assert.equal((await r.json()).device.id,'e-device');
assert.equal((await req('/admin/dashboard',{key:support})).status,403);
assert.equal((await req('/admin/tickets',{key:support})).status,200);
assert.equal((await req('/admin/finance-summary',{key:finance})).status,200);
assert.equal((await req('/admin/revoke-session',{key:finance,body:{userId:7,confirm:true}})).status,403);
assert.equal((await req('/admin/health-pro',{key:operations})).status,200);
assert.equal((await req('/admin/access',{key:support})).status,200);
assert.equal((await req('/support/my-tickets?email='+ej)).status,401);
assert.equal((await req('/support/my-tickets?email='+ej,{token:user.session_token})).status,200);
const factorAction=(action,code='',password=pw)=>req('/user/totp',{token:user.session_token,body:{email:user.email,action,password,code}});
assert.equal((await factorAction('start','','incorrect')).status,401);
r=await factorAction('start');assert.equal(r.status,200);
const result=await r.json();assert.match(result.secret,/^[A-Z2-7]{32}$/);assert.ok(!factor.sealed.includes(result.secret));
const decode32=s=>{let v=0,bits=0,bytes=[];for(const c of s){v=(v<<5)|'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'.indexOf(c);bits+=5;if(bits>=8){bytes.push((v>>>(bits-8))&255);bits-=8}}return new Uint8Array(bytes)};
const key=decode32(result.secret);const step=Math.floor(Date.now()/30000);
r=await factorAction('confirm',await totpCode(key,step));assert.equal(r.status,200);
const recovery=(await r.json()).recoveryCode;assert.match(recovery,/^[A-F0-9]{32}$/);assert.equal(factor.active,1);assert.notEqual(factor.recovery_hash,recovery);
const login=code=>req('/login',{body:{identifier:user.email,password:pw,deviceId:user.device_id,versionCode:32603,secondFactor:code}});
assert.equal((await login('')).status,401);
assert.equal((await login(await totpCode(key,step))).status,401); // cannot replay activation
r=await login(recovery);assert.equal(r.status,200);assert.equal(factor,null);assert.notEqual(user.session_token,'session-1');
assert.equal((await req('/user/revoke-session',{token:'session-1',body:{email:user.email}})).status,401);
r=await req('/user/revoke-session',{token:user.session_token,body:{email:user.email}});assert.equal(r.status,200);assert.equal(user.session_token,'');
config.maintenance_mode='1';assert.equal((await login('')).status,503);
config.maintenance_mode='0';config.minimum_version_code='32604';assert.equal((await login('')).status,426);
const staff=await req('/admin/staff');assert.equal(staff.status,200);new vm.Script((await staff.text()).match(/<script>([\s\S]*?)<\/script>/)[1]);
console.log('OK: roles aislados, cuenta, tickets, revocación, mantenimiento, versión mínima, TOTP, recuperación, replay y portal.');
