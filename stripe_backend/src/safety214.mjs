// Schema 0214 must be applied before activating these routes. No new monetary operation is enabled.
const RATE_214=16;
const ROLES_214={owner:['security','privacy','metrics','wallet'],support:['privacy'],finance:['wallet'],operations:['metrics']};
const KEYS_214={owner:'ADMIN_KEY',support:'ADMIN_SUPPORT_KEY',finance:'ADMIN_FINANCE_KEY',operations:'ADMIN_OPERATIONS_KEY'};
const hash214=async v=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(v))),x=>x.toString(16).padStart(2,'0')).join('');
const random214=()=>Array.from(crypto.getRandomValues(new Uint8Array(32)),x=>x.toString(16).padStart(2,'0')).join('');
const rows214=async statement=>(await statement.all()).results||[];
const cookie214=(value,age)=>'dp_admin214='+value+'; Path=/admin/pro-214; Max-Age='+age+'; HttpOnly; Secure; SameSite=Strict';
async function fingerprint214(env,key){
 const secret=String(env.ACCOUNT_TOTP_KEY||'');
 if(secret.length<32)throw new Error('admin session secret missing');
 const k=await crypto.subtle.importKey('raw',new TextEncoder().encode(secret),{name:'HMAC',hash:'SHA-256'},false,['sign']);
 return Array.from(new Uint8Array(await crypto.subtle.sign('HMAC',k,new TextEncoder().encode('admin214:'+key))),x=>x.toString(16).padStart(2,'0')).join('');
}
const clean214=(n)=>Number.isSafeInteger(Number(n))&&Number(n)>=0?Number(n):0;
function json214(data,status=200,extra={}){return new Response(JSON.stringify(data),{status,headers:{'Content-Type':'application/json','Cache-Control':'no-store','X-Content-Type-Options':'nosniff',...extra}});}
function sameOrigin214(req){return req.headers.get('Origin')===new URL(req.url).origin&&req.headers.get('X-DP-Intent')==='admin214';}
async function adminSession214(req,env){
 const v=(req.headers.get('Cookie')||'').split(';').map(x=>x.trim()).find(x=>x.startsWith('dp_admin214='))?.slice(12)||'';
 if(!/^[a-f0-9]{64}$/.test(v))return null;
 const h=await hash214(v);
 const row=await env.DB.prepare('SELECT role,key_fingerprint FROM dp_admin_session_214 WHERE token_hash=? AND expires_at_ms>?').bind(h,Date.now()).first();
 if(!row||!Object.hasOwn(ROLES_214,row.role))return null;
 const key=String(env[KEYS_214[row.role]]||'').trim();
 if(!key||row.key_fingerprint!==await fingerprint214(env,key))return null;
 return {role:row.role,hash:h};
}
async function audit214(db,role,action,target,before,after){
 await db.prepare('INSERT INTO dp_admin_audit_214(actor_role,action,target,before_state,after_state,created_at_ms) VALUES(?,?,?,?,?,?)').bind(role,action,target,before,after,Date.now()).run();
}
function adminHtml214(req){
 const nonce=random214();
 const environment=new URL(req.url).hostname==='dashpilot-billing.ofrankandrade.workers.dev'?'PRODUCCIÓN':'ENTORNO NO CONFIRMADO';
 const html='<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DashPilot | Seguridad e infraestructura</title><style nonce="'+nonce+'">body{background:#101216;color:#eaecef;font:15px system-ui;margin:0}main{max-width:900px;margin:auto;padding:24px}header{border-bottom:1px solid #333;padding-bottom:18px}h1{font-size:28px;margin:10px 0}p{color:#b3b8c5}section{background:#1c2027;border:1px solid #373b44;border-radius:16px;margin:16px 0;padding:20px}button,input{font:inherit;border-radius:10px;padding:12px;margin:4px}button{background:#c62636;color:white;border:0;cursor:pointer}button:disabled{opacity:.5}input{background:#101216;color:white;border:1px solid #555;width:min(95%,380px)}pre{white-space:pre-wrap;overflow-wrap:anywhere;color:#d2d9e5}a{color:#f78c98}.tag{color:#fdaf65}label{display:block}</style></head><body><main><header><a href="/admin">Administración anterior</a><h1>Seguridad e infraestructura</h1><p class="tag">'+environment+' · consola 2.1.4 · operaciones monetarias bloqueadas</p></header><section><h2>Sesión administrativa</h2><form id="login"><label for="key">Clave de tu rol</label><input id="key" type="password" autocomplete="off" required maxlength="512"><button type="submit">Iniciar sesión</button></form><button id="refresh">Actualizar</button><button id="logout">Cerrar sesión</button><p id="status" role="status"></p></section><section><h2>Diagnóstico y permisos</h2><div id="data">Inicia sesión para consultar los datos.</div></section></main><script nonce="'+nonce+'">const $=id=>document.getElementById(id);async function call(path,method="GET",key=""){const h={"X-DP-Intent":"admin214"};if(key)h["x-admin-key"]=key;const r=await fetch("/admin/pro-214/"+path,{method,headers:h,credentials:"same-origin",cache:"no-store"});const j=await r.json();if(!r.ok)throw Error(j.error||"Solicitud fallida");return j}function render(j){const root=$("data");root.replaceChildren();function section(title,lines){const h=document.createElement("h3");h.textContent=title;root.append(h);for(const line of lines){const p=document.createElement("p");p.textContent=line;root.append(p)}}section("Permisos de tu sesión",j.permissions);if(j.security)section("Seguridad",["Sesiones activas: "+j.security.activeSessions,...j.security.audit.slice(0,10).map(a=>new Date(a.created_at_ms).toLocaleString()+" · "+a.actor_role+" · "+a.action)]);if(j.privacy)section("Privacidad",[...(j.privacy.counts.length?j.privacy.counts.map(a=>a.kind+" · "+a.state+": "+a.count):["Sin solicitudes"]),...(j.privacy.pending||[]).map(a=>"#"+a.id+" · cuenta "+a.user_id+" · "+a.kind+" · "+a.state)]);if(j.wallet)section("Economía virtual",["Asientos: "+j.wallet.ledgerEntries,j.wallet.note]);if(j.metrics)section("Infraestructura",[j.metrics.sampling,...j.metrics.rows.map(a=>a.route+" · HTTP "+a.status_group+"xx · "+a.samples+" muestras · media "+Math.round(a.total_ms/a.samples)+" ms"),"Costos: "+j.metrics.providerCosts,"Respaldos: "+j.metrics.backupStatus,"Replay: "+j.metrics.webhookReplay,...j.metrics.webhooksPending.map(a=>a.event_type+" · HTTP "+a.status+" · "+a.attempts+" intentos")])}async function refresh(){try{const j=await call("overview");render(j);$("status").textContent="Sesión activa: "+j.role}catch(e){$("data").textContent="Sin datos";$("status").textContent=e.message}}$("login").addEventListener("submit",async e=>{e.preventDefault();const k=$("key").value;$("key").value="";try{await call("login","POST",k);await refresh()}catch(e){$("status").textContent=e.message}});$("refresh").addEventListener("click",refresh);$("logout").addEventListener("click",async()=>{try{await call("logout","POST");await refresh()}catch(e){$("status").textContent=e.message}});refresh();</script></body></html>';
 return new Response(html,{headers:{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store','Content-Security-Policy':"default-src 'none'; script-src 'nonce-"+nonce+"'; style-src 'nonce-"+nonce+"'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'",'X-Frame-Options':'DENY','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer'}});
}
export async function safetyRoute214(req,env,deps){
 const path=new URL(req.url).pathname, method=req.method, db=env.DB;
 if(path==='/admin/pro-214'&&method==='GET')return adminHtml214(req);
 if(path.startsWith('/admin/pro-214/')){
  if(method==='POST'&&!sameOrigin214(req))return json214({error:'Origen no autorizado'},403);
  if(path.endsWith('/login')&&method==='POST'){
   if(!await deps.reserveAuthAttempt(req,env,'admin214-login',10))return json214({error:'Demasiados intentos'},429);
   const role=deps.adminRole(req,env);
   if(!Object.hasOwn(ROLES_214,role))return json214({error:'No autorizado'},401);
   const raw=random214(), h=await hash214(raw), now=Date.now();
   await db.batch([
    db.prepare('DELETE FROM dp_admin_session_214 WHERE expires_at_ms<=?').bind(now),
    db.prepare('INSERT INTO dp_admin_session_214(token_hash,role,key_fingerprint,created_at_ms,expires_at_ms) VALUES(?,?,?,?,?)').bind(h,role,await fingerprint214(env,String(env[KEYS_214[role]]).trim()),now,now+900000),
    db.prepare('INSERT INTO dp_admin_audit_214(actor_role,action,target,before_state,after_state,created_at_ms) VALUES(?,?,?,?,?,?)').bind(role,'login','console214','none','active',now)
   ]);
   return json214({ok:true,role,expiresInSeconds:900},200,{'Set-Cookie':cookie214(raw,900)});
  }
  const session=await adminSession214(req,env);
  if(!session)return json214({error:'Sesión administrativa requerida'},401);
  if(path.endsWith('/logout')&&method==='POST'){
   await db.batch([db.prepare('DELETE FROM dp_admin_session_214 WHERE token_hash=?').bind(session.hash),db.prepare('INSERT INTO dp_admin_audit_214(actor_role,action,target,before_state,after_state,created_at_ms) VALUES(?,?,?,?,?,?)').bind(session.role,'logout','console214','active','revoked',Date.now())]);
   return json214({ok:true},200,{'Set-Cookie':cookie214('',0)});
  }
  if(!path.endsWith('/overview')||method!=='GET')return json214({error:'Ruta no encontrada'},404);
  const permissions=ROLES_214[session.role], data={ok:true,role:session.role,permissions,environment:new URL(req.url).hostname==='dashpilot-billing.ofrankandrade.workers.dev'?'production':'unconfirmed',monetaryOperations:false};
  if(permissions.includes('security'))data.security={activeSessions:clean214((await db.prepare('SELECT COUNT(*) n FROM dp_admin_session_214 WHERE expires_at_ms>?').bind(Date.now()).first())?.n),audit:await rows214(db.prepare('SELECT actor_role,action,target,before_state,after_state,created_at_ms FROM dp_admin_audit_214 ORDER BY id DESC LIMIT 30')),roles:ROLES_214};
  if(permissions.includes('privacy'))data.privacy={counts:await rows214(db.prepare('SELECT kind,state,COUNT(*) AS count FROM dp_privacy_request_214 GROUP BY kind,state'))};
  if(session.role==='owner')data.privacy.pending=await rows214(db.prepare("SELECT id,user_id,kind,state,created_at_ms FROM dp_privacy_request_214 WHERE state IN ('pending','reviewing') ORDER BY created_at_ms LIMIT 50"));
  if(permissions.includes('wallet'))data.wallet={enabled:false,ledgerEntries:clean214((await db.prepare('SELECT COUNT(*) n FROM dp_wallet_ledger_214').first())?.n),note:'No se admiten recargas, compras, regalos, transferencias ni retiros'};
  if(permissions.includes('metrics'))data.metrics={sampling:'1/16 de respuestas seleccionadas; no es disponibilidad ni facturación',hours:24,rows:await rows214(db.prepare('SELECT route,status_group,SUM(samples) samples,SUM(total_ms) total_ms,MAX(max_ms) max_ms FROM dp_metrics_hour_214 WHERE hour>=? GROUP BY route,status_group ORDER BY route,status_group').bind(Math.floor(Date.now()/3600000)-23)),providerCosts:'No conectados',backupStatus:'No verificado',webhookReplay:'Reintentos de Stripe; replay administrativo no habilitado',webhooksPending:await rows214(db.prepare('SELECT event_type,status,attempts,first_at_ms,last_at_ms FROM dp_webhook_dlq_214 WHERE resolved_at_ms IS NULL ORDER BY last_at_ms DESC LIMIT 30'))};
  return json214(data);
 }
 const user=await deps.sessionUser(req,env);
 if(!user)return json214({error:'Sesión requerida'},401);
 if(path==='/user/wallet-214'&&method==='GET'){
  const accounts=await rows214(db.prepare('SELECT asset,SUM(delta) balance FROM (SELECT asset,units delta FROM dp_wallet_ledger_214 WHERE credit_account=? UNION ALL SELECT asset,-units delta FROM dp_wallet_ledger_214 WHERE debit_account=?) GROUP BY asset').bind(user.id,user.id));
  const balances={purchased_credit:0,promo_credit:0,pro_hours:0,passes:0};
  for(const a of accounts)if(Object.hasOwn(balances,a.asset))balances[a.asset]=Number(a.balance);
  return json214({ok:true,balances,diamonds:clean214(user.diamonds),xp:clean214(user.xp_points),membership:deps.licenseFromAccount(user),operationsEnabled:false,notice:'Activos separados. Las operaciones de valor están deshabilitadas.'});
 }
 if(path==='/user/privacy-214'){
  if(method==='POST'){
   const b=await req.json().catch(()=>null);
   if(!b||!['export','delete'].includes(b.kind)||b.confirm!==true)return json214({error:'Solicitud y confirmación requeridas'},400);
   if(!await deps.reserveAuthAttempt(req,env,'privacy214:'+user.id,10))return json214({error:'Demasiadas solicitudes'},429);
   await db.prepare("INSERT INTO dp_privacy_request_214(user_id,kind,created_at_ms) VALUES(?,?,?) ON CONFLICT DO NOTHING").bind(user.id,b.kind,Date.now()).run();
  }else if(method!=='GET')return json214({error:'Método no permitido'},405);
  return json214({ok:true,requests:await rows214(db.prepare('SELECT id,kind,state,created_at_ms FROM dp_privacy_request_214 WHERE user_id=? ORDER BY id DESC LIMIT 30').bind(user.id)),notice:'Solicitud registrada para revisión humana; no elimina ni exporta datos automáticamente.'});
 }
 return json214({error:'Ruta no encontrada'},404);
}
export function observe214(req,status,start,env,ctx){
 const route=new URL(req.url).pathname;
 if(!ctx||typeof ctx.waitUntil!=='function'||!['/plans','/app-config','/stripe-webhook','/user/account-pro','/status','/companion','/user/wallet-214'].includes(route)||Math.random()>=1/RATE_214)return;
 const ms=Math.max(0,Math.min(600000,Date.now()-start)),hour=Math.floor(Date.now()/3600000);
 ctx.waitUntil((async()=>{
  await env.DB.prepare('INSERT INTO dp_metrics_hour_214(hour,route,status_group,samples,total_ms,max_ms) VALUES(?,?,?,1,?,?) ON CONFLICT(hour,route,status_group) DO UPDATE SET samples=samples+1,total_ms=total_ms+excluded.total_ms,max_ms=MAX(max_ms,excluded.max_ms)').bind(hour,route,Math.floor(status/100),ms,ms).run();
  if(Math.random()<0.02)await env.DB.prepare('DELETE FROM dp_metrics_hour_214 WHERE hour<?').bind(hour-24*30).run();
 })().catch(()=>{}));
}
// Observe only verified live checkout events. Never retain payloads, signatures, or payment IDs.
// Stripe's ordinary retry remains the source of replay; this does not invoke payment fulfillment.
export async function webhookObserve214(db,event,status){
 if(!event||event.livemode!==true||!['checkout.session.completed','checkout.session.async_payment_succeeded'].includes(event.type)||!/^evt_[A-Za-z0-9_]{1,120}$/.test(String(event.id||'')))return;
 const hash=await hash214(event.id),now=Date.now();
 if(status===409||status>=500){
  await db.prepare('INSERT INTO dp_webhook_dlq_214(event_hash,event_type,status,attempts,first_at_ms,last_at_ms) VALUES(?,?,?,1,?,?) ON CONFLICT(event_hash) DO UPDATE SET status=excluded.status,attempts=attempts+1,last_at_ms=excluded.last_at_ms,resolved_at_ms=NULL').bind(hash,event.type,status,now,now).run();
 }else if(status===200){
  await db.prepare('UPDATE dp_webhook_dlq_214 SET resolved_at_ms=? WHERE event_hash=? AND resolved_at_ms IS NULL').bind(now,hash).run();
 }
}
