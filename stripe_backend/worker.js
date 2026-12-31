// BEGIN SAFETY214 EMBEDDED (source: stripe_backend/src/safety214.mjs)
const { safetyRoute214, observe214, webhookObserve214, consumeOtp215 } = (() => {
// Schema 0214 must be applied before activating these routes. No new monetary operation is enabled.
const RATE_214=16;
const ROLES_214={owner:['security','privacy','metrics','wallet'],support:['privacy'],finance:['wallet'],operations:['metrics']};
const KEYS_214={owner:'ADMIN_KEY',support:'ADMIN_SUPPORT_KEY',finance:'ADMIN_FINANCE_KEY',operations:'ADMIN_OPERATIONS_KEY'};
const hash214=async v=>Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',new TextEncoder().encode(v))),x=>x.toString(16).padStart(2,'0')).join('');
const random214=()=>Array.from(crypto.getRandomValues(new Uint8Array(32)),x=>x.toString(16).padStart(2,'0')).join('');
const rows214=async statement=>(await statement.all()).results||[];
const cookie214=(value,age)=>'dp_admin214='+value+'; Path=/admin/pro-214; Max-Age='+age+'; HttpOnly; Secure; SameSite=Strict';
async function fingerprint214(env,key,role){
 const secret=String(env.ACCOUNT_TOTP_KEY||'');
 if(secret.length<32)throw new Error('admin session secret missing');
 const k=await crypto.subtle.importKey('raw',new TextEncoder().encode(secret),{name:'HMAC',hash:'SHA-256'},false,['sign']);
 return Array.from(new Uint8Array(await crypto.subtle.sign('HMAC',k,new TextEncoder().encode('admin214:'+key+(role==='owner'&&String(env.ADMIN_TOTP_OWNER_215||'').trim()?':otp215:'+String(env.ADMIN_TOTP_OWNER_215).trim():'')))),x=>x.toString(16).padStart(2,'0')).join('');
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
 if(!key||row.key_fingerprint!==await fingerprint214(env,key,row.role))return null;
 return {role:row.role,hash:h};
}
async function audit214(db,role,action,target,before,after){
 await db.prepare('INSERT INTO dp_admin_audit_214(actor_role,action,target,before_state,after_state,created_at_ms) VALUES(?,?,?,?,?,?)').bind(role,action,target,before,after,Date.now()).run();
}
function adminHtml214(req){
 const nonce=random214();
 const environment=new URL(req.url).hostname==='dashpilot-billing.ofrankandrade.workers.dev'?'PRODUCCIÓN':'ENTORNO NO CONFIRMADO';
 const html=`<!doctype html><html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DashPilot | Centro de gobierno</title>
<style nonce="${nonce}">*{box-sizing:border-box}body{background:#101216;color:#f3f4f7;font:15px system-ui;margin:0}main{max-width:1060px;margin:auto;padding:24px}header{display:flex;align-items:end;justify-content:space-between;gap:16px;border-bottom:1px solid #343841;padding-bottom:16px;flex-wrap:wrap}h1{font-size:28px;margin:6px 0}h2{font-size:19px;margin:0 0 12px}h3{font-size:16px}p{color:#c4c9d1;line-height:1.5;overflow-wrap:anywhere}section{background:#1a1e25;border:1px solid #363d48;border-radius:14px;margin:14px 0;padding:18px}.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,310px),1fr));gap:12px}.grid section{margin:0}.item{padding:10px 0;border-bottom:1px solid #363d48}.item:last-child{border:0}button,input,select{font:inherit;border-radius:8px;padding:10px;margin:4px 4px 4px 0;max-width:100%}button{background:#b92334;color:white;border:1px solid #df4a5b;cursor:pointer}button:disabled{opacity:.45;cursor:default}button.secondary{background:#292f38;border:1px solid #454e5c}input,select{background:#101216;color:white;border:1px solid #58616f}label{display:block;color:#c4c9d1}a{color:#fda7ad}.tag{color:#fdaf65;font-size:13px}.muted{color:#c4c9d1;font-size:13px}#status{min-height:24px}button:focus-visible,input:focus-visible,select:focus-visible{outline:2px solid #fff;outline-offset:2px}.bar{display:flex;flex-wrap:wrap;gap:6px}input[type=password]{width:min(100%,350px)}@media(max-width:600px){main{padding:14px}h1{font-size:24px}.bar button{flex:1}}</style></head>
<body><main><header><div><a href="/admin">Administración anterior</a><h1>Centro de gobierno PRO</h1><span class="tag">${environment} · v2.1.6 · sin operaciones monetarias</span></div><a href="/status/incidents-215">Estado comunicado</a></header>
<section><h2>Sesión administrativa</h2><form id="login"><label for="key">Clave de tu rol</label><input id="key" type="password" autocomplete="off" required maxlength="512"><label for="otp">Código TOTP del propietario (si está configurado)</label><input id="otp" type="password" inputmode="numeric" autocomplete="one-time-code" maxlength="6" pattern="[0-9]{6}"><button type="submit">Iniciar sesión</button></form><div class="bar"><button id="refresh" class="secondary">Actualizar</button><button id="logout" class="secondary">Cerrar</button></div><p id="status" role="status"></p></section><div id="data" class="grid">Inicia sesión para consultar los datos.</div></main>
<script nonce="${nonce}">
const $=id=>document.getElementById(id);let busy=false;
async function call(path,method="GET",body=null,key="",otp=""){const h={"X-DP-Intent":"admin214"};if(key)h["x-admin-key"]=key;if(otp)h["x-dp-otp"]=otp;if(body!==null)h["Content-Type"]="application/json";const r=await fetch("/admin/pro-214/"+path,{method,headers:h,credentials:"same-origin",cache:"no-store",body:body===null?undefined:JSON.stringify(body)});const j=await r.json();if(!r.ok)throw Error(j.error||"Solicitud fallida");return j}
function box(title){const s=document.createElement("section"),h=document.createElement("h2");h.textContent=title;s.append(h);$("data").append(s);return s}
function line(parent,value){const p=document.createElement("p");p.textContent=value;parent.append(p)}
function button(parent,label,fn){const b=document.createElement("button");b.type="button";b.textContent=label;b.addEventListener("click",fn);parent.append(b);return b}
function select(parent,values){const s=document.createElement("select");for(const val of values){const o=document.createElement("option");o.value=val;o.textContent=val;s.append(o)}parent.append(s);return s}
function item(section,text){const d=document.createElement("div");d.className="item";line(d,text);section.append(d);return d}
async function action(path,body,label){if(busy||!confirm(label+"?"))return;busy=true;try{await call(path,"POST",{...body,confirm:true});await refresh(true)}catch(e){$("status").textContent=e.message}finally{busy=false}}
function render(old,j){$("data").replaceChildren();const s=box("Sesiones y permisos");line(s,"Rol: "+j.role+" · sesiones del mismo rol: "+j.ownRoleSessions);line(s,old.permissions.join(" · "));if(j.ownerOtpConfigured!==undefined)line(s,j.ownerOtpConfigured?"TOTP del propietario configurado":"TOTP del propietario no configurado");if(j.sessions)for(const x of j.sessions)line(s,x.role+": "+x.count);button(s,"Revocar otras sesiones de mi rol",()=>action("revoke-role",{reason:"security_review"},"Revocar otras sesiones de esta consola"));if(j.privacy){const p=box("Solicitudes de privacidad");if(!j.privacy.length)line(p,"Sin solicitudes pendientes.");for(const a of j.privacy){const row=item(p,"#"+a.id+" · cuenta "+a.user_id+" · "+a.kind+" · "+a.state);const next=a.state==="pending"?"reviewing":"pending";button(row,next==="reviewing"?"Iniciar revisión":"Devolver a pendiente",()=>action("privacy-review",{id:a.id,expected:a.state,next,reason:next==="reviewing"?"review_started":"needs_information"},"Cambiar estado de revisión; no se procesarán datos"))}}if(j.moderation){const p=box("Moderación de avisos");if(!j.moderation.length)line(p,"Sin reportes pendientes.");for(const a of j.moderation){const row=item(p,"#"+a.id+" · clan "+a.clan_id+" · "+a.reason+" · "+a.state);if(a.state==="pending")button(row,"Revisar",()=>action("moderation-review",{id:a.id,revision:a.revision,next:"reviewing",reason:"review_started"},"Iniciar revisión"));else{button(row,"Descartar: sin infracción",()=>action("moderation-review",{id:a.id,revision:a.revision,next:"dismissed",reason:"no_violation"},"Archivar reporte sin sanción"));button(row,"Descartar: duplicado",()=>action("moderation-review",{id:a.id,revision:a.revision,next:"dismissed",reason:"duplicate"},"Archivar reporte duplicado"))}}}if(j.incidents){const p=box("Incidentes comunicados");line(p,"Registro manual, no disponibilidad medida.");const svc=select(p,j.services),reason=select(p,j.incidentReasons);button(p,"Abrir incidente",()=>action("incident-open",{service:svc.value,reason:reason.value},"Publicar aviso de investigación"));for(const a of j.incidents){const row=item(p,"#"+a.id+" · "+a.service+" · "+a.state+" · "+a.reason);if(a.state!=="resolved"){const states=select(row,j.incidentStates.filter(x=>x!==a.state)),why=select(row,j.incidentReasons);button(row,"Actualizar",()=>action("incident-update",{id:a.id,revision:a.revision,next:states.value,reason:why.value},"Publicar actualización del incidente"))}}}if(old.wallet){const p=box("Economía virtual");line(p,"Asientos: "+old.wallet.ledgerEntries);line(p,old.wallet.note)}if(old.metrics){const p=box("Infraestructura");line(p,old.metrics.sampling);for(const a of old.metrics.rows)line(p,a.route+" · HTTP "+a.status_group+"xx · "+a.samples+" muestras · media "+Math.round(a.total_ms/a.samples)+" ms");for(const a of old.metrics.webhooksPending)line(p,a.event_type+" · HTTP "+a.status+" · "+a.attempts+" intentos");line(p,"Costos: "+old.metrics.providerCosts+" · replay: "+old.metrics.webhookReplay)}if(j.role!=="finance"){const w=box("Operaciones 2.1.6");const target=document.createElement("div");w.append(target);button(w,"Consultar operaciones y filtros",async()=>{try{const d=await call("workspace-216");target.replaceChildren();if(d.counts)for(const [k,v] of Object.entries(d.counts))line(target,k+": "+v);for(const a of (d.filters||[])){const row=item(target,"#"+a.id+" · "+a.profile+" · "+a.state+" · "+a.min_pay_cents+" ¢ · "+a.min_mile_cents+" ¢/mi · "+a.max_miles+" mi");button(row,a.state==="active"?"Ocultar":"Restaurar",()=>action("filter-review-216",{id:a.id,revision:a.revision,next:a.state==="active"?"hidden":"active"},"Modificar visibilidad"))}}catch(e){$("status").textContent=e.message}})}if(j.audit){const p=box("Auditoría de gobierno");const panel=document.createElement("div");p.append(panel);let cursor=null;function show(rows){panel.replaceChildren();for(const a of rows)line(panel,new Date(a.created_at_ms).toLocaleString()+" · "+a.role+" · "+a.action+" · "+a.target+" · "+a.before_state+" → "+a.after_state+" · "+a.reason)}show(j.audit);const next=button(p,"Consultar historial",async()=>{try{const r=await call("audit-page"+(cursor?"?before="+encodeURIComponent(cursor):""));show(r.rows);cursor=r.next;next.textContent=cursor?"Página anterior en el tiempo":"Fin del historial";next.disabled=!cursor}catch(e){$("status").textContent=e.message}})}}
async function refresh(force=false){if(busy&&!force)return;try{const [a,j]=await Promise.all([call("overview"),call("governance")]);render(a,j);$("status").textContent="Sesión activa: "+j.role}catch(e){$("data").textContent="Sin datos";$("status").textContent=e.message}}
$("login").addEventListener("submit",async e=>{e.preventDefault();if(busy)return;busy=true;const k=$("key").value,o=$("otp").value;$("key").value="";$("otp").value="";try{await call("login","POST",null,k,o);await refresh(true)}catch(e){$("status").textContent=e.message}finally{busy=false}});$("refresh").addEventListener("click",()=>refresh());$("logout").addEventListener("click",async()=>{if(busy)return;busy=true;try{await call("logout","POST");await refresh(true)}catch(e){$("status").textContent=e.message}finally{busy=false}});refresh();
</script></body></html>`;
 return new Response(html,{headers:{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store','Content-Security-Policy':"default-src 'none'; script-src 'nonce-"+nonce+"'; style-src 'nonce-"+nonce+"'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'",'X-Frame-Options':'DENY','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer'}});
}
async function safetyRoute214(req,env,deps){
 const path=new URL(req.url).pathname, method=req.method, db=env.DB;
 if(path==='/admin/pro-214'&&method==='GET')return adminHtml214(req);
 if(path==='/status/incidents-215'&&method==='GET')return json214({ok:true,source:'Comunicados manuales del equipo; no confirman interrupciones de terceros',incidents:await rows214(db.prepare('SELECT id,service,state,reason,created_at_ms,updated_at_ms FROM dp_incidents_215 ORDER BY id DESC LIMIT 30'))});

 if(path.startsWith('/admin/pro-214/')){
  if(method==='POST'&&!sameOrigin214(req))return json214({error:'Origen no autorizado'},403);
  if(path.endsWith('/login')&&method==='POST'){
   if(!await deps.reserveAuthAttempt(req,env,'admin214-login',10))return json214({error:'Demasiados intentos'},429);
   const role=deps.adminRole(req,env);
   if(!Object.hasOwn(ROLES_214,role))return json214({error:'No autorizado'},401);
   const otp=await consumeOtp215(req,env,role);
   if(!otp.ok)return json214({error:'Código TOTP requerido, inválido o ya utilizado'},401);
   const raw=random214(), h=await hash214(raw), now=Date.now();
   await db.batch([
    db.prepare('DELETE FROM dp_admin_session_214 WHERE expires_at_ms<=?').bind(now),
    db.prepare('INSERT INTO dp_admin_session_214(token_hash,role,key_fingerprint,created_at_ms,expires_at_ms) VALUES(?,?,?,?,?)').bind(h,role,await fingerprint214(env,String(env[KEYS_214[role]]).trim(),role),now,now+900000),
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
  if(['workspace-216','filter-review-216'].includes(path.split('/').pop()))return adminWorkspace216(req,env,session,path.split('/').pop());
  if(['governance','audit-page','revoke-role','privacy-review','moderation-review','incident-open','incident-update'].includes(path.split('/').pop()))return governance215(req,env,deps,session,path.split('/').pop());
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
 if(WORKSPACE_PATHS216.includes(path))return workspace216(req,env,deps,user,path);
 if(path==='/community/moderation-215'||path==='/user/moderation-215')return reportClan215(req,env,deps,user);
 if(path==='/community/pulse-215r2')return pulse215r2(req,env,deps,user);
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
function observe214(req,status,start,env,ctx){
 const route=new URL(req.url).pathname;
 if(!ctx||typeof ctx.waitUntil!=='function'||!['/plans','/app-config','/stripe-webhook','/user/account-pro','/status','/companion','/user/wallet-214','/user/journal-sync-216','/community/filters-216','/community/challenge-216','/user/fleet-216','/user/entitlements-216'].includes(route)||Math.random()>=1/RATE_214)return;
 const ms=Math.max(0,Math.min(600000,Date.now()-start)),hour=Math.floor(Date.now()/3600000);
 ctx.waitUntil((async()=>{
  await env.DB.prepare('INSERT INTO dp_metrics_hour_214(hour,route,status_group,samples,total_ms,max_ms) VALUES(?,?,?,1,?,?) ON CONFLICT(hour,route,status_group) DO UPDATE SET samples=samples+1,total_ms=total_ms+excluded.total_ms,max_ms=MAX(max_ms,excluded.max_ms)').bind(hour,route,Math.floor(status/100),ms,ms).run();
  if(Math.random()<0.02)await env.DB.prepare('DELETE FROM dp_metrics_hour_214 WHERE hour<?').bind(hour-24*30).run();
 })().catch(()=>{}));
}
// Observe only verified live checkout events. Never retain payloads, signatures, or payment IDs.
// Stripe's ordinary retry remains the source of replay; this does not invoke payment fulfillment.
async function webhookObserve214(db,event,status){
 if(!event||event.livemode!==true||!['checkout.session.completed','checkout.session.async_payment_succeeded'].includes(event.type)||!/^evt_[A-Za-z0-9_]{1,120}$/.test(String(event.id||'')))return;
 const hash=await hash214(event.id),now=Date.now();
 if(status===409||status>=500){
  await db.prepare('INSERT INTO dp_webhook_dlq_214(event_hash,event_type,status,attempts,first_at_ms,last_at_ms) VALUES(?,?,?,1,?,?) ON CONFLICT(event_hash) DO UPDATE SET status=excluded.status,attempts=attempts+1,last_at_ms=excluded.last_at_ms,resolved_at_ms=NULL').bind(hash,event.type,status,now,now).run();
 }else if(status===200){
  await db.prepare('UPDATE dp_webhook_dlq_214 SET resolved_at_ms=? WHERE event_hash=? AND resolved_at_ms IS NULL').bind(now,hash).run();
 }
}

// 2.1.5: bounded, non-destructive review workflows. No new money or account sanctions.
const SERVICES215=['DashPilotAuto','DoorDash','Uber Eats','Spark','Instacart','Amazon Flex'];
const INCIDENT_STATES215=['investigating','degraded','monitoring','resolved'];
const INCIDENT_REASONS215=['connectivity','delivery','backend','maintenance','other'];
const MOD_REASONS215=['inappropriate','spam','other'];
const REVIEW_REASONS215=['review_started','needs_information','no_violation','duplicate'];
const validId215=n=>Number.isSafeInteger(n)&&n>0;
const validRev215=n=>Number.isSafeInteger(n)&&n>=0;
async function boundedBody215(req){
 if(!(req.headers.get('content-type')||'').toLowerCase().startsWith('application/json'))return null;
 const reader=req.body?.getReader();if(!reader)return null;
 let parts=[],size=0;
 try{while(true){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>4096){await reader.cancel();return null;}parts.push(value);}
 const raw=new Uint8Array(size);let off=0;for(const part of parts){raw.set(part,off);off+=part.byteLength;}const b=JSON.parse(new TextDecoder().decode(raw));return b&&typeof b==='object'&&!Array.isArray(b)?b:null;}catch(_){return null;}finally{reader.releaseLock();}
}
function base32215(secret){
 const s=secret.trim().toUpperCase().replace(/=+$/,'');
 if(!/^[A-Z2-7]{32,104}$/.test(s))return null;
 let v=0,bits=0;const out=[];
 for(const c of s){v=(v<<5)|'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567'.indexOf(c);bits+=5;if(bits>=8){out.push((v>>>(bits-8))&255);bits-=8;}}
 return new Uint8Array(out);
}
async function totp215(secret,step){
 const raw=base32215(secret);if(!raw)return null;
 const buf=new ArrayBuffer(8);new DataView(buf).setBigUint64(0,BigInt(step));
 const key=await crypto.subtle.importKey('raw',raw,{name:'HMAC',hash:'SHA-1'},false,['sign']);
 const mac=new Uint8Array(await crypto.subtle.sign('HMAC',key,buf)),off=mac[mac.length-1]&15;
 const n=new DataView(mac.buffer).getUint32(off)&0x7fffffff;
 return String(n%1000000).padStart(6,'0');
}
async function consumeOtp215(req,env,role){
 if(role!=='owner'||!String(env.ADMIN_TOTP_OWNER_215||'').trim())return {ok:true,required:false};
 const supplied=String(req.headers.get('x-dp-otp')||'');
 if(!/^\d{6}$/.test(supplied))return {ok:false,required:true};
 const now=Date.now(),step=Math.floor(now/30000);
 for(const candidate of [step,step-1,step+1]){
  if(await totp215(String(env.ADMIN_TOTP_OWNER_215),candidate)!==supplied)continue;
  const results=await env.DB.batch([
   env.DB.prepare('DELETE FROM dp_admin_otp_use_215 WHERE step<?').bind(step-20),
   env.DB.prepare('INSERT OR IGNORE INTO dp_admin_otp_use_215(role,step,used_at_ms) VALUES(?,?,?)').bind(role,candidate,now)
  ]);
  return {ok:results[1]?.meta?.changes===1,required:true};
 }
 return {ok:false,required:true};
}
function auditStatement215(db,role,action,target,before,after,reason,now){
 return db.prepare('INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) VALUES(?,?,?,?,?,?,?,?)').bind(random214(),role,action,target,before,after,reason,now);
}
async function governance215(req,env,deps,session,action){
 const db=env.DB,role=session.role,now=Date.now();
 const owner=role==='owner',moderator=owner||role==='support',ops=owner||role==='operations';
 if(action==='audit-page'&&req.method==='GET'){
  if(!owner)return json214({error:'Permiso insuficiente'},403);
  const raw=new URL(req.url).searchParams.get('before')||'';
  if(raw&&!/^\d{1,15}$/.test(raw))return json214({error:'Cursor inválido'},400);
  const before=raw?Number(raw):Number.MAX_SAFE_INTEGER;
  if(!Number.isSafeInteger(before)||before<1)return json214({error:'Cursor inválido'},400);
  const rows=await rows214(db.prepare('SELECT id,role,action,target,before_state,after_state,reason,created_at_ms FROM dp_governance_audit_215 WHERE id<? ORDER BY id DESC LIMIT 51').bind(before));
  const page=rows.slice(0,50);return json214({ok:true,rows:page,next:rows.length>50?page[page.length-1].id:null});
 }
 if(action==='governance'&&req.method==='GET'){
  const result={ok:true,role,ownerOtpConfigured:owner?Boolean(String(env.ADMIN_TOTP_OWNER_215||'').trim()):undefined,ownRoleSessions:Number((await db.prepare('SELECT COUNT(*) n FROM dp_admin_session_214 WHERE role=? AND expires_at_ms>?').bind(role,now).first())?.n||0)};
  if(owner){
   result.sessions=await rows214(db.prepare('SELECT role,COUNT(*) count FROM dp_admin_session_214 WHERE expires_at_ms>? GROUP BY role ORDER BY role').bind(now));
   result.privacy=await rows214(db.prepare("SELECT id,user_id,kind,state,created_at_ms FROM dp_privacy_request_214 WHERE state IN ('pending','reviewing') ORDER BY id LIMIT 50"));
   result.audit=await rows214(db.prepare('SELECT id,role,action,target,before_state,after_state,reason,created_at_ms FROM dp_governance_audit_215 ORDER BY id DESC LIMIT 50'));
  }
  if(moderator)result.moderation=await rows214(db.prepare("SELECT id,clan_id,reason,state,created_at_ms,revision FROM dp_moderation_215 WHERE state IN ('pending','reviewing') ORDER BY id LIMIT 50"));
  if(ops){result.incidents=await rows214(db.prepare('SELECT id,service,state,reason,created_at_ms,updated_at_ms,revision FROM dp_incidents_215 ORDER BY id DESC LIMIT 50'));result.services=SERVICES215;result.incidentStates=INCIDENT_STATES215;result.incidentReasons=INCIDENT_REASONS215;}
  return json214(result);
 }
 if(req.method!=='POST')return json214({error:'Ruta no encontrada'},404);
 if(!['revoke-role','privacy-review','moderation-review','incident-open','incident-update'].includes(action))return json214({error:'Ruta no encontrada'},404);
 if(action==='privacy-review'&&!owner||action==='moderation-review'&&!moderator||action.startsWith('incident-')&&!ops)return json214({error:'Permiso insuficiente'},403);
 const b=await boundedBody215(req);
 if(!b||b.confirm!==true)return json214({error:'Confirmación requerida'},400);
 if(!await deps.reserveAuthAttempt(req,env,'governance215:'+role,60))return json214({error:'Demasiadas solicitudes'},429);
 if(action==='revoke-role'){
  if(b.reason!=='security_review')return json214({error:'Motivo requerido'},400);
  // Current session is kept; other roles are never touched.
  const out=await db.batch([
   db.prepare("INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) SELECT ?,?,?,?,CAST(COUNT(*) AS TEXT),'0',?,? FROM dp_admin_session_214 WHERE role=? AND token_hash<>? AND expires_at_ms>?").bind(random214(),role,action,role,b.reason,now,role,session.hash,now),
   db.prepare('DELETE FROM dp_admin_session_214 WHERE role=? AND token_hash<>? AND expires_at_ms>?').bind(role,session.hash,now)
  ]);
  return json214({ok:true,revoked:Number(out[1]?.meta?.changes||0)});
 }
 if(action==='privacy-review'){
  if(!validId215(b.id)||!['pending','reviewing'].includes(b.expected)||!['pending','reviewing'].includes(b.next)||b.expected===b.next||b.reason!==(b.next==='reviewing'?'review_started':'needs_information'))return json214({error:'Transición inválida'},400);
  const out=await db.batch([
   db.prepare('INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) SELECT ?,?,?,CAST(id AS TEXT),state,?,?,? FROM dp_privacy_request_214 WHERE id=? AND state=?').bind(random214(),role,action,b.next,b.reason,now,b.id,b.expected),
   db.prepare('UPDATE dp_privacy_request_214 SET state=? WHERE id=? AND state=?').bind(b.next,b.id,b.expected)
  ]);
  if(out[1]?.meta?.changes!==1)return json214({error:'La solicitud cambió; actualiza'},409);
  return json214({ok:true});
 }
 if(action==='moderation-review'){
  if(!validId215(b.id)||!validRev215(b.revision)||!['reviewing','dismissed'].includes(b.next)||!REVIEW_REASONS215.includes(b.reason)||(b.next==='reviewing'&&b.reason!=='review_started')||(b.next==='dismissed'&&!['no_violation','duplicate'].includes(b.reason)))return json214({error:'Transición inválida'},400);
  const allowed=b.next==='reviewing'?'pending':'reviewing';
  const out=await db.batch([
   db.prepare('INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) SELECT ?,?,?,CAST(id AS TEXT),state,?,?,? FROM dp_moderation_215 WHERE id=? AND revision=? AND state=?').bind(random214(),role,action,b.next,b.reason,now,b.id,b.revision,allowed),
   db.prepare('UPDATE dp_moderation_215 SET state=?,revision=revision+1 WHERE id=? AND revision=? AND state=?').bind(b.next,b.id,b.revision,allowed)
  ]);
  if(out[1]?.meta?.changes!==1)return json214({error:'El reporte cambió; actualiza'},409);
  return json214({ok:true});
 }
 if(action==='incident-open'){
  if(!SERVICES215.includes(b.service)||!INCIDENT_REASONS215.includes(b.reason))return json214({error:'Datos inválidos'},400);
  // Unique operation reference, audit only if the row was created.
  const ref=random214();
  const out=await db.batch([
   db.prepare("INSERT INTO dp_incidents_215(creation_ref,service,state,reason,created_at_ms,updated_at_ms) VALUES(?,?,'investigating',?,?,?) ON CONFLICT DO NOTHING").bind(ref,b.service,b.reason,now,now),
   db.prepare("INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) SELECT ?,?,?,CAST(id AS TEXT),'none',state,?,? FROM dp_incidents_215 WHERE creation_ref=?").bind(random214(),role,action,b.reason,now,ref)
  ]);
  if(out[0]?.meta?.changes!==1)return json214({error:'Ya existe un incidente abierto'},409);
  return json214({ok:true},201);
 }
 if(action==='incident-update'){
  if(!validId215(b.id)||!validRev215(b.revision)||!INCIDENT_STATES215.includes(b.next)||!INCIDENT_REASONS215.includes(b.reason))return json214({error:'Datos inválidos'},400);
  const out=await db.batch([
   db.prepare("INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) SELECT ?,?,?,CAST(id AS TEXT),state,?,?,? FROM dp_incidents_215 WHERE id=? AND revision=? AND state<>'resolved' AND state<>?").bind(random214(),role,action,b.next,b.reason,now,b.id,b.revision,b.next),
   db.prepare("UPDATE dp_incidents_215 SET state=?,reason=?,updated_at_ms=?,revision=revision+1 WHERE id=? AND revision=? AND state<>'resolved' AND state<>?").bind(b.next,b.reason,now,b.id,b.revision,b.next)
  ]);
  if(out[1]?.meta?.changes!==1)return json214({error:'Incidente cerrado o modificado; actualiza'},409);
  return json214({ok:true});
 }
 return json214({error:'Ruta no encontrada'},404);
}
async function reportClan215(req,env,deps,user){
 const db=env.DB,now=Date.now();
 if(req.method==='GET')return json214({ok:true,reports:await rows214(db.prepare('SELECT id,reason,state,created_at_ms FROM dp_moderation_215 WHERE reporter_id=? ORDER BY id DESC LIMIT 30').bind(user.id))});
 if(req.method!=='POST')return json214({error:'Método no permitido'},405);
 const b=await boundedBody215(req);
 if(!b||!MOD_REASONS215.includes(b.reason)||b.confirm!==true||!validId215(b.noticeAtMs))return json214({error:'Reporte inválido'},400);
 if(!await deps.reserveAuthAttempt(req,env,'clan-report215:'+user.id,10))return json214({error:'Demasiados reportes'},429);
 const member=await db.prepare('SELECT n.clan_id,n.updated_at_ms FROM dp_clan_notice_212 n JOIN dp_clan_members m ON m.clan_id=n.clan_id WHERE m.user_id=? AND n.updated_at_ms>=? AND n.updated_at_ms=?').bind(user.id,now-7*86400000,b.noticeAtMs).first();
 if(!member)return json214({error:'Aviso no disponible o cambió'},409);
 const r=await db.prepare('INSERT OR IGNORE INTO dp_moderation_215(reporter_id,clan_id,notice_at_ms,reason,created_at_ms) VALUES(?,?,?,?,?)').bind(user.id,member.clan_id,member.updated_at_ms,b.reason,now).run();
 return json214({ok:true,duplicate:r.meta?.changes!==1});
}

const PULSE_AREAS_R2=['Dallas–Fort Worth','Houston','Austin','San Antonio','Atlanta','Chicago','Los Angeles','Miami','Nueva York','Otra región'];
const PULSE_PLATFORMS_R2=['DoorDash','Uber Eats','Spark','Instacart','Amazon Flex'];
const PULSE_LEVELS_R2=['low','medium','high'];
async function pulse215r2(req,env,deps,user){
 const db=env.DB,slot=Math.floor(Date.now()/3600000);
 if(req.method==='POST'){
  const b=await boundedBody215(req);
  if(!b||b.confirm!==true||!PULSE_AREAS_R2.includes(b.area)||!PULSE_PLATFORMS_R2.includes(b.platform)||!PULSE_LEVELS_R2.includes(b.level))return json214({error:'Observación inválida'},400);
  if(!await deps.reserveAuthAttempt(req,env,'pulse215r2:'+user.id,12))return json214({error:'Demasiadas observaciones'},429);
  await db.batch([
   db.prepare('INSERT INTO dp_driver_pulse_215r2(user_id,area,platform,slot,level) VALUES(?,?,?,?,?) ON CONFLICT(user_id,platform,slot) DO UPDATE SET area=excluded.area,level=excluded.level').bind(user.id,b.area,b.platform,slot,b.level),
   db.prepare('DELETE FROM dp_driver_pulse_215r2 WHERE slot<?').bind(slot-24)
  ]);
 }else if(req.method!=='GET')return json214({error:'Método no permitido'},405);
 // Only show aggregate group of >=3 distinct eligible accounts; suppress levels individually to avoid exposing small cells.
 const rows=await rows214(db.prepare("SELECT p.area,p.platform,COUNT(*) reports,CASE WHEN SUM(CASE WHEN p.level='high' THEN 1 ELSE 0 END)*2>COUNT(*) THEN 'high' WHEN SUM(CASE WHEN p.level='low' THEN 1 ELSE 0 END)*2>COUNT(*) THEN 'low' ELSE 'mixed' END signal FROM dp_driver_pulse_215r2 p JOIN users u ON u.id=p.user_id WHERE p.slot=? AND u.is_blocked=0 AND COALESCE(u.blocked_until_ms,0)<=? GROUP BY p.area,p.platform HAVING COUNT(*)>=3 ORDER BY reports DESC LIMIT 50").bind(slot,Date.now()));
 return json214({ok:true,areas:PULSE_AREAS_R2,platforms:PULSE_PLATFORMS_R2,levels:PULSE_LEVELS_R2,rows,source:'Observaciones voluntarias de la hora en curso; no son demanda real verificada ni recomendaciones de ruta.'});
}

// 2.1.6: private cloud journal, structured filter exchange, training and personal fleet inventory.
// No economic credits, automatic decision changes, public identities or paid prizes.
const FILTER_PROFILES216=['city','long_distance','shopping','balanced'];
const VEHICLE_TYPES216=['car','hybrid','ev','motorcycle','bicycle','van'];
const WORKSPACE_PATHS216=['/user/journal-sync-216','/community/filters-216','/community/challenge-216','/user/fleet-216','/user/entitlements-216'];
function integer216(n,min,max){return Number.isSafeInteger(n)&&n>=min&&n<=max;}
async function body216(req,max=4096){
 if(!(req.headers.get('content-type')||'').toLowerCase().startsWith('application/json'))return null;
 const reader=req.body?.getReader();if(!reader)return null;
 let size=0;const chunks=[];
 try{while(true){const {done,value}=await reader.read();if(done)break;size+=value.byteLength;if(size>max){await reader.cancel();return null;}chunks.push(value);}
 const bytes=new Uint8Array(size);let offset=0;for(const x of chunks){bytes.set(x,offset);offset+=x.length;}
 const b=JSON.parse(new TextDecoder().decode(bytes));return b&&typeof b==='object'&&!Array.isArray(b)?b:null;}catch{return null;}
}
const validRevision216=v=>typeof v==='string'&&/^[a-f0-9]{64}$/.test(v);
const b64216=(s,min,max)=>typeof s==='string'&&s.length>=min&&s.length<=max&&/^[A-Za-z0-9_-]+={0,2}$/.test(s);
function validEnvelope216(e){
 return e&&e.v===1&&e.kdf==='PBKDF2-SHA256-310000'&&b64216(e.salt,22,24)&&b64216(e.iv,16,16)&&b64216(e.data,24,400000)&&Object.keys(e).length===5;
}
async function workspace216(req,env,deps,user,path){
 const db=env.DB,now=Date.now(),method=req.method;
 if(path==='/user/entitlements-216'){
  if(method!=='GET')return json214({error:'Método no permitido'},405);
  return json214({ok:true,membership:deps.licenseFromAccount(user),features:{journalSync:true,filterExchange:true,training:true,vehicleInventory:true},monetaryOperations:false,notice:'La membresía vigente no cambia. No se crean pases, transferencias ni cargos.'});
 }
 if(path==='/user/journal-sync-216'){
  const get=()=>db.prepare('SELECT revision,envelope,updated_at_ms FROM dp_journal_sync_216 WHERE user_id=?').bind(user.id).first();
  if(method==='GET'){const r=await get();return json214({ok:true,revision:r?.revision||null,envelope:r?.envelope?JSON.parse(r.envelope):null,updatedAtMs:r?.updated_at_ms||0});}
  if(method!=='POST')return json214({error:'Método no permitido'},405);
  if(!await deps.reserveAuthAttempt(req,env,'journal216:'+user.id,10))return json214({error:'Límite temporal'},429);
  const b=await body216(req,410000);
  if(!b||b.confirm!==true||!(b.expectedRevision===null||validRevision216(b.expectedRevision))||!['save','delete'].includes(b.action)||(b.action==='save'&&!validEnvelope216(b.envelope)))return json214({error:'Solicitud inválida'},400);
  const revision=random214(),envelope=b.action==='save'?JSON.stringify(b.envelope):null;
  const r=b.expectedRevision===null
    ?await db.prepare('INSERT INTO dp_journal_sync_216(user_id,revision,envelope,updated_at_ms) VALUES(?,?,?,?) ON CONFLICT DO NOTHING').bind(user.id,revision,envelope,now).run()
    :await db.prepare('UPDATE dp_journal_sync_216 SET revision=?,envelope=?,updated_at_ms=? WHERE user_id=? AND revision=?').bind(revision,envelope,now,user.id,b.expectedRevision).run();
  if(r.meta?.changes!==1)return json214({error:'La copia cambió; consulta la revisión antes de continuar'},409);
  return json214({ok:true,revision,updatedAtMs:now,hasBackup:envelope!==null});
 }
 if(path==='/community/filters-216'){
  if(method==='GET'){
   const after=new URL(req.url).searchParams.get('after')||'0';
   if(!/^\d{1,15}$/.test(after))return json214({error:'Cursor inválido'},400);
   const rows=await rows214(db.prepare("SELECT m.id,m.profile,m.min_pay_cents,m.min_mile_cents,m.max_miles FROM dp_filter_market_216 m JOIN users u ON u.id=m.user_id WHERE m.state='active' AND m.id>? AND u.is_blocked=0 AND COALESCE(u.blocked_until_ms,0)<=? ORDER BY m.id LIMIT 31").bind(Number(after),now));
   const own=await rows214(db.prepare('SELECT id,profile,min_pay_cents,min_mile_cents,max_miles,state,revision FROM dp_filter_market_216 WHERE user_id=? ORDER BY id').bind(user.id));
   const page=rows.slice(0,30);return json214({ok:true,rows:page,next:rows.length>30?page[29].id:null,own,profiles:FILTER_PROFILES216});
  }
  if(method!=='POST')return json214({error:'Método no permitido'},405);
  if(!await deps.reserveAuthAttempt(req,env,'filter216:'+user.id,12))return json214({error:'Límite temporal'},429);
  const b=await body216(req);if(!b||b.confirm!==true)return json214({error:'Confirmación requerida'},400);
  if(b.action==='publish'){
   if(!FILTER_PROFILES216.includes(b.profile)||!integer216(b.minPayCents,0,10000)||!integer216(b.minMileCents,0,2000)||!integer216(b.maxMiles,1,100))return json214({error:'Parámetros inválidos'},400);
   const r=await db.prepare("INSERT INTO dp_filter_market_216(user_id,profile,min_pay_cents,min_mile_cents,max_miles,state,updated_at_ms) VALUES(?,?,?,?,?,'active',?) ON CONFLICT(user_id,profile) DO UPDATE SET min_pay_cents=excluded.min_pay_cents,min_mile_cents=excluded.min_mile_cents,max_miles=excluded.max_miles,state='active',revision=revision+1,updated_at_ms=excluded.updated_at_ms WHERE state<>'hidden'").bind(user.id,b.profile,b.minPayCents,b.minMileCents,b.maxMiles,now).run();
   if(!r.meta?.changes)return json214({error:'Publicación moderada'},409);
  }else if(b.action==='archive'&&integer216(b.id,1,Number.MAX_SAFE_INTEGER)&&integer216(b.revision,0,Number.MAX_SAFE_INTEGER)){
   const r=await db.prepare("UPDATE dp_filter_market_216 SET state='archived',revision=revision+1,updated_at_ms=? WHERE id=? AND user_id=? AND revision=? AND state='active'").bind(now,b.id,user.id,b.revision).run();
   if(!r.meta?.changes)return json214({error:'Publicación no disponible o modificada'},409);
  }else return json214({error:'Acción inválida'},400);
  return json214({ok:true});
 }
 if(path==='/community/challenge-216'){
  // One server-verified training completion per UTC week; no XP, earnings, ranking or cash.
  const week=Math.floor((now+3*86400000)/604800000);
  if(method==='POST'){
   if(!await deps.reserveAuthAttempt(req,env,'challenge216:'+user.id,8))return json214({error:'Límite temporal'},429);
   const b=await body216(req);
   if(!b||b.confirm!==true||b.answer!=='verify_before_action')return json214({error:'Revisa la respuesta: verifica la información antes de actuar'},400);
   const member=await db.prepare('SELECT clan_id FROM dp_clan_members WHERE user_id=?').bind(user.id).first();
   await db.prepare('INSERT INTO dp_challenge_216(user_id,week,clan_id,completed_at_ms) VALUES(?,?,?,?) ON CONFLICT DO NOTHING').bind(user.id,week,member?.clan_id||null,now).run();
  }else if(method!=='GET')return json214({error:'Método no permitido'},405);
  const own=await db.prepare('SELECT completed_at_ms FROM dp_challenge_216 WHERE user_id=? AND week=?').bind(user.id,week).first();
  const member=await db.prepare('SELECT clan_id FROM dp_clan_members WHERE user_id=?').bind(user.id).first();
  const n=member?Number((await db.prepare('SELECT COUNT(*) n FROM dp_challenge_216 c JOIN users u ON u.id=c.user_id JOIN dp_clan_members m ON m.user_id=c.user_id AND m.clan_id=c.clan_id WHERE c.week=? AND c.clan_id=? AND u.is_blocked=0 AND COALESCE(u.blocked_until_ms,0)<=?').bind(week,member.clan_id,now).first())?.n||0):0;
  return json214({ok:true,week,completed:!!own,clanCompleted:n>=3?n:null,question:'Una oferta tiene información incompleta. ¿Qué haces?',options:['verify_before_action','guess','repeat_click'],reward:'Reconocimiento simbólico no transferible; no altera Ranked.'});
 }
 if(path==='/user/fleet-216'){
  if(method==='POST'){
   if(!await deps.reserveAuthAttempt(req,env,'fleet216:'+user.id,12))return json214({error:'Límite temporal'},429);
   const b=await body216(req);
   if(!b||b.confirm!==true||!integer216(b.slot,1,8))return json214({error:'Solicitud inválida'},400);
   if(b.action==='delete')await db.prepare('DELETE FROM dp_fleet_assets_216 WHERE user_id=? AND slot=?').bind(user.id,b.slot).run();
   else if(b.action==='save'&&VEHICLE_TYPES216.includes(b.type)&&integer216(b.odometer,0,1000000)&&integer216(b.maintenanceAt,0,1000000)){
    await db.prepare('INSERT INTO dp_fleet_assets_216 VALUES(?,?,?,?,?,?) ON CONFLICT(user_id,slot) DO UPDATE SET type=excluded.type,odometer=excluded.odometer,maintenance_at=excluded.maintenance_at,updated_at_ms=excluded.updated_at_ms').bind(user.id,b.slot,b.type,b.odometer,b.maintenanceAt,now).run();
   }else return json214({error:'Datos inválidos'},400);
  }else if(method!=='GET')return json214({error:'Método no permitido'},405);
  return json214({ok:true,types:VEHICLE_TYPES216,vehicles:await rows214(db.prepare('SELECT slot,type,odometer,maintenance_at,updated_at_ms FROM dp_fleet_assets_216 WHERE user_id=? ORDER BY slot').bind(user.id))});
 }
 return json214({error:'Ruta no encontrada'},404);
}
async function adminWorkspace216(req,env,session,action){
 const db=env.DB,role=session.role,now=Date.now(),owner=role==='owner',moderator=owner||role==='support';
 if(action==='workspace-216'&&req.method==='GET'){
  if(!owner&&!moderator&&role!=='operations')return json214({error:'Permiso insuficiente'},403);
  const result={ok:true};
  if(owner||role==='operations'){
   result.counts={};for(const [key,q] of Object.entries({encryptedBackups:'SELECT COUNT(*) n FROM dp_journal_sync_216 WHERE envelope IS NOT NULL',presets:"SELECT COUNT(*) n FROM dp_filter_market_216 WHERE state='active'",training:'SELECT COUNT(*) n FROM dp_challenge_216',vehicles:'SELECT COUNT(*) n FROM dp_fleet_assets_216'}))result.counts[key]=Number((await db.prepare(q).first())?.n||0);
  }
  if(moderator)result.filters=await rows214(db.prepare("SELECT id,profile,min_pay_cents,min_mile_cents,max_miles,state,revision FROM dp_filter_market_216 WHERE state IN ('active','hidden') ORDER BY id DESC LIMIT 50"));
  return json214(result);
 }
 if(action==='filter-review-216'&&req.method==='POST'){
  if(!moderator)return json214({error:'Permiso insuficiente'},403);
  const b=await body216(req);
  if(!b||b.confirm!==true||!integer216(b.id,1,Number.MAX_SAFE_INTEGER)||!integer216(b.revision,0,Number.MAX_SAFE_INTEGER)||!['hidden','active'].includes(b.next))return json214({error:'Solicitud inválida'},400);
  const old=b.next==='hidden'?'active':'hidden';
  const result=await db.batch([
   db.prepare('INSERT INTO dp_governance_audit_215(operation_id,role,action,target,before_state,after_state,reason,created_at_ms) SELECT ?,?,?,CAST(id AS TEXT),state,?,?,? FROM dp_filter_market_216 WHERE id=? AND revision=? AND state=?').bind(random214(),role,'filter-review-216',b.next,'manual_review',now,b.id,b.revision,old),
   db.prepare('UPDATE dp_filter_market_216 SET state=?,revision=revision+1,updated_at_ms=? WHERE id=? AND revision=? AND state=?').bind(b.next,now,b.id,b.revision,old)
  ]);
  if(!result[1].meta?.changes)return json214({error:'Publicación modificada'},409);
  return json214({ok:true});
 }
 return json214({error:'Ruta no encontrada'},404);
}
return { safetyRoute214, observe214, webhookObserve214, consumeOtp215 };
})();
// END SAFETY214 EMBEDDED
// BEGIN COMMERCIAL213 EMBEDDED (source: stripe_backend/src/commercial213.mjs)
const { commercialRoute213, recordCheckout213, purgeCompanion213, maintenance213 } = (() => {
// Commercial reporting and a short-lived, read-only web companion.
// Existing billing is the source of truth; this module cannot grant entitlements or initiate payments.
const READY=new WeakMap();
const HEX=/^[a-f0-9]{64}$/;
const CODE=/^[a-f0-9]{40}$/;
const DAY=86400000;
const digest=async s=>Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(s))),b=>b.toString(16).padStart(2,"0")).join("");
const random=n=>Array.from(crypto.getRandomValues(new Uint8Array(n)),b=>b.toString(16).padStart(2,"0")).join("");
async function schema(db){
  if(READY.has(db))return READY.get(db);
  const task=(async()=>{
    for(const q of [
      "CREATE TABLE IF NOT EXISTS dp_web_companion_213 (user_id INTEGER PRIMARY KEY,code_hash TEXT NOT NULL,session_hash TEXT NOT NULL,code_expiry INTEGER NOT NULL,web_hash TEXT NOT NULL DEFAULT '',web_expiry INTEGER NOT NULL DEFAULT 0)",
      "CREATE INDEX IF NOT EXISTS dp_web_companion_213_code ON dp_web_companion_213(code_hash)",
      "CREATE INDEX IF NOT EXISTS dp_web_companion_213_web ON dp_web_companion_213(web_hash)",
      "CREATE TABLE IF NOT EXISTS dp_checkout_observed_213 (session_id TEXT PRIMARY KEY,plan_id TEXT NOT NULL,created_at_ms INTEGER NOT NULL)",
      "CREATE INDEX IF NOT EXISTS dp_checkout_observed_213_created ON dp_checkout_observed_213(created_at_ms)",
      "CREATE TABLE IF NOT EXISTS dp_commercial_maintenance_213 (id INTEGER PRIMARY KEY AUTOINCREMENT,source TEXT NOT NULL,at_ms INTEGER NOT NULL,expired_pairs INTEGER NOT NULL,old_checkouts INTEGER NOT NULL)"
    ])await db.prepare(q).run();
  })();
  READY.set(db,task);
  try{await task;}catch(e){READY.delete(db);throw e;}
}
async function body213(request){
  if(!(request.headers.get("content-type")||"").toLowerCase().startsWith("application/json"))return null;
  const reader=request.body?.getReader();if(!reader)return null;
  const chunks=[];let size=0;
  try{for(;;){const x=await reader.read();if(x.done)break;size+=x.value.byteLength;if(size>1024){await reader.cancel();return null;}chunks.push(x.value);}}
  catch(_){return null;}
  const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.length;}
  try{const result=JSON.parse(new TextDecoder().decode(bytes));return result&&typeof result==="object"&&!Array.isArray(result)?result:null;}
  catch(_){return null;}
}
function bearer(req){return /^Bearer ([a-f0-9]{64})$/.exec(req.headers.get("Authorization")||"")?.[1]||"";}
async function current(db,id,sessionHash,now){
  const user=await db.prepare("SELECT id,email,session_token,tier,expires_at_ms,role FROM users WHERE id=? AND is_blocked=0 AND COALESCE(blocked_until_ms,0)<=?").bind(id,now).first();
  if(!user||!user.session_token||await digest(user.session_token)!==sessionHash)return null;
  return user;
}
async function recordCheckout213(db,sessionId,planId,now=Date.now()){
  if(typeof sessionId!=="string"||!/^cs_[A-Za-z0-9_]{8,200}$/.test(sessionId)||typeof planId!=="string"||planId.length>80)return;
  await schema(db);
  await db.prepare("INSERT OR IGNORE INTO dp_checkout_observed_213(session_id,plan_id,created_at_ms) VALUES(?,?,?)").bind(sessionId,planId,now).run();
}
async function purgeCompanion213(db,userId){
  await schema(db);
  await db.prepare("DELETE FROM dp_web_companion_213 WHERE user_id=?").bind(userId).run();
}
async function maintenance213(db,source="manual",now=Date.now()){
  await schema(db);
  // Bounded deletes. A replay deletes only remaining expired records; never touches payments.
  const rows=await db.batch([
    db.prepare("DELETE FROM dp_web_companion_213 WHERE user_id IN (SELECT user_id FROM dp_web_companion_213 WHERE code_expiry<=? AND web_expiry<=? LIMIT 1000)").bind(now,now),
    db.prepare("DELETE FROM dp_checkout_observed_213 WHERE session_id IN (SELECT session_id FROM dp_checkout_observed_213 WHERE created_at_ms<? LIMIT 1000)").bind(now-90*DAY)
  ]);
  const expiredPairs=Number(rows[0]?.meta?.changes||0),oldCheckouts=Number(rows[1]?.meta?.changes||0);
  await db.prepare("INSERT INTO dp_commercial_maintenance_213(source,at_ms,expired_pairs,old_checkouts) VALUES(?,?,?,?)").bind(source,now,expiredPairs,oldCheckouts).run();
  await db.prepare("DELETE FROM dp_commercial_maintenance_213 WHERE id IN (SELECT id FROM dp_commercial_maintenance_213 WHERE at_ms<? LIMIT 1000)").bind(now-90*DAY).run();
  return {expiredPairs,oldCheckouts};
}
async function report(db,now){
  const from=now-30*DAY,prior=now-60*DAY;
  const periods=(await db.prepare("SELECT CASE WHEN created_at_ms>=? THEN 'current' ELSE 'previous' END AS period,COUNT(*) AS payments,COALESCE(SUM(amount_cents),0) AS cents FROM payments WHERE created_at_ms>=? AND created_at_ms<=? GROUP BY period").bind(from,prior,now).all()).results||[];
  const plans=(await db.prepare("SELECT plan_id,COUNT(*) AS payments,SUM(amount_cents) AS cents FROM payments WHERE created_at_ms>=? AND created_at_ms<=? GROUP BY plan_id ORDER BY cents DESC LIMIT 40").bind(from,now).all()).results||[];
  const memberships=(await db.prepare("SELECT tier,COUNT(*) AS accounts,SUM(CASE WHEN expires_at_ms>? AND is_blocked=0 AND COALESCE(blocked_until_ms,0)<=? AND tier IN ('basic','pro','elite') THEN 1 ELSE 0 END) AS active,SUM(CASE WHEN expires_at_ms>? AND expires_at_ms<=? AND is_blocked=0 AND COALESCE(blocked_until_ms,0)<=? AND tier IN ('basic','pro','elite') THEN 1 ELSE 0 END) AS expiring FROM users GROUP BY tier").bind(now,now,now,now+7*DAY,now).all()).results||[];
  const funnel=(await db.prepare("SELECT c.plan_id,COUNT(*) AS opened,SUM(CASE WHEN p.id IS NOT NULL THEN 1 ELSE 0 END) AS recorded FROM dp_checkout_observed_213 c LEFT JOIN payments p ON p.stripe_session_id=c.session_id WHERE c.created_at_ms>=? AND c.created_at_ms<=? GROUP BY c.plan_id ORDER BY opened DESC LIMIT 40").bind(from,now).all()).results||[];
  // Aggregated cohort counts by registration calendar month (no identity returned).
  const cohorts=(await db.prepare("WITH buyers AS (SELECT DISTINCT LOWER(user_email) AS email FROM payments WHERE TRIM(COALESCE(user_email,''))<>'' AND created_at_ms<=?) SELECT strftime('%Y-%m',u.created_at_ms/1000,'unixepoch') AS month,COUNT(*) AS registrations,SUM(CASE WHEN b.email IS NOT NULL THEN 1 ELSE 0 END) AS paid_accounts FROM users u LEFT JOIN buyers b ON b.email=LOWER(u.email) WHERE u.created_at_ms>=? AND u.created_at_ms<=? GROUP BY month ORDER BY month DESC LIMIT 7").bind(now,now-186*DAY,now).all()).results||[];
  const maintenance=(await db.prepare("SELECT source,at_ms,expired_pairs,old_checkouts FROM dp_commercial_maintenance_213 ORDER BY id DESC LIMIT 5").all()).results||[];
  return {ok:true,asOfMs:now,periodDays:30,periods,plans,memberships,funnel,cohorts,maintenance,source:"Registros D1; importes brutos registrados, no saldo Stripe, beneficio ni ingreso recurrente."};
}
async function commercialRoute213(request,env,json,deps){
  const path=new URL(request.url).pathname,method=request.method,db=env.DB,now=Date.now();
  if(path==="/companion"&&method==="GET")return new Response(COMPANION_HTML,{
    headers:{"Content-Type":"text/html; charset=utf-8","Cache-Control":"no-store","X-Frame-Options":"DENY","Referrer-Policy":"no-referrer","Content-Security-Policy":"default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'; form-action 'none'"}});
  if(path.startsWith("/admin/")){
    const role=deps.adminRole(request,env);
    if(!role)return json({error:"No autorizado"},401);
    if(path==="/admin/commercial-213"&&method==="GET"){
      if(!["owner","finance"].includes(role))return json({error:"Permiso insuficiente"},403);
      await schema(db);return json(await report(db,now));
    }
    if(path==="/admin/commercial-maintenance-213"&&method==="POST"){
      if(!["owner","operations"].includes(role))return json({error:"Permiso insuficiente"},403);
      const data=await body213(request);if(data?.confirm!==true)return json({error:"Confirmación requerida"},400);
      return json({ok:true,...await maintenance213(db,"admin:"+role,now)});
    }
    return json({error:"Ruta no encontrada"},404);
  }
  if(method!=="POST")return json({error:"Método no permitido"},405);
  if(path==="/user/web-pair-213"||path==="/user/web-revoke-213"){
    const user=await deps.sessionUser(request,env);
    if(!user)return json({error:"Sesión requerida"},401);
    if(!(await deps.reserveAuthAttempt(request,env,"web_pair_213",20)))return json({error:"Demasiados intentos"},429);
    await schema(db);
    if(path.endsWith("revoke-213")){await purgeCompanion213(db,user.id);return json({ok:true});}
    const code=random(20),sessionHash=await digest(user.session_token);
    await db.prepare("INSERT INTO dp_web_companion_213(user_id,code_hash,session_hash,code_expiry,web_hash,web_expiry) VALUES(?,?,?,?,'',0) ON CONFLICT(user_id) DO UPDATE SET code_hash=excluded.code_hash,session_hash=excluded.session_hash,code_expiry=excluded.code_expiry,web_hash='',web_expiry=0").bind(user.id,await digest(code),sessionHash,now+300000).run();
    return json({ok:true,code,expiresAtMs:now+300000});
  }
  if(path==="/companion/exchange"){
    if(!(await deps.reserveAuthAttempt(request,env,"web_exchange_213",30)))return json({error:"Demasiados intentos"},429);
    const data=await body213(request),code=data?.code;
    if(typeof code!=="string"||!CODE.test(code))return json({error:"Código inválido o vencido"},401);
    await schema(db);
    const hash=await digest(code),pair=await db.prepare("SELECT user_id,session_hash FROM dp_web_companion_213 WHERE code_hash=? AND code_expiry>? AND web_hash=''").bind(hash,now).first();
    if(!pair||!await current(db,pair.user_id,pair.session_hash,now))return json({error:"Código inválido o vencido"},401);
    const token=random(32),expiry=now+30*60000;
    const changed=await db.prepare("UPDATE dp_web_companion_213 SET code_hash='',code_expiry=0,web_hash=?,web_expiry=? WHERE user_id=? AND code_hash=? AND session_hash=? AND code_expiry>? AND web_hash=''").bind(await digest(token),expiry,pair.user_id,hash,pair.session_hash,now).run();
    if(changed.meta?.changes!==1)return json({error:"Código inválido o vencido"},401);
    return json({ok:true,token,expiresAtMs:expiry});
  }
  if(path==="/companion/read"||path==="/companion/logout"){
    const token=bearer(request);if(!HEX.test(token))return json({error:"Vinculación requerida"},401);
    if(!(await deps.reserveAuthAttempt(request,env,"web_read_213",120)))return json({error:"Demasiados intentos"},429);
    await schema(db);
    const hash=await digest(token),pair=await db.prepare("SELECT user_id,session_hash FROM dp_web_companion_213 WHERE web_hash=? AND web_expiry>?").bind(hash,now).first();
    const user=pair?await current(db,pair.user_id,pair.session_hash,now):null;
    if(!user)return json({error:"Vinculación vencida o revocada"},401);
    if(path.endsWith("/logout")){await db.prepare("DELETE FROM dp_web_companion_213 WHERE user_id=? AND web_hash=?").bind(user.id,hash).run();return json({ok:true});}
    const payments=(await db.prepare("SELECT plan_id,tier,amount_cents,duration_hours,created_at_ms FROM payments WHERE LOWER(user_email)=? ORDER BY id DESC LIMIT 20").bind(String(user.email).toLowerCase()).all()).results||[];
    const entitlement=deps.licenseFromAccount(user);
    return json({ok:true,member:{active:entitlement.active,tier:entitlement.tier,expiresAtMs:entitlement.expiresAtMs},payments});
  }
  return json({error:"Ruta no encontrada"},404);
}
const COMPANION_HTML=`<!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DashPilot Web Companion</title>
<style>:root{color-scheme:dark}*{box-sizing:border-box}body{margin:0;background:#101216;color:#f3f4f6;font:16px system-ui}main{max-width:880px;margin:auto;padding:32px 20px}header{display:flex;align-items:center;gap:12px;margin-bottom:32px}.mark{width:40px;height:40px;border-radius:11px;background:#b91c1c;display:grid;place-items:center;font-weight:800}h1{font-size:26px;margin:0}h2{font-size:19px}section{background:#191d25;border:1px solid #303847;border-radius:16px;padding:24px;margin:16px 0}input,button{font:inherit;padding:12px;border-radius:9px;border:1px solid #455164}input{width:100%;margin:10px 0;background:#12151b}button{background:#be123c;color:white;cursor:pointer}button:disabled{opacity:.5}p{color:#c0c8d4;line-height:1.5}.line{display:flex;justify-content:space-between;gap:12px;border-top:1px solid #303847;padding:12px 0;flex-wrap:wrap}.badge{font-size:13px;color:#fda4af}button.secondary{background:#293140}a{color:#fda4af}</style>
<main><header><div class="mark">DP</div><div><h1>DashPilot Web Companion</h1><span class="badge">Cuenta · solo lectura</span></div></header>
<section id="pair"><h2>Vincular desde Android</h2><p>En Mi Cuenta, genera un código temporal. Dura 5 minutos y solo puede usarse una vez. No introduzcas contraseña ni clave de administración.</p><label for="code">Código de vinculación</label><input id="code" autocomplete="off" maxlength="48" spellcheck="false"><button id="connect">Vincular</button></section>
<section id="account" hidden><h2>Membresía actual</h2><div id="membership"></div><h2>Últimos pagos registrados</h2><p>Importes registrados en USD; no son facturas ni ingresos de conducción.</p><div id="payments"></div><button id="refresh" class="secondary">Actualizar</button> <button id="csv" class="secondary">Exportar últimos pagos CSV</button> <button id="logout" class="secondary">Cerrar vinculación</button></section><p id="status" role="status" aria-live="polite"></p></main>
<script>
const e=id=>document.getElementById(id);let token="",busy=false,paymentRows=[];
async function call(path,body){const r=await fetch(path,{method:"POST",headers:{"Content-Type":"application/json",...(token?{Authorization:"Bearer "+token}:{})},body:JSON.stringify(body||{})});const d=await r.json();if(!r.ok||!d.ok){const x=new Error(d.error||"No disponible");x.status=r.status;throw x;}return d;}
function reset(){token="";paymentRows=[];e("account").hidden=true;e("pair").hidden=false;e("membership").replaceChildren();e("payments").replaceChildren();}
function line(box,left,right){const row=document.createElement("div"),a=document.createElement("span"),b=document.createElement("strong");row.className="line";a.textContent=left;b.textContent=right;row.append(a,b);box.appendChild(row);}
async function load(){const d=await call("/companion/read");e("membership").replaceChildren();e("payments").replaceChildren();line(e("membership"),"Plan",d.member.tier);line(e("membership"),"Acceso",d.member.active?"Activo":"Sin acceso");if(d.member.expiresAtMs)line(e("membership"),"Vence",new Date(d.member.expiresAtMs).toLocaleString());paymentRows=Array.isArray(d.payments)?d.payments:[];for(const p of paymentRows)line(e("payments"),p.plan_id+" · "+new Date(p.created_at_ms).toLocaleDateString(),"$"+(Number(p.amount_cents)/100).toFixed(2));if(!d.payments.length)line(e("payments"),"Sin pagos registrados","");e("pair").hidden=true;e("account").hidden=false;}
async function run(fn){if(busy)return;busy=true;for(const b of document.querySelectorAll("button"))b.disabled=true;e("status").textContent="Procesando…";try{await fn();e("status").textContent="";}catch(x){if(x.status===401)reset();e("status").textContent=x.message||"Error";}finally{busy=false;for(const b of document.querySelectorAll("button"))b.disabled=false;}}
function csvCell(value){let v=String(value??"").replace(/[\\r\\n\\t]/g," ").trim();if(/^[=+@-]/.test(v))v="'"+v;return '"'+v.replace(/"/g,'""')+'"';}
e("csv").onclick=()=>{if(!token||!paymentRows.length)return;const data=["fecha_utc,plan,nivel,importe_usd,duracion_horas"];for(const p of paymentRows)data.push([new Date(p.created_at_ms).toISOString(),p.plan_id,p.tier,(Number(p.amount_cents)/100).toFixed(2),p.duration_hours].map(csvCell).join(","));const uri=URL.createObjectURL(new Blob([data.join("\\n")],{type:"text/csv;charset=utf-8"}));const a=document.createElement("a");a.href=uri;a.download="dashpilot_pagos.csv";document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(uri),1000);};
e("connect").onclick=()=>run(async()=>{const code=e("code").value.replace(/\\s+/g,"").toLowerCase();e("code").value="";const d=await call("/companion/exchange",{code});token=d.token;await load();});e("refresh").onclick=()=>run(load);e("logout").onclick=()=>run(async()=>{try{await call("/companion/logout");}finally{reset();}});window.addEventListener("pagehide",()=>{reset();e("code").value="";});
</script></html>`;
return { commercialRoute213, recordCheckout213, purgeCompanion213, maintenance213 };
})();
// END COMMERCIAL213 EMBEDDED
/**
 * Cloudflare Worker PRO v2 para DashPilotAuto
 * Incluye: ID de Usuario, 2 Admins Principales, 16 Rangos, Niveles y Diamantes,
 * Bloqueo Temporal/Permanente, Edición de Anuncios/Banners y Referidos.
 */
const PRICE_MAP = {
  basic_hourly:  { tier: "basic", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 99,   badge: "",            name: "DashPilotAuto Básico - 1 Hora" },
  basic_daily:   { tier: "basic", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 199,  badge: "",            name: "DashPilotAuto Básico - 1 Día" },
  basic_weekly:  { tier: "basic", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 299,  badge: "",            name: "DashPilotAuto Básico - Semanal" },
  basic_monthly: { tier: "basic", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 399,  badge: "Popular",     name: "DashPilotAuto Básico - Mensual" },
  basic_annual:  { tier: "basic", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 499,  badge: "Ahorra 30%",  name: "DashPilotAuto Básico - Anual" },

  pro_hourly:    { tier: "pro",   duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 149,  badge: "",            name: "DashPilotAuto PRO - 1 Hora" },
  pro_daily:     { tier: "pro",   duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 249,  badge: "",            name: "DashPilotAuto PRO - 1 Día" },
  pro_weekly:    { tier: "pro",   duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 349,  badge: "",            name: "DashPilotAuto PRO - Semanal" },
  pro_monthly:   { tier: "pro",   duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 449,  badge: "Más vendido", name: "DashPilotAuto PRO - Mensual" },
  pro_annual:    { tier: "pro",   duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 549,  badge: "Ahorra 33%",  name: "DashPilotAuto PRO - Anual" },

  elite_hourly:  { tier: "elite", duration: "hourly",  durationHours: 1,    label: "Por Hora", amountCents: 299,  badge: "",            name: "DashPilotAuto Élite - 1 Hora" },
  elite_daily:   { tier: "elite", duration: "daily",   durationHours: 24,   label: "Por Día",  amountCents: 399,  badge: "",            name: "DashPilotAuto Élite - 1 Día" },
  elite_weekly:  { tier: "elite", duration: "weekly",  durationHours: 168,  label: "Semanal",  amountCents: 499,  badge: "",            name: "DashPilotAuto Élite - Semanal" },
  elite_monthly: { tier: "elite", duration: "monthly", durationHours: 720,  label: "Mensual",  amountCents: 599,  badge: "Full",        name: "DashPilotAuto Élite - Mensual" },
  elite_annual:  { tier: "elite", duration: "annual",  durationHours: 8760, label: "Anual",    amountCents: 1099, badge: "Mejor valor", name: "DashPilotAuto Élite - Anual" }
};

const RANKS_16 = [
  "Bronce", "Plata", "Oro", "Platino",
  "Jade", "Esmeralda", "Zafiro", "Rubí",
  "Amatista", "Topacio", "Cian", "Rosa",
  "Dorado", "Obsidiana", "Solar", "Cósmico"
];

const RANK_LEVELS_16 = [1, 3, 6, 10, 15, 20, 28, 36, 45, 55, 68, 82, 100, 125, 155, 190];

function rankForLevel(level) {
  const lv = Math.max(1, Number(level || 1));
  let idx = 0;
  for (let i = 0; i < RANK_LEVELS_16.length; i++) {
    if (lv >= RANK_LEVELS_16[i]) idx = i;
  }
  return RANKS_16[idx];
}


function computeProgressionFromXp(totalXp) {
  let remaining = Math.max(0, Math.floor(Number(totalXp || 0)));
  let level = 1;
  let need = 200;
  while (remaining >= need) {
    remaining -= need;
    level += 1;
    need = 200 + (level - 1) * 50;
  }
  return { level, xpInLevel: remaining, xpForNext: need, rankTier: rankForLevel(level) };
}

function computeRankTier(xp, earnings) {
  const score = Number(xp || 0) + Math.floor(Number(earnings || 0));
  const thresholds = [0, 150, 350, 600, 900, 1300, 1800, 2400, 3100, 4000, 5000, 6200, 7600, 9200, 11000, 13500];
  let idx = 0;
  for (let i = 0; i < thresholds.length; i++) {
    if (score >= thresholds[i]) idx = i;
  }
  return RANKS_16[idx];
}

function generateReferralCode(seed) {
  const prefix = (seed || "DP").replace(/[^a-zA-Z0-9]/g, "").slice(0, 3).toUpperCase() || "DP";
  const rand = Math.random().toString(36).substring(2, 6).toUpperCase();
  return `DP-${prefix}${rand}`;
}


function generateSessionToken() {
  return "st_" + crypto.randomUUID();
}

function generateOtpCode() {
  const buf = new Uint32Array(1);
  do { crypto.getRandomValues(buf); } while (buf[0] >= 4294800000);
  return String(100000 + buf[0] % 900000);
}

function generateUsername() {
  const num = Math.floor(1000 + Math.random() * 9000);
  return `DP-${num}`;
}

async function legacyPasswordHash(password) {
  return hexBytes(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode("dp_salt_v1::"+password))));
}
const PASSWORD_ITERATIONS = 100000;
async function derivePassword(password,salt,iterations) {
  const key=await crypto.subtle.importKey("raw",new TextEncoder().encode(password),"PBKDF2",false,["deriveBits"]);
  return hexBytes(new Uint8Array(await crypto.subtle.deriveBits({name:"PBKDF2",hash:"SHA-256",salt,iterations},key,256)));
}
async function hashPassword(password) {
  if(typeof password!=="string" || password.length>1024) throw Error("Invalid password");
  const salt=crypto.getRandomValues(new Uint8Array(16));
  return "pbkdf2-sha256$"+PASSWORD_ITERATIONS+"$"+hexBytes(salt)+"$"+await derivePassword(password,salt,PASSWORD_ITERATIONS);
}
function equalDigest(a,b) {
  if(typeof a!=="string"||typeof b!=="string"||a.length!==b.length)return false;
  let diff=0;for(let i=0;i<a.length;i++)diff|=a.charCodeAt(i)^b.charCodeAt(i);
  return diff===0;
}
async function verifyPassword(password,stored) {
  if(typeof password!=="string"||password.length>1024||typeof stored!=="string")return false;
  if(/^[a-f0-9]{64}$/.test(stored))return equalDigest(await legacyPasswordHash(password),stored);
  const m=/^pbkdf2-sha256\$(100000)\$([a-f0-9]{32})\$([a-f0-9]{64})$/.exec(stored);
  if(!m)return false;
  return equalDigest(await derivePassword(password,Uint8Array.from(m[2].match(/../g),x=>parseInt(x,16)),Number(m[1])),m[3]);
}
function sessionHeader(request) {
  const m=/^Bearer ([^\s]{1,512})$/.exec(request.headers.get("Authorization")||"");
  return m?m[1]:"";
}
async function sessionUser(request,env) {
  const token=sessionHeader(request);
  if(!token)return null;
  return await env.DB.prepare("SELECT * FROM users WHERE session_token=? AND session_token<>'' AND is_blocked=0 AND COALESCE(blocked_until_ms,0)<=?").bind(token,Date.now()).first();
}
function compatibleIdentity(user,body) {
  return user && (!body.email || String(body.email).trim().toLowerCase()===String(user.email).toLowerCase()) &&
    (!body.username || String(body.username).trim().toUpperCase()===String(user.username).toUpperCase()) &&
    (!body.deviceId || String(body.deviceId)===String(user.device_id));
}
async function reserveAuthAttempt(request,env,action,limit) {
  const ip=request.headers.get("CF-Connecting-IP")||"local";
  const slot=Math.floor(Date.now()/900000);
  const key=await legacyPasswordHash(action+":"+ip);
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS dp_auth_limits (bucket TEXT PRIMARY KEY,slot INTEGER NOT NULL,attempts INTEGER NOT NULL)").run();
  const r=await env.DB.prepare("INSERT INTO dp_auth_limits(bucket,slot,attempts) VALUES(?,?,1) ON CONFLICT(bucket) DO UPDATE SET slot=excluded.slot,attempts=CASE WHEN dp_auth_limits.slot<>excluded.slot THEN 1 ELSE dp_auth_limits.attempts+1 END WHERE dp_auth_limits.slot<>excluded.slot OR dp_auth_limits.attempts<?").bind(key,slot,limit).run();
  if (Math.random()<0.01) await env.DB.prepare("DELETE FROM dp_auth_limits WHERE slot<?").bind(slot-96).run();
  return r.meta?.changes===1;
}
async function ensureTrialClaims(db) {
  await db.prepare("CREATE TABLE IF NOT EXISTS dp_trial_claims(device_id TEXT PRIMARY KEY,user_id INTEGER UNIQUE NOT NULL,claim TEXT NOT NULL,expires_at_ms INTEGER NOT NULL)").run();
}
function licenseFromAccount(user, isTrial=false, extraUsed=false) {
  const now=Date.now(),blocked=!!user.is_blocked||Number(user.blocked_until_ms||0)>now;
  const expiry=Number(user.expires_at_ms||0);
  const active=!blocked&&(user.role==="admin"||(["basic","pro","elite"].includes(user.tier)&&expiry>now));
  return {active,tier:active?(user.role==="admin"?"elite":user.tier):"none",expiresAtMs:active?(user.role==="admin"?now+3650*86400000:expiry):0,
    trialUsed:!!user.trial_used||extraUsed,isTrial:active&&isTrial};
}
async function accountTrialInfo(env,user,deviceId,record) {
  let claim=null,other=null;
  try {
    await ensureTrialClaims(env.DB);
    claim=await env.DB.prepare("SELECT user_id,expires_at_ms FROM dp_trial_claims WHERE user_id=?").bind(user.id).first();
    other=await env.DB.prepare("SELECT user_id FROM dp_trial_claims WHERE device_id=?").bind(deviceId).first();
  } catch (_) { /* current D1 membership remains authoritative */ }
  const legacyTrial=record?.isTrial===true&&Number(record.expiresAtMs)===Number(user.expires_at_ms)&&!!user.trial_used;
  return licenseFromAccount(user,!!(claim&&Number(claim.expires_at_ms)===Number(user.expires_at_ms))||legacyTrial,
    !!record?.trialUsed||!!other);
}
async function rememberDevice(env,user,deviceId) {
  if(!deviceId)return;
  await env.DB.prepare("CREATE TABLE IF NOT EXISTS dp_device_history (user_id INTEGER NOT NULL,device_key TEXT NOT NULL,suffix TEXT NOT NULL,first_seen_ms INTEGER NOT NULL,last_seen_ms INTEGER NOT NULL,PRIMARY KEY(user_id,device_key))").run();
  const key=await legacyPasswordHash(String(user.id)+":"+deviceId);
  const now=Date.now();
  await env.DB.prepare("INSERT INTO dp_device_history(user_id,device_key,suffix,first_seen_ms,last_seen_ms) VALUES(?,?,?,?,?) ON CONFLICT(user_id,device_key) DO UPDATE SET last_seen_ms=excluded.last_seen_ms").bind(user.id,key,String(deviceId).slice(-8),now,now).run();
}

function isAdmin(request, env) {
  const expected = String(env.ADMIN_KEY || "").trim();
  if (!expected) return false;
  const headerKey = (request.headers.get("x-admin-key") || "").trim();
  const authHeader = (request.headers.get("authorization") || "").trim();
  const bearerKey = authHeader.toLowerCase().startsWith("bearer ")
    ? authHeader.slice(7).trim()
    : "";
  const candidate = headerKey || bearerKey;
  return Boolean(candidate && candidate === expected);
}

async function getConfigMap(env) {
  const map = {
    referral_reward_hours: "24",
    login_banner_title: "Bienvenido a DashPilotAuto PRO",
    login_banner_text: "Activa tu prueba de 3 días gratis o usa un código de referido."
  };
  if (!env.DB) return map;
  const rows = (await env.DB.prepare("SELECT key, value FROM app_config").all()).results || [];
  for (const r of rows) map[r.key] = r.value;
  return map;
}

async function syncKvAndDb(env, { deviceId, email, tier, expiresAtMs, trialUsed, isTrial, isBlocked, blockedUntilMs = 0 }) {
  const tempBlocked = Number(blockedUntilMs || 0) > Date.now();
  const effectiveBlocked = Boolean(isBlocked) || tempBlocked;
  if (deviceId) {
    await env.LICENSES_KV.put(`dev:${deviceId}`, JSON.stringify({
      tier: effectiveBlocked ? "none" : tier,
      expiresAtMs: effectiveBlocked ? 0 : expiresAtMs,
      trialUsed: !!trialUsed,
      isTrial: !!isTrial,
      blocked: effectiveBlocked,
      blockedUntilMs: Number(blockedUntilMs || 0)
    }));
  }
  if (env.DB) {
    if (email) {
      await env.DB.prepare(
        `UPDATE users SET tier=?, expires_at_ms=?, trial_used=?, is_blocked=?, blocked_until_ms=? WHERE email=?`
      ).bind(tier, expiresAtMs, trialUsed ? 1 : 0, isBlocked ? 1 : 0, Number(blockedUntilMs || 0), email.toLowerCase()).run();
    } else if (deviceId) {
      await env.DB.prepare(
        `UPDATE users SET tier=?, expires_at_ms=?, trial_used=?, is_blocked=?, blocked_until_ms=? WHERE device_id=?`
      ).bind(tier, expiresAtMs, trialUsed ? 1 : 0, isBlocked ? 1 : 0, Number(blockedUntilMs || 0), deviceId).run();
    }
  }
}

const STAFF_HTML = `<!doctype html><html lang="es"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>DashPilotAuto | Personal</title><style>
body{background:#10151d;color:#e6edf6;font:15px system-ui;margin:0}main{max-width:960px;margin:auto;padding:28px}section{background:#192330;padding:20px;border-radius:14px;margin:16px 0}button,input,textarea{font:inherit;padding:12px;border-radius:8px;margin:4px;background:#243447;color:white;border:1px solid #405268}button{background:#a52335;cursor:pointer}pre{white-space:pre-wrap;overflow-wrap:anywhere}label{display:block}a{color:#fca5a5}</style><main><h1>DashPilotAuto · Portal de personal</h1><section><label>Clave del rol</label><input id="key" type="password" autocomplete="off"><button id="login">Conectar</button><button id="logout">Salir</button><p id="status" role="status"></p></section><section id="actions" hidden><h2>Operaciones autorizadas</h2><div id="buttons"></div><div id="reply" hidden><label>ID del ticket</label><input id="ticket" type="number" min="1"><label>Respuesta</label><textarea id="message"></textarea><button id="send">Responder</button></div><pre id="result"></pre></section></main><script>
const e=id=>document.getElementById(id);let key="";
async function call(path,body){const r=await fetch(path,{method:body===undefined?"GET":"POST",headers:{"x-admin-key":key,"Content-Type":"application/json"},body:body===undefined?undefined:JSON.stringify(body),cache:"no-store"});const d=await r.json();if(!r.ok)throw Error(d.error||"Error");return d}
async function run(path,body){try{e("result").textContent=JSON.stringify(await call(path,body),null,2)}catch(err){e("status").textContent=err.message}}
e("login").onclick=async()=>{try{key=e("key").value;e("key").value="";const a=await call("/admin/access");e("status").textContent="Rol: "+a.role;e("actions").hidden=false;e("buttons").replaceChildren();const actions=a.permissions==="all"?["/admin/health-pro","/admin/finance-summary","/admin/tickets","/admin/activity-pro"]:a.permissions.GET;for(const path of actions){const b=document.createElement("button");b.textContent=path.split("/").pop();b.onclick=()=>run(path);e("buttons").append(b)}e("reply").hidden=!(a.role==="support"||a.role==="owner")}catch(err){key="";e("status").textContent=err.message;e("actions").hidden=true}};
e("logout").onclick=()=>{key="";e("result").textContent="";e("actions").hidden=true;e("status").textContent="Sesión cerrada"};
e("send").onclick=()=>{if(confirm("¿Responder al ticket?"))run("/admin/reply-ticket",{id:Number(e("ticket").value),reply:e("message").value,status:"answered"})};
</script></html>`;

const ADMIN_ICON_SVG = '<svg width="512" height="512" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg"><rect width="108" height="108" fill="#B91C1C"/><path d="M26,34h36c13,0 21,8 21,20s-8,20 -21,20H26V34zM39,45v18h22c5.5,0 9,-3.5 9,-9s-3.5,-9 -9,-9H39z" fill="#FFFFFF"/><path d="M26,81h56v7H26z" fill="#FACC15"/></svg>';
const ADMIN_ICON_192_B64 = "iVBORw0KGgoAAAANSUhEUgAAAMAAAADACAIAAADdvvtQAAACF0lEQVR42u3cwQ2DMBBEUZrIjf57SA+piAu0gCJZMLPP+g2s9YgSDNm++y793WYLBJAAEkACSAJIAAkgASQBJIAEkACSABJAAkgASQAJIAEkgASQBJAAEkACSAJIAAkgASQBJIAEkACSABJAAkgACSAJIAEkgASQBJAAEkACSAJIAAkgASQBJIAEkACSABJAAkgACaBHOysWQABRBRBJAJEEEED9jABiCCCMABoOKNcQQBgBxBBAAIUaAoghgBgCCKBQQwAxBBBAAAEUaggghgACCCCAQg21ASq+DAAaAWipJIAGAVrBCKBxgOoNARTGCKChgFoHBMiAAOWcHPXNCFDemAABBBBAAAEUOilAAPWMCRBAAAEEEEAAAQQQQAABBBBAAAEEkBuJAPn4AQgggAACCCAPlNlcAwJkQIC81gOQFwsBAogegILoADQF0LlsvfO7nT+YilkAAVT46xIggACiByCAQk/3AAIIIHoAAij08VyA6AGIHoAAStQDED0AoQMQQKF6AEIHIHoAGgiogA5A3ADEDUBlgIqtvB2QABJAEkACSAAJIAkgASSABJAEkFoBHb+PbgYQQAABBBBAAAEEEEAAAQQQQAABBBBAAAkggAACCCCHqQJIAAkgCSABJIAEkASQABJAAkgASQAJIAEkgCSABJAAEkASQAJIAAkgCSABJIAEkACyCwJIAAkgASQBJIAU0gU0DndmFrH+CwAAAABJRU5ErkJggg==";
const ADMIN_ICON_512_B64 = "iVBORw0KGgoAAAANSUhEUgAAAgAAAAIACAIAAAB7GkOtAAAJG0lEQVR42u3Zuw2tUAwAQZogo/8e6IGKSEDkpEjIO9ZUcLHPvs+ybxsAQYufAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAEAA/AoAAgCAAAAgAAAIAAACAIAAACAAAAgAAAIAgAAAIAAACAAAAgCAAAAgAAAIAAACAIAAACAAAAgAAAIAgAAAIAAAAgCAAAAgAAAIAAACAIAAACAAAAgAAAIAgAAAIAAACAAAAgCAAAAgAAAIAAACAIAAACAAAAgAAAIAgAAAIAAAAuBXABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAH7tMuZtnAYCIADGCAMCIADG6AECIADGiAECIADGKAECIADGKAECIADGKAECIADGyAACIADGKAECIADGuD4EQACMDIAACICRAQQAATAygAAgAEYDEAAEwMgAAoAAGBlAABAAowEIAAJgZAABQACMBiAACIDRAAQAATAygAAgAEYDEAABMEYDEAABMEYDEAABMEYDEAABMEYDEAABMEYDEAABMEYGEAABMEYDEAABMEYAEAABMEYDEAABMEYDEAABMEYDEAABMEYDEAABMEYDBMCvIADGaIAAIADGaIAAIADGCIAAIADGaIAAIADGaIAAIADGaIAAIADGCIAAIADGaIAAIADGaIAAIABGABAAvAhGAxAAATBGABAAATBGAxAAATBGAxAAATBGABAAATBGAxAAATBGABAAAXC9vr4tQgA8AU7XPtgiBMDBO127YZEQAEfubm2IRUIAnLe7tSp2CQFw1Y7WwtglBMA9O1o7Y5cEAMfsaG2OdRIAnLGLtTzWSQBwwy7WCtkoAUAAfD5bZKMEAAHAItkoAUAAsEuWSgAQAKyTpRIABAAbZakEAAHAUtkrAUAAsFf2SgAcqkPFXtkrAXCoDhWr5fMJgCt1pSS3y4cTACfqShEABMCJulJKC+arCYD7dKVEd8wnEwDH6UrxlwAEwHE6UfwlAAFwmU4UAUAAXKYTZeym+V4C4CydKAKAADhLJ4p/BUIAnKX7xF8CEAA36T4RAATATbpPBAABcJPukwH75mMJgIN0nwgAAuAg3ScCgAA4SPeJACAADtJ94v+BEQAH6TgRAATAQTpO/CsQAuAaHScCgAC4RseJACAArtFxWjk7hgC4Rsdp5ewYAuAaHaeVs2MCgGt0nFbOjgkArtFxWjk7JgAIgOO0cnZMABAA387K2TEBQACwb3ZMABAA7JsdEwAEAPtmwQQAAcC+WTABQACwbxZMABAA7JsFEwAHKQBYNgsmAG7SfWLZLJgAuEn3iQAgAG7SfZLbNJ9MAJyl+8Qf/xEAZ+lEEQAEwFk6Ufz7DwLgMp0oAoAAuEwnypQd89UEwHE6UfzxHwFwnK4Uf/xHANynK2X2dvlwAuBEXSkCgAA4UVeK1UIAXKkrxV4hAA7VoWKvEACH6lAZsVT2SgDcqkPF648AOFe3Sub1t1QC4GLdKtHX31IJgKN1q3j9EQB361zJvP42SgCcrnMl+vrbKAFwvc6V4tNvnQTADbtYoq+/dRIAZ+xiKT79dkkAHLOjJfr62yUBcM+OluLTb5cEwFU7WorvvkUSAOftbok+/RZJABy5uyX36NsiAUAAfP362AEB8AQY4/VHAATAGAFAAATAGK8/AiAAxggAAiAAxnj9EQABMMbrjwAIgDECgAAIgDFefwRAAIwRAARAAIzx+iMAAmCM1x8BEABjBAABEABjvP4C4FcQAGO8/gKAABjj9RcABMAYARAABMAYr78AIADGeP0FAAEwxusvAAiA8fojAAiA8fojAAiA8fojAAiA8fojAHg1jAAgAAJgjNcfARAAYzz9CIAAGOP1RwAEwBivPwIgAMZ4/REAATDG648ACIAxXn8EQACM8fojAAJgjKcfARAAY7z+CIAAGOP1RwAEwBhPPwIgAMZ4/QUAATCefgQAATCefgQAATBefwQAATCefgQAATCefgQAATCefgQAATCefgQAATDefQQAATCefgQAATDefQRAAIzx7iMAAmCMdx8BEABjPPoIgAAY48VHAATAeOhBAAAQAAAEAAABAEAAABAAAAQAAAEAEAC/AoAAACAAAAgAAAIAgAAAIAAACAAAAgCAAAAgAAAIAAACAIAAACAAAAgAAAIAgAAAIAAACAAAAgCAAAAgAAAIAIAAACAAfOk8VuCV90EABAAEAAEQABAABEAAQAAQAAEAAUAABAAEAAEQABAABEAAQAAQAAEAAUAABAAEAAEQABAABEAAQAAEAAEAARAABAAEQAAQABAAAUAAQAAEAAEAARAABAAEQAAQABAAAUAAQAAEAAEAARAABAAEQAAEABAAARAAQAAEQABAABAAAQABQAAEAAQAARAAEAAEQABAABAAAQABQAAEAAQAARAAEAAEQABAABAAAAQAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAQAAAEAAABAAAAQBAAAAQAAAEAAABAEAAABAAAAQAAAEAEAA/AYAAACAAAAgAAAIAgAAAIAAACAAAAgCAAAAgAAAIAAACAIAAACAAAAgAAAIAgAAAIAAACAAAAgCAAAAgAAA8bhXBuIzJ0vTeAAAAAElFTkSuQmCC";
const ADMIN_SW_JS = [
  'const CACHE_NAME = "dp-admin-static-v1";',
  'const STATIC_URLS = ["/admin/manifest.webmanifest", "/admin/icon.svg", "/admin/icon-192.png", "/admin/icon-512.png"];',
  'const OFFLINE_HTML = "<!doctype html><html lang=\'es\'><meta charset=\'utf-8\'><meta name=\'viewport\' content=\'width=device-width,initial-scale=1\'><title>DP Admin - Sin conexion</title><body style=\'background:#121317;color:#f8fafc;font-family:system-ui;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;padding:24px;text-align:center\'><div><h2 style=\'margin:0 0 8px\'>Sin conexion</h2><p style=\'color:#b3b5bf;margin:0 0 18px\'>Conecta tu telefono a internet para abrir el panel administrador.</p><button onclick=\'location.reload()\' style=\'background:#b91c1c;color:#fff;border:none;padding:12px 20px;border-radius:10px;font-weight:700\'>Reintentar</button></div></body></html>";',
  'self.addEventListener("install", function(e) { e.waitUntil(caches.open(CACHE_NAME).then(function(c) { return Promise.allSettled(STATIC_URLS.map(function(u) { return c.add(u); })); }).then(function() { return self.skipWaiting(); })); });',
  'self.addEventListener("activate", function(e) { e.waitUntil(caches.keys().then(function(keys) { return Promise.all(keys.filter(function(k) { return k.indexOf("dp-admin-static-") === 0 && k !== CACHE_NAME; }).map(function(k) { return caches.delete(k); })); }).then(function() { return self.clients.claim(); })); });',
  'self.addEventListener("fetch", function(e) {',
  '  if (e.request.method !== "GET") return;',
  '  var u = new URL(e.request.url);',
  '  if (u.origin !== self.location.origin) return;',
  '  if (u.pathname === "/admin" && e.request.mode === "navigate") {',
  '    e.respondWith(fetch(e.request).catch(function() { return new Response(OFFLINE_HTML, { status: 503, headers: { "Content-Type": "text/html; charset=utf-8" } }); }));',
  '    return;',
  '  }',
  '  if (STATIC_URLS.indexOf(u.pathname) !== -1) {',
  '    e.respondWith(caches.match(e.request).then(function(hit) { return hit || fetch(e.request).then(function(res) { if (res && res.ok) { var cp = res.clone(); caches.open(CACHE_NAME).then(function(c) { c.put(e.request, cp); }); } return res; }); }));',
  '  }',
  '});'
].join("\n");
function b64ToBytes(b64) {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

const ADMIN_HTML = `<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#b91c1c">
<meta name="mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-capable" content="yes">
<meta name="apple-mobile-web-app-status-bar-style" content="black-translucent">
<meta name="apple-mobile-web-app-title" content="DP Admin">
<link rel="manifest" href="/admin/manifest.webmanifest">
<link rel="icon" type="image/svg+xml" href="/admin/icon.svg">
<link rel="icon" type="image/png" sizes="192x192" href="/admin/icon-192.png">
<link rel="apple-touch-icon" sizes="192x192" href="/admin/icon-192.png">
<title>DashPilotAuto — Panel Admin PRO v3</title>
<style>
  :root{
    --bg:#040814;--bg2:#091124;--card:rgba(15,23,42,.78);--card2:rgba(19,31,56,.85);
    --border:rgba(148,163,184,.16);--border-glow:rgba(56,189,248,.42);
    --accent:#22c55e;--blue:#38bdf8;--purple:#a78bfa;--amber:#f59e0b;--red:#ef4444;
    --text:#f8fafc;--muted:#94a3b8;
  }
  *{box-sizing:border-box}
  html,body{margin:0;padding:0;min-height:100vh;font-family:Inter,system-ui,-apple-system,sans-serif;color:var(--text);background:var(--bg);overflow-x:hidden}
  body::before{
    content:"";position:fixed;inset:-20%;z-index:-1;pointer-events:none;
    background:
      radial-gradient(circle at 15% 15%,rgba(34,197,94,.16),transparent 42%),
      radial-gradient(circle at 85% 20%,rgba(56,189,248,.16),transparent 45%),
      radial-gradient(circle at 50% 90%,rgba(167,139,250,.12),transparent 45%);
    animation:aurora 14s ease-in-out infinite alternate;
  }
  @keyframes aurora{0%{transform:translate3d(0,0,0) scale(1)}100%{transform:translate3d(1.5%,-1.5%,0) scale(1.04)}}
  @keyframes fadeUp{from{opacity:0;transform:translateY(10px)}to{opacity:1;transform:translateY(0)}}
  @keyframes pulseDot{0%,100%{box-shadow:0 0 0 0 rgba(34,197,94,.65)}50%{box-shadow:0 0 0 7px rgba(34,197,94,0)}}

  /* LOGIN GATE */
  .login-gate{min-height:100vh;display:flex;align-items:center;justify-content:center;padding:24px}
  .login-box{
    width:100%;max-width:430px;background:rgba(11,18,36,.86);backdrop-filter:blur(22px);
    border:1px solid rgba(56,189,248,.28);border-radius:26px;padding:34px 28px;
    box-shadow:0 24px 70px rgba(0,0,0,.6),0 0 40px rgba(56,189,248,.10);
    animation:fadeUp .45s ease;text-align:center;
  }
  .brand-logo{
    width:68px;height:68px;margin:0 auto 14px;border-radius:20px;
    background:linear-gradient(135deg,#0f172a,#1e293b);
    border:1px solid rgba(56,189,248,.45);display:grid;place-items:center;
    box-shadow:0 10px 30px rgba(56,189,248,.22);
  }
  .login-box h1{margin:0 0 6px;font-size:24px;font-weight:800;background:linear-gradient(90deg,#4ade80,#38bdf8);-webkit-background-clip:text;-webkit-text-fill-color:transparent}
  .login-sub{color:var(--muted);font-size:13px;margin:0 0 22px}
  .key-wrap{position:relative;display:flex;align-items:center;margin-bottom:12px}
  .key-wrap input{width:100%;padding:13px 44px 13px 14px;border-radius:13px;font-size:14px;background:#060c1a;border:1px solid rgba(148,163,184,.25)}
  .key-wrap input:focus{outline:none;border-color:var(--blue);box-shadow:0 0 0 3px rgba(56,189,248,.18)}
  .eye-btn{position:absolute;right:8px;background:transparent;color:var(--muted);padding:6px;border:none;cursor:pointer;font-size:15px}
  .login-btn{
    width:100%;padding:13px;border-radius:13px;font-size:14px;font-weight:800;border:none;cursor:pointer;
    background:linear-gradient(90deg,#22c55e,#38bdf8);color:#03131c;
    box-shadow:0 10px 25px rgba(34,197,94,.25);transition:transform .15s,filter .15s;
  }
  .login-btn:hover{transform:translateY(-1px);filter:brightness(1.06)}
  .sec-pill{display:inline-flex;align-items:center;gap:7px;margin-top:18px;padding:6px 12px;border-radius:999px;background:rgba(34,197,94,.10);border:1px solid rgba(34,197,94,.28);color:#86efac;font-size:11px;font-weight:700}

  /* APP SHELL */
  .app-shell{display:none;min-height:100vh}
  .app-shell.visible{display:flex}
  .sidebar{
    width:258px;flex-shrink:0;background:rgba(8,14,28,.92);backdrop-filter:blur(18px);
    border-right:1px solid var(--border);padding:20px 14px;display:flex;flex-direction:column;
    position:sticky;top:0;height:100vh;overflow-y:auto;
  }
  .sb-brand{display:flex;align-items:center;gap:12px;padding:6px 8px 18px;border-bottom:1px solid var(--border);margin-bottom:14px}
  .sb-logo{width:40px;height:40px;border-radius:12px;background:linear-gradient(135deg,#0f172a,#1e293b);border:1px solid rgba(56,189,248,.45);display:grid;place-items:center;flex-shrink:0}
  .sb-title{font-weight:800;font-size:15px;letter-spacing:-.01em}
  .sb-ver{font-size:11px;color:var(--blue);font-weight:700}
  .tabs{display:flex;flex-direction:column;gap:5px;flex:1}
  .tab{
    display:flex;align-items:center;gap:10px;padding:11px 13px;border-radius:12px;
    background:transparent;border:1px solid transparent;color:var(--muted);
    cursor:pointer;font-weight:600;font-size:13px;transition:all .16s ease;text-align:left;
  }
  .tab svg{width:17px;height:17px;flex-shrink:0;opacity:.85}
  .tab:hover{background:rgba(56,189,248,.08);color:var(--text);border-color:rgba(56,189,248,.16)}
  .tab.active{
    background:linear-gradient(90deg,rgba(56,189,248,.20),rgba(34,197,94,.16));
    color:#fff;border-color:rgba(56,189,248,.42);font-weight:700;
    box-shadow:0 6px 18px rgba(0,0,0,.22);
  }
  .sb-footer{padding-top:14px;border-top:1px solid var(--border);display:flex;flex-direction:column;gap:8px}

  .main-area{flex:1;min-width:0;padding:20px 24px 40px;max-width:1420px;margin:0 auto;width:100%}
  .topbar{
    display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:12px;
    background:var(--card);backdrop-filter:blur(16px);border:1px solid var(--border);
    border-radius:18px;padding:14px 18px;margin-bottom:18px;
  }
  .live-pill{display:inline-flex;align-items:center;gap:8px;font-size:12px;font-weight:700;color:#86efac;background:rgba(34,197,94,.12);padding:6px 12px;border-radius:999px;border:1px solid rgba(34,197,94,.3)}
  .live-dot{width:8px;height:8px;border-radius:50%;background:#22c55e;animation:pulseDot 2s infinite}

  /* CARDS & CONTROLS */
  .card{
    background:var(--card);backdrop-filter:blur(16px);border:1px solid var(--border);
    border-radius:18px;padding:20px;margin-bottom:16px;
    box-shadow:0 12px 32px rgba(0,0,0,.32);transition:border-color .2s;
  }
  .card:hover{border-color:rgba(148,163,184,.26)}
  h1{margin:0;font-size:20px}
  h2{margin:0 0 14px;font-size:16px;font-weight:700;color:#f1f5f9;display:flex;align-items:center;gap:8px}
  .row{display:flex;gap:10px;flex-wrap:wrap;align-items:center}
  input,select,textarea,button{padding:10px 12px;border-radius:11px;border:1px solid rgba(148,163,184,.22);background:#070e1d;color:#fff;font-size:13px;transition:all .15s}
  input:focus,select:focus,textarea:focus{outline:none;border-color:var(--blue);box-shadow:0 0 0 3px rgba(56,189,248,.16)}
  button{background:linear-gradient(135deg,#22c55e,#16a34a);color:#04200e;font-weight:800;border:none;cursor:pointer}
  button:hover{filter:brightness(1.08);transform:translateY(-1px)}
  button.blue{background:linear-gradient(135deg,#38bdf8,#0284c7);color:#03131c}
  button.amber{background:linear-gradient(135deg,#fbbf24,#d97706);color:#1f1300}
  button.red{background:linear-gradient(135deg,#ef4444,#b91c1c);color:#fff}
  button.gray{background:#1e293b;color:#e2e8f0;border:1px solid rgba(148,163,184,.2)}

  .stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(190px,1fr));gap:14px;margin-bottom:18px}
  .stat{
    background:var(--card2);border:1px solid var(--border);border-radius:16px;padding:16px 18px;
    position:relative;overflow:hidden;transition:transform .18s,border-color .18s;
  }
  .stat:hover{transform:translateY(-2px);border-color:var(--border-glow)}
  .stat span{font-size:12px;color:var(--muted);font-weight:600}
  .stat b{font-size:28px;display:block;margin-top:6px;background:linear-gradient(90deg,#4ade80,#38bdf8);-webkit-background-clip:text;-webkit-text-fill-color:transparent}

  table{width:100%;border-collapse:collapse;font-size:13px;margin-top:8px}
  th,td{padding:11px 9px;border-bottom:1px solid var(--border);text-align:left;vertical-align:middle}
  th{color:var(--muted);font-size:11px;text-transform:uppercase;letter-spacing:.06em;font-weight:700}
  tbody tr:hover{background:rgba(56,189,248,.04)}
  .badge{padding:3px 9px;border-radius:999px;font-size:11px;font-weight:800;display:inline-block}
  .ok{background:rgba(34,197,94,.18);color:#86efac;border:1px solid rgba(34,197,94,.3)}
  .off{background:rgba(239,68,68,.18);color:#fca5a5;border:1px solid rgba(239,68,68,.3)}
  .warn{background:rgba(245,158,11,.18);color:#fcd34d;border:1px solid rgba(245,158,11,.3)}
  .rank{background:rgba(56,189,248,.18);color:#93c5fd;border:1px solid rgba(56,189,248,.3)}
  .adm{background:rgba(167,139,250,.22);color:#ddd6fe;border:1px solid rgba(167,139,250,.35)}

  .modal-bg{position:fixed;inset:0;background:rgba(2,6,23,.82);backdrop-filter:blur(6px);display:none;align-items:center;justify-content:center;padding:16px;z-index:99}
  .modal{background:#0b1326;border:1px solid rgba(56,189,248,.32);border-radius:20px;padding:24px;width:100%;max-width:640px;max-height:92vh;overflow-y:auto;box-shadow:0 24px 70px rgba(0,0,0,.65);animation:fadeUp .22s ease}
  .grid2{display:grid;grid-template-columns:1fr 1fr;gap:12px}
  label{font-size:11px;color:var(--muted);display:block;margin-bottom:4px;font-weight:600}
  .section{display:none;animation:fadeUp .25s ease}
  .section.active{display:block}

  /* TOASTS */
  #toastBox{position:fixed;bottom:20px;right:20px;z-index:999;display:flex;flex-direction:column;gap:8px}
  .toast{padding:12px 16px;border-radius:12px;background:#0f172a;border:1px solid rgba(56,189,248,.4);color:#f8fafc;font-size:13px;font-weight:600;box-shadow:0 10px 30px rgba(0,0,0,.45);animation:fadeUp .2s ease}
  .toast.ok{border-color:rgba(34,197,94,.55);color:#86efac}
  .toast.err{border-color:rgba(239,68,68,.55);color:#fca5a5}

  @media(max-width:900px){
    .app-shell.visible{flex-direction:column}
    .sidebar{width:100%;height:auto;position:static;border-right:none;border-bottom:1px solid var(--border)}
    .tabs{flex-direction:row;flex-wrap:wrap}
    .main-area{padding:14px}
    .grid2{grid-template-columns:1fr}
  }
/* Identidad visual DashPilotAuto */
:root{--bg:#121317;--card:#1c1e24;--border:#353740;--muted:#b3b5bf;--accent:#ef4444}
body,.main-area{background:#121317}
.sidebar,.login-box,.modal{background:#191b21;border-color:#353740}
.brand-logo,.sb-logo{background:#b91c1c;border:none;box-shadow:none}
.login-btn,button:not(.gray):not(.blue):not(.amber):not(.tab):not(.eye-btn){background:#b91c1c;color:white;border-color:#dc2626}
button.blue{background:#343741;color:#fff;border:1px solid #50535c}
.tab{width:100%;text-align:left;background:transparent;color:#c6c8d0;border:1px solid transparent;box-shadow:none}
.tab.active{background:#451c23;border-color:#a52b37;color:#fff}
.card,.stat{background:#1c1e24;border-color:#353740;box-shadow:none}
.stats{grid-template-columns:repeat(auto-fit,minmax(140px,1fr))}
.topbar{gap:12px;flex-wrap:wrap}
input,select,textarea{background:#14161a;border-color:#454751;color:#fff}
button:focus-visible,input:focus-visible,select:focus-visible{outline:2px solid #fca5a5;outline-offset:3px}
button:disabled{opacity:.55;cursor:wait}
#syncStatus{font-size:12px;color:#c6c8d0}
#currentSection{font-size:22px;font-weight:800;margin:0;color:#fff}
.user-tools{display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin-bottom:12px}
.user-tools input{flex:1;min-width:180px!important}
.user-pager{display:flex;gap:10px;align-items:center;justify-content:flex-end;margin-top:12px;flex-wrap:wrap}
#userCount{margin-right:auto;color:var(--muted);font-size:13px}
.card h2{letter-spacing:0;font-size:17px;color:#f8fafc}
tbody tr:hover{background:#ffffff08}
@media(max-width:900px){.tab{width:auto;flex:1 1 130px}.stats{grid-template-columns:repeat(2,minmax(0,1fr))}.main-area{min-width:0;width:100%}.row{flex-wrap:wrap}.user-tools>*{max-width:100%}}
@media(prefers-reduced-motion:reduce){*,*::before,*::after{animation:none!important;transition:none!important}}

/* PWA Install Buttons (Desktop + Mobile) */
.install-btn{
  width:100%;margin-top:10px;padding:11px 14px;border-radius:12px;
  background:#1f2937!important;border:1px solid rgba(56,189,248,.45)!important;
  color:#e0f2fe!important;font-weight:700;font-size:13px;cursor:pointer;
}
.install-btn-sm{
  background:rgba(56,189,248,.16)!important;border:1px solid rgba(56,189,248,.48)!important;
  color:#e0f2fe!important;font-weight:700;font-size:12px;
}
.is-standalone .install-btn,.is-standalone .install-btn-sm,.is-standalone #mInstallTopBtn{display:none!important}

/* Elementos exclusivos de vista móvil (ocultos en escritorio) */
.m-topbar,.m-bottomnav,#drawerBackdrop,.sb-close,.m-desktop-btn{display:none}
.m-icon-btn{
  min-width:40px;min-height:40px;padding:0;border-radius:11px;
  background:#23262e!important;border:1px solid #3c404a!important;
  color:#f8fafc!important;font-size:17px;font-weight:800;display:inline-flex;align-items:center;justify-content:center;
}
.m-brand-logo{
  width:30px;height:30px;border-radius:9px;background:#b91c1c;
  display:grid;place-items:center;flex-shrink:0;
}
.m-title-wrap{flex:1;min-width:0}
.m-title{font-size:14px;font-weight:800;color:#fff;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.m-subtitle{font-size:10px;color:#b3b5bf;display:flex;align-items:center;gap:5px}
.m-status-dot{width:6px;height:6px;border-radius:50%;background:#22c55e;flex-shrink:0}
.m-bnav-btn{
  position:relative;background:transparent!important;border:none!important;
  color:#9ea3b0!important;padding:5px 2px!important;border-radius:10px;
  display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;
  font-size:10px!important;font-weight:700!important;min-height:48px;transform:none!important;
}
.m-bnav-btn .ico{font-size:17px;line-height:1.1}
.m-bnav-btn.active{color:#fff!important;background:rgba(185,28,28,.24)!important}
.m-badge{
  position:absolute;top:3px;right:calc(50% - 21px);min-width:16px;height:16px;padding:0 4px;
  border-radius:999px;background:#ef4444;color:#fff;font-size:10px;font-weight:800;
  display:none;align-items:center;justify-content:center;line-height:1;
}
.m-badge.show{display:inline-flex}

/* ======== VISTA MÓVIL COMPLETA (teléfonos / pantallas <= 900px) ======== */
body.mobile-view{overflow-x:hidden;font-size:14px;-webkit-tap-highlight-color:transparent}
body.mobile-view .login-gate{padding:16px;align-items:center}
body.mobile-view .login-box{padding:26px 20px;border-radius:22px;max-width:100%}
body.mobile-view .login-box input{font-size:16px!important;min-height:48px}
body.mobile-view .login-btn{min-height:48px;font-size:15px}

body.mobile-view .app-shell.visible{display:block}
body.mobile-view .m-topbar{
  display:flex;align-items:center;gap:8px;position:fixed;top:0;left:0;right:0;z-index:150;
  height:calc(58px + env(safe-area-inset-top));
  padding:env(safe-area-inset-top) 12px 0;
  background:rgba(25,27,33,.97);backdrop-filter:blur(14px);
  border-bottom:1px solid var(--border);
}
body.mobile-view .m-bottomnav{
  display:grid;grid-template-columns:repeat(5,1fr);gap:2px;
  position:fixed;bottom:0;left:0;right:0;z-index:150;
  padding:5px 4px calc(6px + env(safe-area-inset-bottom));
  background:rgba(25,27,33,.98);backdrop-filter:blur(14px);
  border-top:1px solid var(--border);
}
body.mobile-view #drawerBackdrop{
  position:fixed;inset:0;z-index:190;background:rgba(0,0,0,.64);backdrop-filter:blur(3px);
}
body.mobile-view.drawer-open #drawerBackdrop{display:block}
body.mobile-view .sidebar{
  position:fixed;top:0;left:0;bottom:0;z-index:200;
  width:min(85vw,310px);height:100dvh;max-height:100dvh;
  padding:calc(16px + env(safe-area-inset-top)) 14px calc(18px + env(safe-area-inset-bottom));
  border-right:1px solid var(--border);border-bottom:none;
  transform:translateX(-105%);transition:transform .22s ease;
  box-shadow:18px 0 48px rgba(0,0,0,.65);
}
body.mobile-view.drawer-open .sidebar{transform:translateX(0)}
body.mobile-view .sb-close{
  display:inline-flex;align-items:center;justify-content:center;margin-left:auto;
  min-width:36px;min-height:36px;padding:0;background:#262933!important;border:1px solid #3f4350!important;color:#fff!important;
}
body.mobile-view .tabs{flex-direction:column;flex-wrap:nowrap;gap:6px;overflow-y:auto}
body.mobile-view .tab{width:100%!important;flex:0 0 auto!important;min-height:44px;font-size:14px;padding:10px 12px}

body.mobile-view .main-area{
  padding:calc(68px + env(safe-area-inset-top)) 11px calc(86px + env(safe-area-inset-bottom));
  max-width:100%;width:100%;
}
body.mobile-view .topbar{padding:10px 12px;margin-bottom:12px;border-radius:14px;gap:8px}
body.mobile-view #currentSection,body.mobile-view #topClock{display:none}
body.mobile-view .m-desktop-btn{display:inline-flex}
body.mobile-view .topbar .row{width:100%;justify-content:space-between}
body.mobile-view .topbar button{flex:1;min-height:36px;padding:7px 9px;font-size:12px}

body.mobile-view .stats{grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;margin-bottom:12px}
body.mobile-view .stat{padding:11px 12px;border-radius:13px}
body.mobile-view .stat span{font-size:11px}
body.mobile-view .stat b{font-size:20px;margin-top:3px}

body.mobile-view .card{padding:14px 12px;border-radius:15px;margin-bottom:12px;overflow-x:visible!important}
body.mobile-view .card h2{font-size:15px;margin-bottom:10px}
body.mobile-view .card .row{gap:8px}
body.mobile-view .card input:not([type="checkbox"]):not([type="radio"]):not([type="file"]):not([type="hidden"]),
body.mobile-view .card select,
body.mobile-view .card textarea{
  width:100%!important;min-width:0!important;max-width:100%!important;
  font-size:16px!important;min-height:42px;
}
body.mobile-view .card input[type="checkbox"]{width:20px!important;height:20px!important;flex-shrink:0}
body.mobile-view .card .row > button{width:100%;min-height:42px;font-size:13px}
body.mobile-view .card .row > .row{width:100%}
body.mobile-view .card .row > .row > button{flex:1 1 calc(50% - 4px);min-height:40px;font-size:12px}
body.mobile-view .card .row > label{width:100%;display:flex;flex-direction:column;gap:4px;font-size:12px}
body.mobile-view .card .row > label:has(input[type="checkbox"]){flex-direction:row;align-items:center;gap:8px}
body.mobile-view .user-tools{flex-direction:column;align-items:stretch}
body.mobile-view .user-pager{justify-content:space-between}
body.mobile-view #userCount{width:100%;margin-right:0;text-align:center}
body.mobile-view .user-pager button{flex:1;min-height:40px}

/* Tablas transformadas automáticamente a tarjetas apiladas */
body.mobile-view .card > div[style*="overflow-x:auto"]{overflow-x:visible!important}
body.mobile-view table,
body.mobile-view thead,
body.mobile-view tbody,
body.mobile-view tr,
body.mobile-view td{display:block;width:100%}
body.mobile-view thead{display:none}
body.mobile-view tbody tr{
  background:#14161a;border:1px solid #353740;border-radius:13px;
  padding:10px 12px;margin-bottom:10px;
}
body.mobile-view tbody tr:hover{background:#14161a}
body.mobile-view tbody td{
  display:flex;flex-direction:column;gap:3px;
  border-bottom:1px solid rgba(148,163,184,.12);
  padding:7px 0;text-align:left;overflow-wrap:anywhere;font-size:13px;
}
body.mobile-view tbody td:last-child{border-bottom:none;padding-bottom:2px}
body.mobile-view tbody td[data-label]:not([data-label=""])::before{
  content:attr(data-label);font-size:10px;font-weight:700;
  text-transform:uppercase;letter-spacing:.06em;color:var(--muted);
}
body.mobile-view tbody td.row{display:flex;flex-direction:row;flex-wrap:wrap;gap:6px;padding-top:10px}
body.mobile-view tbody td.row::before{width:100%;margin-bottom:2px}
body.mobile-view tbody td.row button{flex:1 1 calc(50% - 4px);min-height:40px;font-size:12px;padding:8px 6px}
body.mobile-view tbody tr.empty-row td::before{display:none}
body.mobile-view tbody tr.empty-row td{text-align:center}

/* Modal Editar Usuario como Bottom Sheet */
body.mobile-view .modal-bg{padding:0;align-items:flex-end}
body.mobile-view .modal{
  max-width:100%;width:100%;max-height:92dvh;
  border-radius:22px 22px 0 0;padding:18px 14px calc(18px + env(safe-area-inset-bottom));
}
body.mobile-view .grid2{grid-template-columns:1fr;gap:10px}
body.mobile-view .modal input:not([type="checkbox"]),
body.mobile-view .modal select,
body.mobile-view .modal textarea{width:100%!important;font-size:16px!important;min-height:42px}
body.mobile-view .modal > .row:last-child{
  position:sticky;bottom:0;background:#191b21;
  padding:12px 0 calc(6px + env(safe-area-inset-bottom));margin-top:14px;
  border-top:1px solid var(--border);
}
body.mobile-view .modal > .row:last-child button{flex:1;min-height:44px}

/* Toasts sobre la barra inferior */
body.mobile-view #toastBox{
  left:12px;right:12px;bottom:calc(78px + env(safe-area-inset-bottom));align-items:stretch;
}
body.mobile-view .toast{text-align:center}

/* Vista escritorio forzada desde un teléfono */
body.desktop-view .app-shell.visible{flex-direction:row}
body.desktop-view .sidebar{width:258px;height:100vh;position:sticky;top:0;border-right:1px solid var(--border);border-bottom:none}
body.desktop-view .tabs{flex-direction:column}
body.desktop-view .tab{width:100%}
body.desktop-view .grid2{grid-template-columns:1fr 1fr}
body.desktop-view .stats{grid-template-columns:repeat(auto-fit,minmax(140px,1fr))}
/* Paleta Global Cmd+K / Lupa Movil + Ops 218 */
.cmd-bg{position:fixed;inset:0;background:rgba(2,6,23,.82);backdrop-filter:blur(6px);display:none;align-items:flex-start;justify-content:center;padding:64px 14px 16px;z-index:260}
.cmd-box{width:100%;max-width:600px;background:#151821;border:1px solid rgba(56,189,248,.45);border-radius:18px;padding:14px;box-shadow:0 24px 70px rgba(0,0,0,.72)}
.cmd-input{width:100%!important;font-size:16px!important;padding:12px 14px!important;border-radius:12px!important;background:#0b0f19!important;border:1px solid rgba(56,189,248,.4)!important;color:#fff!important}
.cmd-list{margin-top:10px;max-height:56vh;overflow-y:auto;display:flex;flex-direction:column;gap:6px}
.cmd-item{display:flex;justify-content:space-between;align-items:center;gap:10px;width:100%;text-align:left;padding:10px 12px;border-radius:11px;background:#1c202b!important;border:1px solid #2e3444!important;color:#f8fafc!important;font-size:13px;font-weight:600;cursor:pointer}
.cmd-item:hover{border-color:#38bdf8!important;background:#222838!important}

.cmd-tag{font-size:10px;font-weight:800;padding:2px 7px;border-radius:999px;background:rgba(56,189,248,.16);color:#7dd3fc;text-transform:uppercase;flex-shrink:0}
/* ======== ADMIN PRO v4 VISUAL REDESIGN ======== */
:root{
  --bg:#0b0e14;--card:#141822;--card2:#191f2d;--border:rgba(148,163,184,.18);
  --muted:#9aa4b8;--accent:#ef4444;--cyan:#38bdf8;--emerald:#22c55e;--amber:#f59e0b;
}
body,.main-area{background:var(--bg)}
.sidebar,.login-box,.modal{background:linear-gradient(180deg,#121621,#0f131c);border-color:rgba(148,163,184,.22)}
.sb-group-lbl{
  font-size:10px;font-weight:800;letter-spacing:.1em;text-transform:uppercase;
  color:#64748b;padding:10px 10px 4px;margin-top:4px;user-select:none;
}
.sb-group-lbl:first-child{margin-top:0;padding-top:2px}
.tab{
  position:relative;display:flex;align-items:center;gap:9px;padding:9px 11px;border-radius:11px;
  font-size:12.5px;font-weight:600;color:#b8c2d6;transition:all .16s ease;
}
.tab:hover{background:rgba(56,189,248,.10);color:#fff;border-color:rgba(56,189,248,.22)}
.tab.active{
  background:linear-gradient(90deg,rgba(220,38,38,.28),rgba(56,189,248,.12));
  border-color:rgba(248,113,113,.55);color:#fff;font-weight:800;
}
.tab.active::before{
  content:"";position:absolute;left:0;top:7px;bottom:7px;width:3px;border-radius:3px;background:#ef4444;
}
.card{
  background:linear-gradient(180deg,#161b26,#121620);border:1px solid rgba(148,163,184,.18);
  border-radius:18px;box-shadow:0 10px 28px rgba(0,0,0,.28);position:relative;
}
.card::before{
  content:"";position:absolute;left:18px;right:18px;top:0;height:1px;
  background:linear-gradient(90deg,transparent,rgba(56,189,248,.35),transparent);pointer-events:none;
}
.stat{
  background:linear-gradient(160deg,#192030,#131823);border:1px solid rgba(148,163,184,.20);
  border-radius:15px;padding:14px 16px;
}
.topbar{
  background:linear-gradient(90deg,#151a26,#121722);border:1px solid rgba(148,163,184,.22);
  box-shadow:0 8px 24px rgba(0,0,0,.25);
}
button{border-radius:11px;font-weight:700;letter-spacing:.01em}
button.emerald{background:linear-gradient(135deg,#22c55e,#15803d);color:#031c0b;border:none}
button.purple{background:linear-gradient(135deg,#a855f7,#7e22ce);color:#fff;border:none}
/* Expediente de Usuario (Edit Modal v4) */
.modal.modal-pro{max-width:780px;padding:0;overflow:hidden;display:flex;flex-direction:column}
.ep-header{
  padding:16px 20px;background:linear-gradient(135deg,#1b2234,#141824);
  border-bottom:1px solid rgba(148,163,184,.2);display:flex;flex-direction:column;gap:12px;
}
.ep-top{display:flex;align-items:center;gap:12px;justify-content:space-between;flex-wrap:wrap}
.ep-avatar{
  width:46px;height:46px;border-radius:14px;background:linear-gradient(135deg,#b91c1c,#ef4444);
  color:#fff;font-weight:900;font-size:17px;display:grid;place-items:center;flex-shrink:0;
  box-shadow:0 6px 18px rgba(239,68,68,.3);
}
.ep-meta{flex:1;min-width:160px}
.ep-title{font-size:16px;font-weight:800;color:#fff;margin:0}
.ep-sub{font-size:12px;color:#9aa4b8;margin-top:2px}
.ep-quick{display:flex;gap:6px;flex-wrap:wrap}
.ep-quick button{padding:6px 10px;font-size:11px;border-radius:9px}
.ep-tabs{
  display:flex;gap:6px;padding:10px 18px;background:#10141e;
  border-bottom:1px solid rgba(148,163,184,.16);overflow-x:auto;
}
.ep-tab{
  background:#181e2c!important;color:#9aa4b8!important;border:1px solid transparent!important;
  padding:7px 12px!important;border-radius:10px!important;font-size:12px!important;font-weight:700!important;white-space:nowrap;
}
.ep-tab.active{
  background:rgba(56,189,248,.18)!important;color:#fff!important;border-color:rgba(56,189,248,.55)!important;
}
.ep-body{padding:16px 20px;overflow-y:auto;flex:1;max-height:62vh}
.ep-pane{display:none}
.ep-pane.active{display:block;animation:fadeUp .18s ease}
.ep-wallet-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(125px,1fr));gap:8px;margin-bottom:12px}
.ep-wstat{background:#0c111c;border:1px solid rgba(56,189,248,.22);border-radius:12px;padding:10px}
.ep-wstat span{font-size:10px;color:#9aa4b8;display:block;text-transform:uppercase;font-weight:700}
.ep-wstat b{font-size:17px;color:#fff;display:block;margin-top:3px}
.ep-footer{
  padding:12px 20px;background:#10141e;border-top:1px solid rgba(148,163,184,.18);
  display:flex;justify-content:flex-end;gap:10px;
}
body.mobile-view .modal.modal-pro{max-height:94dvh}
body.mobile-view .ep-body{max-height:none;padding:14px 12px}
body.mobile-view .ep-header{padding:14px 12px}
body.mobile-view .ep-tabs{padding:8px 10px}
body.mobile-view .ep-footer{padding:10px 12px calc(10px + env(safe-area-inset-bottom))}
body.mobile-view .ep-footer button{flex:1;min-height:42px}
/* Centro de Ventas 224 + Selector de Iconos */
.sales-subtabs{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px}
.sales-stab{background:#181e2c!important;color:#9aa4b8!important;border:1px solid rgba(148,163,184,.22)!important;padding:9px 14px!important;border-radius:12px!important;font-size:12.5px!important;font-weight:700!important}
.sales-stab.active{background:linear-gradient(135deg,rgba(56,189,248,.22),rgba(34,197,94,.16))!important;color:#fff!important;border-color:rgba(56,189,248,.65)!important}
.sales-pane{display:none}
.sales-pane.active{display:block}
.icon-picker{display:flex;gap:5px;flex-wrap:wrap;margin:6px 0 10px}
.icon-chip{background:#0c111c!important;border:1px solid rgba(148,163,184,.25)!important;border-radius:9px!important;padding:5px 8px!important;font-size:16px!important;line-height:1!important;cursor:pointer}
.icon-chip:hover{border-color:#38bdf8!important;transform:scale(1.08)}
/* DP_UI_2128 */
#dpAppearance2128{display:grid;gap:6px;margin-bottom:10px;min-width:0}
#dpAppearance2128 :is(input,select){width:100%;min-width:0;background:var(--dp-box);color:var(--dp-ink);border:1px solid var(--dp-accent);border-radius:10px;padding:9px;font-size:13px}
#panel .tabs .dp-filtered{display:none!important}
html[data-dpstyle] #panel,html[data-dpstyle] #panel .main-area{background:var(--dp-bg);color:var(--dp-ink)}
#panel :is(.sidebar,.topbar,.m-topbar,.m-bottomnav,.card,.stat){background:var(--dp-box);color:var(--dp-ink);border-color:color-mix(in srgb,var(--dp-accent) 26%,transparent)}
#panel :is(.card,.stat,.topbar,.tab){border-radius:var(--dp-radius)}
#panel .sb-group-lbl,#panel .sb-ver{color:var(--dp-accent)}
#panel .tab,#panel .m-bnav-btn{color:var(--dp-muted);white-space:normal;overflow-wrap:anywhere}
#panel .tab:is(:hover,.active),#panel .m-bnav-btn.active{background:color-mix(in srgb,var(--dp-accent) 15%,var(--dp-box));color:var(--dp-ink);border-color:var(--dp-accent)}
#panel .tab.active:before{background:var(--dp-accent)}
#panel .section.active{animation:dpShow var(--dp-duration) ease-out}
@keyframes dpShow{from{opacity:.64;transform:translate(var(--dp-x,0),var(--dp-y,8px))}to{opacity:1;transform:none}}
html[data-dpmenu=right]{--dp-x:12px;--dp-y:0px}
html[data-dpmenu=grid]{--dp-x:-8px;--dp-y:4px}
html[data-dpmenu=top]{--dp-y:-9px}
html[data-dpmenu=dense]{--dp-y:0px}
html[data-dpmenu=dense] #panel .tab{padding:7px 9px;font-size:12px}
html[data-dpstyle="1"] #panel .card,html[data-dpstyle="6"] #panel .card{background:linear-gradient(125deg,var(--dp-box),var(--dp-bg));box-shadow:inset 0 1px #ffffff36}
html[data-dpstyle="3"] #panel .tab.active,html[data-dpstyle="9"] #panel .tab.active{box-shadow:inset 0 -2px var(--dp-accent);letter-spacing:.04em}
html[data-dpstyle="4"] #panel{--text:#152439;--muted:#475569;--blue:#075cad;--card:#fff;--card2:#edf3fb;--bg:#e8eef7}
html[data-dpstyle="4"] #panel :is(.sb-title,.m-title,.card h2,.card h3,.stat,.stat .num,.stat .label,.topbar h2,.muted){color:#152439}
html[data-dpstyle="4"] #panel :is(table,textarea,input,select,.modal,.badge,.pill,.table-wrap){background:#15243b;color:#f1f6ff;--text:white;--muted:#cbd5e1}
html[data-dpstyle="5"] #panel .card{box-shadow:none}
html[data-dpstyle="7"] #panel .stat{border-left:4px solid var(--dp-accent)}
html[data-dpstyle="8"] #panel .sb-group-lbl{letter-spacing:.16em}
@media(min-width:1000px){
html[data-dpmenu=right] body:not(.mobile-view) #panel.visible{flex-direction:row-reverse}
html[data-dpmenu=grid] body:not(.mobile-view) #panel .sidebar{width:306px}
html[data-dpmenu=grid] body:not(.mobile-view) #panel .tabs{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));align-content:start}
html[data-dpmenu=grid] #panel .sb-group-lbl{grid-column:1/-1}
html[data-dpmenu=top] body:not(.mobile-view) #panel.visible{flex-direction:column}
html[data-dpmenu=top] body:not(.mobile-view) #panel .sidebar{position:static;width:100%;height:auto;display:grid;grid-template-columns:230px minmax(0,1fr);gap:8px}
html[data-dpmenu=top] body:not(.mobile-view) #panel .tabs{grid-column:1/-1;display:flex;flex-direction:row;overflow:auto;flex-wrap:nowrap}
html[data-dpmenu=top] body:not(.mobile-view) #panel .tabs>*{width:auto;flex:none;white-space:nowrap}
html[data-dpmenu=top] body:not(.mobile-view) #panel .sb-footer{grid-column:1/-1;display:flex;flex-flow:row wrap}
}
@media(prefers-reduced-motion:reduce){#panel .section.active,#panel .tab{animation:none;transition:none}}
</style>
</head>
<body>
<div style="padding:10px 16px;text-align:center"><a href="/admin/pro-214" style="color:#fca5a5;font-weight:700">Seguridad e infraestructura PRO</a></div>
<div id="drawerBackdrop" onclick="closeMobileDrawer()"></div>
<div id="toastBox"></div>

<!-- PANTALLA DE ACCESO ADMIN PRO -->
<div id="loginGate" class="login-gate">
  <div class="login-box">
    <div class="brand-logo"><svg width="44" height="44" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg"><rect width="108" height="108" rx="18" fill="#B91C1C"/><path d="M26,34h36c13,0 21,8 21,20s-8,20 -21,20H26V34zM39,45v18h22c5.5,0 9,-3.5 9,-9s-3.5,-9 -9,-9H39z" fill="#FFFFFF"/><path d="M26,81h56v7H26z" fill="#FACC15"/></svg></div>
    <h1>DashPilotAuto</h1>
    <p class="login-sub">Administración • Gestión de usuarios y servicios</p>
    <div class="key-wrap">
      <input id="key" autocomplete="off" aria-label="Clave administrativa" type="password" placeholder="Ingresa tu ADMIN_KEY" onkeydown="if(event.key==='Enter')loadData()">
      <button type="button" class="eye-btn" onclick="toggleKeyVis()" title="Mostrar/Ocultar">👁</button>
    </div>
    <button class="login-btn" onclick="loadData()">Acceder al panel</button>
    <p id="msg" style="color:#94a3b8;font-size:13px;margin:12px 0 0;min-height:18px"></p>
    <button type="button" id="installBtnLogin" class="install-btn" onclick="promptInstallAdmin()">📲 Instalar Panel Admin</button>
    <div class="sec-pill"><span class="live-dot"></span> Conexión Cifrada • Cloudflare Edge</div>
  </div>
</div>

<!-- APP SHELL COMMAND CENTER -->
<div id="panel" class="app-shell">
  <aside class="sidebar">
    <div class="sb-brand">
      <div class="sb-logo"><svg width="44" height="44" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg"><rect width="108" height="108" rx="18" fill="#B91C1C"/><path d="M26,34h36c13,0 21,8 21,20s-8,20 -21,20H26V34zM39,45v18h22c5.5,0 9,-3.5 9,-9s-3.5,-9 -9,-9H39z" fill="#FFFFFF"/><path d="M26,81h56v7H26z" fill="#FACC15"/></svg></div>
      <div>
        <div class="sb-title">DashPilotAuto</div>
        <div class="sb-ver">ADMIN PRO v4</div>
      </div>
      <button type="button" class="sb-close" aria-label="Cerrar menú" onclick="closeMobileDrawer()">✕</button>
    </div>
    <nav class="tabs">
      <div class="sb-group-lbl">Operación</div>
      <button type="button" class="tab active" data-tab="users" onclick="showTab('users',this)">👥 Usuarios y Control</button>
      <button type="button" class="tab" id="alertsTabBtn" data-tab="alerts" onclick="showTab('alerts',this)">🛡️ Centro de Alertas</button>
      <button type="button" class="tab" id="ticketsTabBtn" data-tab="tickets" onclick="showTab('tickets',this)">💬 Soporte / Tickets</button>
      <button type="button" class="tab" data-tab="ops218" onclick="showTab('ops218',this)">⚡ Centro Ops & SaaS</button>
      <div class="sb-group-lbl">Economía y Tienda</div>
      <button type="button" class="tab" data-tab="sales224" onclick="showTab('sales224',this)">🏷️ Centro de Ventas</button>
      <button type="button" class="tab" data-tab="wallet220" onclick="showTab('wallet220',this)">👛 Wallet y Ledger</button>
      <button type="button" class="tab" data-tab="store220" onclick="showTab('store220',this)">🛍️ Tienda y Pases</button>
      <button type="button" class="tab" data-tab="payments" onclick="showTab('payments',this)">💳 Pagos y Cupones</button>
      <button type="button" class="tab" data-tab="commercial213" onclick="showTab('commercial213',this)">💼 Comercial y Membresías</button>
      <div class="sb-group-lbl">Comunidad</div>
      <button type="button" class="tab" data-tab="ranked" onclick="showTab('ranked',this)">🏆 Ranked, Clanes y Blitz</button>
      <button type="button" class="tab" data-tab="community212" onclick="showTab('community212',this)">🌐 Comunidad y Estado</button>
      <div class="sb-group-lbl">App y Experiencia</div>
      <button type="button" class="tab" data-tab="announcements" onclick="showTab('announcements',this)">📢 Anuncios y Banners</button>
      <button type="button" class="tab" data-tab="features" onclick="showTab('features',this)">🧩 Funciones por Pestaña</button>
      <button type="button" class="tab" data-tab="ux220" onclick="showTab('ux220',this)">🎓 Tutorial y Badges</button>
      <div class="sb-group-lbl">Sistema</div>
      <button type="button" class="tab" data-tab="audit" onclick="showTab('audit',this)">📊 Auditoría y Métricas</button>
      <button type="button" class="tab" data-tab="config" onclick="showTab('config',this)">🎁 Referidos y Config</button>
    </nav>
    <div class="sb-footer">
      <button type="button" id="installBtnSidebar" class="install-btn-sm" onclick="promptInstallAdmin()">📲 Instalar App</button>
      <button type="button" id="viewModeToggleBtn" class="gray" onclick="toggleViewMode()">📱 Vista móvil</button>
      <button type="button" class="blue" onclick="loadData()">↻ Sincronizar Todo</button>
      <button type="button" class="gray" onclick="logoutAdmin()">Cerrar Sesión</button>
    </div>
  </aside>

  <header class="m-topbar" aria-label="Barra móvil">
    <button type="button" class="m-icon-btn" aria-label="Abrir menú" onclick="openMobileDrawer()">☰</button>
    <div class="m-brand-logo"><svg width="20" height="20" viewBox="0 0 108 108" xmlns="http://www.w3.org/2000/svg"><rect width="108" height="108" rx="18" fill="#B91C1C"/><path d="M26,34h36c13,0 21,8 21,20s-8,20 -21,20H26V34zM39,45v18h22c5.5,0 9,-3.5 9,-9s-3.5,-9 -9,-9H39z" fill="#FFFFFF"/><path d="M26,81h56v7H26z" fill="#FACC15"/></svg></div>
    <div class="m-title-wrap">
      <div id="mSectionTitle" class="m-title">Usuarios y control</div>
      <div class="m-subtitle"><span class="m-status-dot"></span><span>DP Admin PRO</span></div>
    </div>
    <button type="button" id="mSearchTopBtn" class="m-icon-btn" aria-label="Buscar" onclick="openCmdPalette()">🔍</button>
    <button type="button" id="mInstallTopBtn" class="m-icon-btn" aria-label="Instalar panel" onclick="promptInstallAdmin()">📲</button>
    <button type="button" class="m-icon-btn" aria-label="Sincronizar" onclick="loadData()">↻</button>
  </header>

  <nav class="m-bottomnav" aria-label="Navegación móvil">
    <button type="button" class="m-bnav-btn active" data-mtab="users" onclick="showTab('users',null)"><span class="ico">👥</span><span>Usuarios</span></button>
    <button type="button" class="m-bnav-btn" data-mtab="alerts" onclick="showTab('alerts',null)"><span class="ico">🛡️</span><span>Alertas</span><span id="mBadgeAlerts" class="m-badge">0</span></button>
    <button type="button" class="m-bnav-btn" data-mtab="tickets" onclick="showTab('tickets',null)"><span class="ico">💬</span><span>Tickets</span><span id="mBadgeTickets" class="m-badge">0</span></button>
    <button type="button" class="m-bnav-btn" data-mtab="audit" onclick="showTab('audit',null)"><span class="ico">📊</span><span>Métricas</span></button>
    <button type="button" class="m-bnav-btn" onclick="openMobileDrawer()"><span class="ico">☰</span><span>Más</span></button>
  </nav>

  <main class="main-area">
    <header class="topbar">
      <div class="row">
        <h1 id="currentSection">Usuarios y control</h1><span id="syncStatus" role="status" aria-live="polite">Sin sincronizar</span>
        <span id="topClock" style="color:var(--muted);font-size:12px;font-weight:600"></span>
      </div>
      <div class="row">
        <button type="button" class="gray m-desktop-btn" onclick="toggleViewMode()">🖥 Escritorio</button>
        <button type="button" class="gray" onclick="openCmdPalette()">🔍 Buscar (⌘K)</button>
        <button class="gray" onclick="exportUsersCsv()">Exportar CSV</button>
        <button class="blue" onclick="loadData()">↻ Actualizar</button>
      </div>
    </header>

    <div class="stats">
      <div class="stat"><span>Usuarios cargados</span><b id="sUsers">0</b></div>
      <div class="stat"><span>Licencias activas</span><b id="sActive">0</b></div>
      <div class="stat"><span>Administradores</span><b id="sAdmins">0</b></div>
      <div class="stat"><span>Premio referido</span><b id="sRefHours">24h</b></div>
      <div class="stat"><span>Vencen en 48 h</span><b id="sExpiring">0</b></div><div class="stat"><span>Bloqueados</span><b id="sBlocked">0</b></div>
    </div>

    <!-- TAB USUARIOS -->
    <div id="tab-users" class="section active">
      <div class="card">
        <h2>Crear nuevo usuario</h2>
        <div class="row">
          <input id="cUser" placeholder="ID Usuario (ej. DP-1050)" style="width:160px">
          <input id="cEmail" placeholder="Correo electrónico" style="flex:1;min-width:170px">
          <input id="cPass" type="password" autocomplete="new-password" placeholder="Contraseña (8+, A, 1)" style="width:145px">
          <input id="cName" placeholder="Nombre" style="width:130px">
          <select id="cTier"><option value="none">Sin plan</option><option value="pro">PRO</option><option value="basic">BÁSICO</option><option value="elite">ÉLITE</option></select>
          <input id="cHours" type="number" value="0" style="width:80px" placeholder="Horas">
          <button onclick="createUser()">+ Crear</button>
        </div>
      </div>

      <div class="card" style="overflow-x:auto">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Usuarios registrados</h2>
          </div>
        <p style="color:var(--muted);font-size:12px">Vista de los últimos 300 usuarios como máximo. Los filtros y exportaciones usan esta selección.</p>
        <div class="user-tools">
          <input id="searchUser" aria-label="Buscar usuario" placeholder="ID, correo, nombre, dispositivo…" oninput="resetUserPage()">
          <select id="userStatusFilter" aria-label="Estado" onchange="resetUserPage()"><option value="all">Todos los estados</option><option value="active">Activos</option><option value="blocked">Bloqueados</option><option value="expiring">Vencen en 48 h</option><option value="inactive">Sin licencia</option><option value="online">En línea</option></select>
          <select id="userSort" aria-label="Orden" onchange="resetUserPage()"><option value="recent">Registro reciente</option><option value="seen">Última actividad</option><option value="expiry">Próximo vencimiento</option><option value="xp">Mayor XP</option></select>
          <select id="userPageSize" aria-label="Filas por página" onchange="resetUserPage()"><option>25</option><option>50</option><option>100</option></select>
        </div>
        <table>
          <thead><tr><th>ID / Usuario</th><th>Plan / Expira</th><th>Rango / Nivel / Diamantes</th><th>Referidos</th><th>Estado</th><th>Acciones</th></tr></thead>
          <tbody id="uBody"></tbody>
        </table><div class="user-pager"><span id="userCount" aria-live="polite"></span><button class="gray" id="prevUsers" onclick="changeUserPage(-1)">Anterior</button><button class="gray" id="nextUsers" onclick="changeUserPage(1)">Siguiente</button></div>
      </div>
    </div>

    <!-- TAB AUDITORIA Y METRICAS -->
    <div id="tab-audit" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:12px">
          <h2 style="margin:0">Métricas de Negocio en Vivo</h2>
          <button class="blue" onclick="loadAuditMetrics()">Actualizar Métricas</button>
        </div>
        <div id="metricsGrid" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(160px,1fr));gap:10px"></div>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Métricas SaaS y Alertas Operativas</h2>
          <div class="row">
            <button type="button" class="blue" onclick="loadSaasMetrics()">Actualizar SaaS</button>
            <button type="button" class="gray" id="testAlertBtn" onclick="testOpsAlert()">Probar Alerta (Telegram / Discord)</button>
          </div>
        </div>
        <div id="opsAlertStatus" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:10px"></div>
        <div id="saasMetricsGrid" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(165px,1fr));gap:10px"></div>
        <p id="saasMetricsNote" style="font-size:11px;color:#94a3b8;margin:10px 0 0"></p>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Reglas OCR Remotas y Telemetría de Lectura</h2>
          <div class="row">
            <button type="button" class="blue" onclick="loadOcrAdmin()">Recargar OCR</button>
            <button type="button" class="gray" onclick="resetOcrRulesDefault()">Restaurar Base</button>
            <button type="button" onclick="saveOcrRules()">Guardar Reglas OCR</button>
          </div>
        </div>
        <div id="ocrRulesStatus" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:8px"></div>
        <textarea id="ocrRulesEditor" rows="9" style="width:100%;font-family:monospace;font-size:12px" placeholder="JSON de reglas OCR remotas"></textarea>
        <h3 style="font-size:14px;margin:14px 0 6px;color:#f8fafc">Previsualizar etiquetas Multi-App</h3>
        <p class="muted">Ensayo local de etiquetas exactas, sin publicar ni almacenar la muestra. Los datos económicos se comprueban en el laboratorio Android.</p>
        <select id="dpPlatformReviewSelect">
          <option value="com.doordash.driverapp">DoorDash</option>
          <option value="com.ubercab.driver">Uber Eats</option>
          <option value="com.instacart.shopper">Instacart</option>
          <option value="com.walmart.sparkdriver">Spark</option>
          <option value="com.amazon.rabbit">Amazon Flex</option>
        </select>
        <textarea id="dpPlatformReviewSample" rows="3" maxlength="2400" placeholder="Texto anonimizado, una etiqueta por línea"></textarea>
        <button type="button" class="gray" id="dpPlatformReviewBtn">Probar etiquetas</button>
        <div id="dpPlatformReviewResult" role="status" aria-live="polite"></div>
        <h3 style="font-size:14px;margin:14px 0 6px;color:#f8fafc">Fallos de lectura reportados (últimos 7 días)</h3>
        <div id="ocrTelemetryBox" style="font-size:12px;color:#b3b5bf">Sin datos cargados.</div>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Motor Anti-Fuga (Cupones Automáticos)</h2>
          <div class="row">
            <button type="button" class="blue" onclick="loadChurnAdmin()">Recargar</button>
            <button type="button" onclick="saveChurnConfig()">Guardar Anti-Fuga</button>
          </div>
        </div>
        <div id="churnStatus" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:10px"></div>
        <div class="row" style="flex-wrap:wrap;gap:10px;margin-bottom:10px">
          <label style="display:flex;align-items:center;gap:6px;font-size:12px"><input type="checkbox" id="chEnabled"> Motor activo</label>
          <label style="font-size:12px">Enfriamiento (días) <input id="chCooldownDays" type="number" min="1" max="180" style="width:70px"></label>
          <label style="font-size:12px">Por vencer (&lt;h) <input id="chExpHours" type="number" min="1" max="168" style="width:65px"></label>
          <select id="chExpType" style="width:135px">
            <option value="fixed_usd">$ USD OFF</option>
            <option value="percent">% OFF</option>
            <option value="time">Tiempo PRO</option>
          </select>
          <input id="chExpVal" type="number" step="0.5" min="0.5" style="width:75px" title="Valor cupón por vencer">
        </div>
        <div class="row" style="flex-wrap:wrap;gap:10px;margin-bottom:12px">
          <label style="font-size:12px">Inactivo (&gt;=días) <input id="chInactDays" type="number" min="1" max="90" style="width:65px"></label>
          <select id="chInactType" style="width:135px">
            <option value="time">Tiempo PRO</option>
            <option value="fixed_usd">$ USD OFF</option>
            <option value="percent">% OFF</option>
          </select>
          <input id="chInactVal" type="number" step="0.5" min="0.5" style="width:75px" title="Valor cupón inactividad">
          <select id="chInactUnit" style="width:95px">
            <option value="hours">Horas</option>
            <option value="days">Días</option>
          </select>
        </div>
        <div id="churnStatsBox" style="font-size:12px;color:#b3b5bf">Sin estadísticas cargadas.</div>
      </div>

      <div class="card" style="overflow-x:auto">
        <div class="row" style="justify-content:space-between;flex-wrap:wrap;gap:8px;margin-bottom:12px">
          <h2 style="margin:0">Registro de Auditoría (/admin)</h2>
          <div class="row" style="flex-wrap:wrap;gap:8px">
            <select id="auditTypeFilter" onchange="renderAuditLogs()" style="width:170px">
              <option value="all">Todas las acciones</option>
              <option value="ban">Baneos</option>
              <option value="announcement">Anuncios</option>
              <option value="prize">Premios Ruleta</option>
              <option value="alert">Alertas</option>
              <option value="user">Usuarios</option>
            </select>
            <input id="auditSearch" placeholder="Buscar detalle o objetivo..." oninput="renderAuditLogs()" style="min-width:200px">
            <button onclick="exportAuditCsv()">Exportar CSV</button>
          </div>
        </div>
        <table>
          <thead><tr><th>Fecha</th><th>Tipo</th><th>Objetivo</th><th>Detalle</th></tr></thead>
          <tbody id="auditBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB SOPORTE / TICKETS -->
    <div id="tab-tickets" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;flex-wrap:wrap;gap:8px;margin-bottom:12px">
          <h2 style="margin:0">Bandeja de Soporte y Tickets</h2>
          <div class="row">
            <select id="ticketStatusFilter" onchange="renderTickets()" style="width:160px">
              <option value="all">Todos los estados</option>
              <option value="open">Solo Abiertos</option>
              <option value="answered">Respondidos</option>
              <option value="closed">Cerrados</option>
            </select>
            <button class="blue" onclick="loadTickets()">Actualizar Tickets</button>
          </div>
        </div>
        <div id="ticketsList">Cargando tickets...</div>
      </div>
    </div>

    <!-- TAB ALERTAS -->
    <div id="tab-alerts" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:12px">
          <h2 style="margin:0">Centro de Alertas en Vivo (Anti-Trampa / Seguridad)</h2>
          <div class="row">
            <button class="amber" onclick="resolveAllAlerts()">✓ Resolver Todas</button>
            <button class="blue" onclick="loadAlerts()">Actualizar Alertas</button>
          </div>
        </div>
        <div id="alertsList">Cargando alertas...</div>
      </div>
    </div>

    <!-- TAB ANUNCIOS -->
    <div id="tab-announcements" class="section">
      <div class="card">
        <h2>Crear o Editar Anuncio Global</h2>
        <input type="hidden" id="aId">
        <div class="row" style="flex-direction:column;align-items:stretch">
          <input id="aTitle" placeholder="Título del anuncio">
          <textarea id="aMsg" rows="3" placeholder="Mensaje que aparecerá en cualquier pantalla de la app..."></textarea>
          <div class="row" style="flex-wrap:wrap;gap:8px">
            <select id="aTarget" style="width:170px">
              <option value="global">Audiencia: Todos</option>
              <option value="free">Solo Usuarios FREE</option>
              <option value="pro">Solo Usuarios PRO/ELITE</option>
              <option value="admins">Solo Admins</option>
            </select>
            <select id="aStyle" style="width:160px">
              <option value="info">Estilo: Info (Verde)</option>
              <option value="promo">Estilo: Promo (Dorado)</option>
              <option value="urgent">Estilo: Urgente (Rojo)</option>
            </select>
            <label>Publicar desde (hora local)</label><input id="aStart" type="datetime-local">
            <input id="aExpHours" type="number" value="0" min="0" style="width:185px" placeholder="Expira en horas (0=sin fin)">
          </div>
          <div class="row">
            <input id="aUrl" placeholder="URL opcional al tocar (ej. https://wa.me/16826831558)" style="flex:1">
            <button onclick="saveAnnouncement()">Publicar / Guardar Anuncio</button>
            <button class="gray" onclick="resetAnnForm()">Limpiar</button>
            <button class="red" onclick="clearAnnouncements()">Desactivar Todos</button>
          </div>
        </div>
      </div>

      <div class="card">
        <h2>Editar Banner de Pantalla Login / Registro</h2>
        <div class="row" style="flex-direction:column;align-items:stretch">
          <input id="bTitle" placeholder="Título del banner en Login">
          <textarea id="bText" rows="2" placeholder="Texto del banner en Login/Registro"></textarea>
          <button class="blue" onclick="saveConfig()" style="align-self:flex-start">Guardar Banner de Login</button>
        </div>
      </div>

      <div class="card" style="overflow-x:auto">
        <h2>Anuncios guardados (puedes editar cualquiera)</h2>
        <table>
          <thead><tr><th>Fecha</th><th>Título</th><th>Mensaje</th><th>Estado</th><th>Acciones</th></tr></thead>
          <tbody id="aBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB RANKED / NIVELES / DIAMANTES -->
    <div id="tab-sales224" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <div>
            <h2 style="margin:0">🏷️ Centro de Ventas y Pagos (Todo en Uno)</h2>
            <div style="font-size:12px;color:#9aa4b8;margin-top:3px">Crea, edita, pausa o elimina planes, artículos de tienda y recargas Wallet con icono propio.</div>
          </div>
          <button type="button" class="blue" onclick="loadSalesCenter224()">↻ Sincronizar Ventas</button>
        </div>
        <div id="sales224Status" role="status" aria-live="polite" style="font-size:12px;color:#9aa4b8;margin-bottom:10px"></div>
        <div class="sales-subtabs" role="tablist">
          <button type="button" class="sales-stab active" data-spane="plans" onclick="switchSalesPane224('plans',this)">💳 Planes y Membresías</button>
          <button type="button" class="sales-stab" data-spane="store" onclick="switchSalesPane224('store',this)">🛍️ Tienda, Pases y DashPass</button>
          <button type="button" class="sales-stab" data-spane="topups" onclick="switchSalesPane224('topups',this)">💵 Recargas Wallet</button>
        </div>

        <!-- SUB-PESTANA 1: PLANES DE MEMBRESIA -->
        <div id="sales-pane-plans" class="sales-pane active">
          <input type="hidden" id="spEditOriginalId">
          <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:6px">
            <input id="spIcon" value="⚡" style="width:58px;text-align:center;font-size:16px" title="Icono">
            <input id="spPlanId" placeholder="ID único (ej. pro_weekend)" style="width:165px">
            <select id="spTier" style="width:115px">
              <option value="basic">BASIC</option>
              <option value="pro" selected>PRO</option>
              <option value="elite">ELITE</option>
            </select>
            <select id="spDuration" style="width:125px">
              <option value="hourly">Por Hora</option>
              <option value="daily">Por Día</option>
              <option value="weekly">Semanal</option>
              <option value="monthly" selected>Mensual</option>
              <option value="annual">Anual</option>
            </select>
            <label style="font-size:12px">Horas <input id="spHours" type="number" min="1" value="720" style="width:74px"></label>
            <label style="font-size:12px">$ USD <input id="spUsd" type="number" step="0.01" min="0.50" value="4.49" style="width:78px"></label>
          </div>
          <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:6px">
            <input id="spLabel" placeholder="Etiqueta visible (ej. Mensual PRO)" style="flex:1;min-width:160px">
            <input id="spName" placeholder="Nombre en recibo Stripe (ej. DashPilotAuto PRO - Mensual)" style="flex:2;min-width:200px">
            <input id="spBadge" placeholder="Badge (ej. Más vendido)" style="width:140px">
            <label style="font-size:12px">Orden <input id="spOrder" type="number" min="0" value="10" style="width:64px"></label>
            <button type="button" class="emerald" onclick="saveSalesPlan224()">💾 Guardar Plan</button>
            <button type="button" class="gray" onclick="resetSalesPlanForm224()">Limpiar</button>
          </div>
          <div class="icon-picker" id="spIconPicker"></div>
          <div style="overflow-x:auto">
            <table>
              <thead><tr><th>Plan</th><th>Tier / Duración</th><th>Precio</th><th>Badge</th><th>Estado</th><th>Acciones</th></tr></thead>
              <tbody id="spBody224"></tbody>
            </table>
          </div>
        </div>

        <!-- SUB-PESTANA 2: TIENDA, PASES Y DASHPASS -->
        <div id="sales-pane-store" class="sales-pane">
          <input type="hidden" id="ssId">
          <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:6px">
            <input id="ssIcon" value="🎟️" style="width:58px;text-align:center;font-size:16px" title="Icono">
            <input id="ssKey" placeholder="Clave única (ej. pass_12h_pro)" style="width:165px">
            <select id="ssCat" style="width:145px">
              <option value="dashpass">🎟️ DashPass PRO</option>
              <option value="pass">⚡ Pase Consumible</option>
              <option value="bundle">📦 Bundle / Combo</option>
              <option value="tokens">🪙 Pack DP Tokens</option>
              <option value="theme">🎨 Tema Exclusivo</option>
              <option value="title_effect">✨ Efecto Título</option>
              <option value="cosmetic">💎 Cosmético</option>
            </select>
            <input id="ssTitle" placeholder="Nombre visible del producto" style="flex:2;min-width:170px">
            <input id="ssBadge" placeholder="Badge (ej. POPULAR)" style="width:125px">
          </div>
          <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:6px">
            <input id="ssDesc" placeholder="Descripción corta para la app" style="flex:2;min-width:180px">
            <label style="font-size:12px">$ USD <input id="ssUsd" type="number" step="0.01" min="0" value="4.99" style="width:76px"></label>
            <label style="font-size:12px">🪙 Tokens <input id="ssTok" type="number" min="0" value="0" style="width:76px"></label>
            <label style="font-size:12px">💎 <input id="ssDia" type="number" min="0" value="0" style="width:70px"></label>
            <input id="ssPayload" placeholder='Payload JSON ej. {"hours":12,"tier":"pro"}' value="{}" style="flex:1;min-width:180px">
            <button type="button" class="emerald" onclick="saveSalesStore224()">💾 Guardar Artículo</button>
            <button type="button" class="gray" onclick="resetSalesStoreForm224()">Limpiar</button>
          </div>
          <div class="icon-picker" id="ssIconPicker"></div>
          <div style="overflow-x:auto">
            <table>
              <thead><tr><th>Producto</th><th>Categoría</th><th>Precios</th><th>Estado</th><th>Acciones</th></tr></thead>
              <tbody id="ssBody224"></tbody>
            </table>
          </div>
        </div>

        <!-- SUB-PESTANA 3: PAQUETES DE RECARGA WALLET -->
        <div id="sales-pane-topups" class="sales-pane">
          <input type="hidden" id="suId">
          <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:6px">
            <input id="suIcon" value="💵" style="width:58px;text-align:center;font-size:16px" title="Icono">
            <input id="suTitle" placeholder="Etiqueta (ej. Recarga Popular $25)" style="flex:2;min-width:180px">
            <label style="font-size:12px">$ USD ($5–$250) <input id="suUsd" type="number" step="0.50" min="5" max="250" value="25" style="width:86px"></label>
            <input id="suBadge" placeholder="Badge (ej. +10% BONO)" style="width:140px">
            <label style="font-size:12px">Orden <input id="suOrder" type="number" min="0" value="1" style="width:64px"></label>
            <button type="button" class="emerald" onclick="saveSalesTopup224()">💾 Guardar Recarga</button>
            <button type="button" class="gray" onclick="resetSalesTopupForm224()">Limpiar</button>
          </div>
          <div class="icon-picker" id="suIconPicker"></div>
          <div style="overflow-x:auto">
            <table>
              <thead><tr><th>Paquete</th><th>Monto USD</th><th>Badge</th><th>Estado</th><th>Acciones</th></tr></thead>
              <tbody id="suBody224"></tbody>
            </table>
          </div>
        </div>
      </div>
    </div>

    <div id="tab-wallet220" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">👛 Consola Financiera de Wallet y Tokens</h2>
          <button type="button" class="blue" onclick="loadWalletAdmin220()">↻ Actualizar Wallet</button>
        </div>
        <div id="w220Status" role="status" aria-live="polite" style="font-size:12px;color:#9aa4b8;margin-bottom:10px"></div>
        <div id="w220Summary" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:10px;margin-bottom:14px"></div>
        <h3 style="font-size:13px;margin:10px 0 8px;color:#f8fafc">Política Global de Wallet, P2P y Cashback</h3>
        <div class="row" style="flex-wrap:wrap;gap:10px;margin-bottom:10px">
          <label style="display:flex;align-items:center;gap:6px;font-size:12px"><input type="checkbox" id="wpP2pTokens"> Permitir P2P DP Tokens / Pases</label>
          <label style="display:flex;align-items:center;gap:6px;font-size:12px"><input type="checkbox" id="wpP2pUsd"> Permitir P2P Saldo USD</label>
          <label style="font-size:12px">Límite diario P2P ($) <input id="wpDailyUsd" type="number" min="1" max="500" style="width:78px"></label>
          <label style="font-size:12px">Cashback (%) <input id="wpCashback" type="number" min="0" max="30" style="width:68px"></label>
          <label style="font-size:12px">Bono recarga (%) <input id="wpTopupBonus" type="number" min="0" max="50" style="width:68px"></label>
          <label style="font-size:12px">Tokens por $1 recarga <input id="wpTopupTok" type="number" min="0" max="500" style="width:74px"></label>
          <button type="button" class="emerald" onclick="saveWalletPolicy220()">Guardar Política</button>
        </div>
      </div>

      <div class="card">
        <h2>🎁 Generador de Gift Drops / Gift Passes</h2>
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:10px">
          <input id="gdCode" placeholder="Código (vacío = automático)" style="width:160px">
          <input id="gdTitle" placeholder="Título (ej. Lluvia VIP Viernes)" style="flex:2;min-width:170px">
          <select id="gdType" style="width:150px">
            <option value="dp_tokens">DP Tokens</option>
            <option value="promo_cents">Bono Wallet (centavos)</option>
            <option value="pass_hours">Pase PRO (horas)</option>
            <option value="diamonds">Diamantes</option>
          </select>
          <input id="gdVal" type="number" value="100" min="1" style="width:90px" placeholder="Cantidad">
          <input id="gdMax" type="number" value="10" min="1" style="width:80px" placeholder="Cupos">
          <input id="gdDays" type="number" value="7" min="1" style="width:80px" placeholder="Días">
          <button type="button" class="purple" onclick="createGiftDrop220()">+ Crear Gift Drop</button>
        </div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Código</th><th>Título</th><th>Recompensa</th><th>Canjes</th><th>Estado</th><th>Acción</th></tr></thead>
            <tbody id="gdBody220"></tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <h2>📒 Últimos Movimientos del Ledger Inmutable (dp_wallet_tx_220)</h2>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Fecha</th><th>Usuario</th><th>Tipo</th><th>Activo / Monto</th><th>Detalle</th></tr></thead>
            <tbody id="wTxBody220"></tbody>
          </table>
        </div>
      </div>
    </div>

    <div id="tab-store220" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">🛍️ Catálogo de Tienda, DashPass, Pases y Cosméticos</h2>
          <button type="button" class="blue" onclick="loadStoreAdmin220()">↻ Recargar Catálogo</button>
        </div>
        <div id="st220Status" role="status" aria-live="polite" style="font-size:12px;color:#9aa4b8;margin-bottom:10px"></div>
        <input type="hidden" id="stId">
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:8px">
          <input id="stKey" placeholder="Clave única (ej. pass_12h_pro)" style="width:170px">
          <select id="stCat" style="width:145px">
            <option value="dashpass">DashPass PRO</option>
            <option value="pass">Pase Consumible</option>
            <option value="bundle">Bundle / Combo</option>
            <option value="tokens">Pack DP Tokens</option>
            <option value="theme">Tema Exclusivo</option>
            <option value="title_effect">Efecto Título</option>
            <option value="cosmetic">Cosmético</option>
          </select>
          <input id="stIcon" value="🎟️" style="width:58px" placeholder="Icon">
          <input id="stTitle" placeholder="Nombre visible" style="flex:2;min-width:170px">
          <input id="stBadge" placeholder="Badge (ej. TOP)" style="width:110px">
        </div>
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:10px">
          <input id="stDesc" placeholder="Descripción para el driver" style="flex:2;min-width:180px">
          <label style="font-size:12px">$ USD <input id="stUsd" type="number" step="0.01" min="0" value="4.99" style="width:76px"></label>
          <label style="font-size:12px">Tokens <input id="stTok" type="number" min="0" value="0" style="width:76px"></label>
          <label style="font-size:12px">💎 <input id="stDia" type="number" min="0" value="0" style="width:72px"></label>
          <input id="stPayload" placeholder='Payload JSON (ej. {"hours":24,"tier":"pro"})' value="{}" style="flex:1;min-width:180px">
          <button type="button" class="emerald" onclick="saveStoreItem220()">Guardar Artículo</button>
          <button type="button" class="gray" onclick="resetStoreForm220()">Limpiar</button>
        </div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Artículo</th><th>Categoría</th><th>Precios (USD / Tokens / 💎)</th><th>Estado</th><th>Acciones</th></tr></thead>
            <tbody id="stBody220"></tbody>
          </table>
        </div>
      </div>
    </div>

    <div id="tab-ux220" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">🎓 Tutorial Interactivo para Nuevos Usuarios y Badges UX</h2>
          <div class="row">
            <button type="button" class="blue" onclick="loadUxAdmin220()">↻ Cargar Config UX</button>
            <button type="button" class="emerald" onclick="saveUxAdmin220()">Guardar UX en Vivo</button>
          </div>
        </div>
        <div id="ux220Status" role="status" aria-live="polite" style="font-size:12px;color:#9aa4b8;margin-bottom:10px"></div>
        <div class="row" style="flex-wrap:wrap;gap:10px;margin-bottom:10px">
          <label style="display:flex;align-items:center;gap:6px;font-size:12px"><input type="checkbox" id="uxEnabled"> Tutorial automático activo</label>
          <label style="font-size:12px">Versión tutorial (sube para relanzar) <input id="uxVersion" type="number" min="1" max="999" value="1" style="width:72px"></label>
          <input id="uxWelcomeEs" placeholder="Título bienvenida ES" style="flex:1;min-width:190px">
          <input id="uxWelcomeEn" placeholder="Título bienvenida EN" style="flex:1;min-width:190px">
        </div>
        <label>Configuración JSON de Pasos del Tutorial y Badges de Pestañas (OBLIGATORIO / RECOMENDADO / NUEVO / PRO)</label>
        <textarea id="uxJsonEditor" rows="11" style="width:100%;font-family:monospace;font-size:12px"></textarea>
      </div>
    </div>

    <div id="tab-ops218" class="section">
      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Inspector D1 ↔ KV (Reparación en 1 clic)</h2>
          <div class="row">
            <input id="kvSearchInput" placeholder="Correo o ID (vacío = últimos 25)" style="min-width:210px">
            <button type="button" class="blue" onclick="loadKvInspector218()">Inspeccionar D1 ↔ KV</button>
          </div>
        </div>
        <div id="kvInspectStatus" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:8px"></div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Usuario / Device</th><th>D1 (Plan / Expira)</th><th>KV (Plan / Expira)</th><th>Estado</th><th>Acción</th></tr></thead>
            <tbody id="kvInspectBody"></tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Centro Operativo Unificado (Métricas, DLQ, Incidentes, Moderación)</h2>
          <button type="button" class="blue" onclick="loadOpsCenter218()">Actualizar Centro Ops</button>
        </div>
        <div id="opsCenterStatus" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:10px"></div>
        <div id="opsCenterSummary" style="display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:10px;margin-bottom:12px"></div>
        <h3 style="font-size:13px;margin:10px 0 6px;color:#f8fafc">Webhooks DLQ Pendientes (dp_webhook_dlq_214)</h3>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Hash</th><th>Evento</th><th>HTTP</th><th>Intentos</th><th>Acción</th></tr></thead>
            <tbody id="opsDlqBody"></tbody>
          </table>
        </div>
        <h3 style="font-size:13px;margin:14px 0 6px;color:#f8fafc">Incidentes (dp_incidents_215) & Moderación (dp_moderation_215)</h3>
        <div id="opsIncModBox" style="font-size:12px;color:#cbd5e1"></div>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Eventos Flash / Happy Hour y Carritos Abandonados</h2>
          <button type="button" class="blue" onclick="loadFlashAdmin218()">Actualizar Flash</button>
        </div>
        <div id="flashStatus218" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:8px"></div>
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:10px">
          <input id="flTitle" placeholder="Título (ej. Happy Hour Domingo)" style="flex:2;min-width:170px">
          <input id="flBadge" placeholder="Badge" value="FLASH" style="width:90px">
          <label style="font-size:12px">% Desc. <input id="flDisc" type="number" min="0" max="80" value="20" style="width:65px"></label>
          <label style="font-size:12px">XP x <input id="flXp" type="number" step="0.5" min="1" max="5" value="2" style="width:60px"></label>
          <label style="font-size:12px">+💎 <input id="flDia" type="number" min="0" max="500" value="25" style="width:65px"></label>
          <label style="font-size:12px">Duración (h) <input id="flDur" type="number" min="1" max="168" value="6" style="width:65px"></label>
          <button type="button" onclick="createFlashEvent218()">Lanzar Evento Flash</button>
        </div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Evento</th><th>Beneficio</th><th>Vigencia</th><th>Estado</th><th>Acciones</th></tr></thead>
            <tbody id="flashBody218"></tbody>
          </table>
        </div>
        <h3 style="font-size:13px;margin:14px 0 6px;color:#f8fafc">Carritos Stripe Abandonados Recientes</h3>
        <div id="abandonedBox218" style="font-size:12px;color:#cbd5e1"></div>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Duelos Semanales 1v1 entre Clanes</h2>
          <div class="row">
            <button type="button" onclick="autoMatchClanDuels218()">⚔️ Emparejar Top Clanes</button>
            <button type="button" class="blue" onclick="loadDuelsAdmin218()">Actualizar Duelos</button>
          </div>
        </div>
        <div id="duelsStatus218" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:8px"></div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Semana</th><th>Enfrentamiento</th><th>Marcador en Vivo</th><th>Premio</th><th>Estado</th></tr></thead>
            <tbody id="duelsBody218"></tbody>
          </table>
        </div>
      </div>
    </div>

    <div id="tab-commercial213" class="section">
      <h2>Centro comercial PRO</h2>
      <p>Pagos registrados en USD, cuentas y conversiones observadas. No incluye conciliación de reembolsos, comisiones o saldo Stripe.</p>
      <button type="button" onclick="loadCommercial213()">Actualizar informe</button>
      <button type="button" onclick="cleanCommercial213()">Limpiar registros vencidos</button>
      <p id="commercial213Status" role="status"></p>
      <div id="commercial213Body"></div>
    </div>
    <div id="tab-community212" class="section">
      <h2>Comunidad y estado de servicios</h2>
      <p>Votos de usuarios y posibles incidentes agregados. El estado publicado es manual, no disponibilidad medida.</p>
      <button type="button" onclick="loadCommunity212()">Actualizar</button>
      <div id="community212Results"></div>
      <div id="community212Status"></div>
    </div>
    <div id="tab-ranked" class="section">
      <div class="card">
        <h2>Gestor de Temporadas (<span id="sSeason">Temporada 1</span>)</h2>
        <input type="hidden" id="seId" value="">
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:8px">
          <input id="seName" placeholder="Nombre (ej. Temporada 2 - Verano)" style="flex:2;min-width:190px">
          <select id="seStatus" style="width:140px">
            <option value="active">Activa</option>
            <option value="scheduled">Programada</option>
            <option value="closed">Cerrada</option>
          </select>
          <input id="seStart" type="date" style="width:145px" title="Inicio">
          <input id="seEnd" type="date" style="width:145px" title="Fin">
        </div>
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:10px">
          <input id="seP1H" type="number" value="72" style="width:95px" placeholder="1º Horas">
          <input id="seP1D" type="number" value="300" style="width:95px" placeholder="1º 💎">
          <input id="seP2H" type="number" value="48" style="width:95px" placeholder="2º Horas">
          <input id="seP2D" type="number" value="200" style="width:95px" placeholder="2º 💎">
          <input id="seP3H" type="number" value="24" style="width:95px" placeholder="3º Horas">
          <input id="seP3D" type="number" value="100" style="width:95px" placeholder="3º 💎">
          <button onclick="saveSeason()">Guardar Temporada</button>
          <button class="blue" onclick="resetSeasonForm()">Limpiar</button>
        </div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Temporada</th><th>Fechas</th><th>Premios Top 3</th><th>Estado / Podio</th><th>Acciones</th></tr></thead>
            <tbody id="seBody"></tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <h2>Premios de Ruleta y Cofres (Control Global)</h2>
        <input type="hidden" id="prId" value="">
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:8px">
          <select id="prEmoji" style="width:90px">
            <option value="🎁">🎁</option>
            <option value="💎">💎</option>
            <option value="⚡">⚡</option>
            <option value="🔥">🔥</option>
            <option value="🏆">🏆</option>
            <option value="👑">👑</option>
            <option value="💵">💵</option>
            <option value="🚀">🚀</option>
            <option value="🎯">🎯</option>
            <option value="☕">☕</option>
            <option value="🍕">🍕</option>
            <option value="🌟">🌟</option>
          </select>
          <input id="prTitle" placeholder="Nombre del premio (ej. +2 Horas PRO)" style="flex:2;min-width:180px">
          <select id="prType" onchange="togglePrizeFields()" style="width:165px">
            <option value="xp">⚡ Puntos XP</option>
            <option value="boost">🔥 Boost XP x2 (min)</option>
            <option value="diamonds">💎 Diamantes</option>
            <option value="time">⏱ Tiempo PRO</option>
            <option value="coupon">🎟️ Regalar Cupón</option>
          </select>
          <input id="prVal" type="number" value="100" style="width:95px" placeholder="Cantidad">
          <select id="prUnit" style="width:120px;display:none">
            <option value="minutes">Minutos</option>
            <option value="hours" selected>Horas</option>
            <option value="days">Días</option>
            <option value="weeks">Semanas</option>
            <option value="months">Meses</option>
          </select>
          <input id="prCoupon" placeholder="Código cupón (ej. VIP24H)" style="width:155px;display:none">
          <input id="prXp" type="hidden" value="100">
          <input id="prBoost" type="hidden" value="0">
          <input id="prOrder" type="number" value="1" style="width:70px" placeholder="Orden">
          <button onclick="savePrize()">Guardar Premio</button>
          <button class="blue" onclick="resetPrizeForm()">Limpiar</button>
        </div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Ícono</th><th>Premio</th><th>Tipo / Recompensa</th><th>Detalle</th><th>Acciones</th></tr></thead>
            <tbody id="prBody"></tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <h2>Tienda de Diamantes (Precios en 💎)</h2>
        <div class="row">
          <div><label>+6 horas PRO (💎)</label><input id="cfgShop6h" type="number" value="200" style="width:120px"></div>
          <div><label>+24 horas PRO (💎)</label><input id="cfgShop24h" type="number" value="500" style="width:120px"></div>
          <div><label>+72 horas PRO (💎)</label><input id="cfgShop72h" type="number" value="1200" style="width:120px"></div>
          <button onclick="saveShopConfig()" style="margin-top:16px">Guardar Precios</button>
        </div>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:8px">
          <h2 style="margin:0">Retos Weekend Blitz (Individual / Clan)</h2>
          <button type="button" class="blue" onclick="loadBlitzAdmin()">Actualizar Retos</button>
        </div>
        <div id="bzStatus" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:8px"></div>
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:8px">
          <input id="bzTitle" placeholder="Título (ej. Blitz Fin de Semana)" style="flex:2;min-width:170px">
          <input id="bzDesc" placeholder="Descripción corta" style="flex:2;min-width:170px">
          <select id="bzScope" style="width:125px">
            <option value="individual">Individual</option>
            <option value="clan">Clan</option>
          </select>
          <select id="bzMetric" style="width:125px">
            <option value="orders">Órdenes</option>
            <option value="earnings">USD Ganados</option>
            <option value="xp">XP</option>
          </select>
          <input id="bzTarget" type="number" min="1" value="25" placeholder="Meta" style="width:85px">
        </div>
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:10px">
          <label style="font-size:12px">Duración (h) <input id="bzDur" type="number" min="1" max="336" value="48" style="width:65px"></label>
          <label style="font-size:12px">Inicia en (h) <input id="bzStart" type="number" min="0" max="168" value="0" style="width:60px"></label>
          <label style="font-size:12px">Premio XP <input id="bzXp" type="number" min="0" value="300" style="width:70px"></label>
          <label style="font-size:12px">Premio 💎 <input id="bzDias" type="number" min="0" value="50" style="width:65px"></label>
          <label style="font-size:12px">Premio PRO (h) <input id="bzHrs" type="number" min="0" value="6" style="width:60px"></label>
          <button type="button" onclick="createBlitzChallenge()">Crear Reto Blitz</button>
        </div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>Título</th><th>Modo / Meta</th><th>Premio</th><th>Estado / Reclamos</th><th>Acciones</th></tr></thead>
            <tbody id="bzBody"></tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <div class="row" style="justify-content:space-between;margin-bottom:8px">
          <h2 style="margin:0">Clanes (Máx. 15) y Premios Top 3</h2>
          <button type="button" class="blue" onclick="loadClansAdmin()">Actualizar Clanes</button>
        </div>
        <div id="clPayStatus" role="status" aria-live="polite" style="font-size:12px;color:#b3b5bf;margin-bottom:8px"></div>
        <div class="row" style="flex-wrap:wrap;gap:8px;margin-bottom:10px">
          <input id="clTag" placeholder="Etiqueta única (ej. 2026-W52)" style="width:180px">
          <label style="font-size:12px">#1 h/💎 <input id="clP1H" type="number" value="24" style="width:52px"><input id="clP1D" type="number" value="150" style="width:58px"></label>
          <label style="font-size:12px">#2 h/💎 <input id="clP2H" type="number" value="12" style="width:52px"><input id="clP2D" type="number" value="90" style="width:58px"></label>
          <label style="font-size:12px">#3 h/💎 <input id="clP3H" type="number" value="6" style="width:52px"><input id="clP3D" type="number" value="50" style="width:58px"></label>
          <button type="button" onclick="rewardTopClans()">Premiar Top 3 Clanes</button>
        </div>
        <div style="overflow-x:auto">
          <table>
            <thead><tr><th>#</th><th>Clan</th><th>Código</th><th>Miembros</th><th>Ganancias</th><th>Órdenes / XP</th></tr></thead>
            <tbody id="clBody"></tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <h2>Misiones Diarias</h2>
        <div class="row">
          <input id="mTitle" placeholder="Título (ej. Racha Express)" style="flex:1;min-width:160px">
          <input id="mDesc" placeholder="Descripción" style="flex:1;min-width:160px">
          <input id="mTarget" type="number" value="5" style="width:90px" placeholder="Órdenes">
          <input id="mXp" type="number" value="100" style="width:85px" placeholder="XP">
          <input id="mDia" type="number" value="25" style="width:85px" placeholder="💎">
          <button onclick="createMission()">+ Crear Misión</button>
        </div>
        <table style="margin-top:10px">
          <thead><tr><th>Misión</th><th>Meta</th><th>Premio</th><th>Acción</th></tr></thead>
          <tbody id="mBody"></tbody>
        </table>
      </div>

      <div class="card" style="overflow-x:auto">
        <h2>Ranked Global — 16 Rangos, Niveles y Diamantes</h2>
        <table>
          <thead><tr><th>#</th><th>ID Usuario</th><th>Rango (16 Jerarquías)</th><th>Nivel / Diamantes</th><th>Ganancias</th><th>Órdenes / XP</th><th>Editar</th></tr></thead>
          <tbody id="rBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB CONFIG / REFERIDOS -->
    <div id="tab-config" class="section">
      <div class="card">
        <h2>Operaciones y versiones</h2>
        <label><input id="proMaintenance" type="checkbox"> Pausar nuevos inicios de sesión</label>
        <label>Versión mínima para iniciar sesión (0 = sin restricción)</label><input id="proMinVersion" type="number" min="0">
        <label>Novedades para los usuarios</label><textarea id="proNotes" maxlength="4000"></textarea>
        <div class="row"><button onclick="saveProPolicy()">Guardar política</button><button onclick="proRead('/admin/health-pro')">Diagnóstico</button><button onclick="proRead('/admin/activity-pro')">Auditoría</button><button onclick="exportProSummary()">Exportar resumen</button></div>
        <label>Recuperar únicamente política operativa desde un resumen exportado</label><input id="policyFile" type="file" accept="application/json,.json"><button onclick="restoreProPolicy()">Restaurar política</button>
        <div class="row"><button onclick="showOverviewPro()">Indicadores y actividad</button></div>
        <div id="proOverview" style="display:grid;gap:8px; margin:10px 0"></div>
        <pre id="proResult" style="white-space:pre-wrap;max-height:360px;overflow:auto"></pre>
        <a href="/admin/staff" target="_blank" rel="noopener">Portal de personal con permisos limitados</a>
      </div>
      <div class="card">
        <h2>Configuración de Referidos</h2>
        <p style="color:var(--muted);font-size:13px">Cambia las horas gratis que reciben tanto el invitador como el nuevo driver al registrarse con código.</p>
        <div class="row">
          <div>
            <label>Horas de premio por referido</label>
            <input id="cfgRefHours" type="number" value="24" style="width:180px">
          </div>
          <button onclick="saveConfig()" style="margin-top:16px">Guardar Configuración</button>
        </div>
      </div>

      <div class="card" style="overflow-x:auto">
        <h2>Top Invitadores (Ranking de Referidos)</h2>
        <table>
          <thead><tr><th>#</th><th>ID Usuario</th><th>Código</th><th>Invitados</th><th>Plan Actual</th></tr></thead>
          <tbody id="refRankBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB PAGOS -->
    <div id="tab-payments" class="section">
      <div class="card">
        <h2>Crear Cupón Multi-Tipo (Descuento, Dinero, Tiempo, Diamantes, XP)</h2>
        <div class="row" style="flex-wrap:wrap;gap:8px">
          <input id="cpCode" placeholder="Código (ej. VIP7DIAS)" style="width:155px">
          <select id="cpType" onchange="toggleCouponFields()" style="width:185px">
            <option value="percent">% Descuento (Stripe)</option>
            <option value="fixed_usd">$ Dinero OFF (Stripe)</option>
            <option value="time">⏱ Tiempo Gratis (Plan)</option>
            <option value="diamonds">💎 Diamantes Gratis</option>
            <option value="xp">⚡ Puntos XP</option>
            <option value="boost_xp">🔥 Boost XP x2 (min)</option>
          </select>
          <input id="cpPct" type="number" step="0.01" value="20" min="1" style="width:105px" placeholder="Valor">
          <select id="cpUnit" style="width:125px;display:none">
            <option value="minutes">Minutos</option>
            <option value="hours" selected>Horas</option>
            <option value="days">Días</option>
            <option value="weeks">Semanas</option>
            <option value="months">Meses</option>
          </select>
          <select id="cpTier" style="width:115px;display:none">
            <option value="pro" selected>Plan PRO</option>
            <option value="elite">Plan ÉLITE</option>
            <option value="basic">Plan BÁSICO</option>
          </select>
          <input id="cpMax" type="number" value="50" min="1" style="width:95px" placeholder="Usos máx">
          <input id="cpDays" type="number" value="7" min="0" style="width:120px" placeholder="Expira (días)">
          <button onclick="createCoupon()">+ Crear Cupón</button>
        </div>
        <table style="margin-top:12px">
          <thead><tr><th>Código</th><th>Beneficio</th><th>Usos</th><th>Expira</th><th>Acción</th></tr></thead>
          <tbody id="cpBody"></tbody>
        </table>
      </div>

      <div class="card" style="overflow-x:auto">
        <div class="row" style="justify-content:space-between;margin-bottom:10px">
          <h2 style="margin:0">Historial de Pagos Stripe</h2>
          <button onclick="exportPaymentsCsv()">Exportar CSV</button>
        </div>
        <table>
          <thead><tr><th>Fecha</th><th>Correo / Device</th><th>Plan</th><th>Monto</th><th>Horas</th></tr></thead>
          <tbody id="pBody"></tbody>
        </table>
      </div>
    </div>

    <!-- TAB FUNCIONES POR PESTAÑA -->
    <div id="tab-features" class="section">
      <div class="card">
        <h2>Crear / Editar Función de Pestaña</h2>
        <input type="hidden" id="fId" value="">
        <div class="row" style="flex-wrap:wrap;gap:8px">
          <select id="fTab" style="width:170px">
            <option value="FILTERS">FILTERS (Filtros y AR)</option>
            <option value="BUBBLE">BUBBLE (Burbuja)</option>
            <option value="VOICE">VOICE (Voz)</option>
            <option value="ROUTES">ROUTES (Rutas)</option>
            <option value="HISTORY">HISTORY (Historial)</option>
            <option value="STORES">STORES (Restaurantes)</option>
            <option value="ORDER_ASSIST">ORDER_ASSIST (Asistente)</option>
            <option value="PROMOS">PROMOS (Promociones)</option>
            <option value="MESSAGES">MESSAGES (Mensajes)</option>
            <option value="GATES">GATES (Portones)</option>
            <option value="GAMIFICATION">GAMIFICATION (Niveles)</option>
            <option value="MOTIVATION">MOTIVATION (Retos)</option>
            <option value="PROTECTION">PROTECTION (Protección)</option>
            <option value="THEMES">THEMES (Apariencia)</option>
          </select>
          <input id="fKey" placeholder="Clave única (ej. smart_alerts)" style="width:180px">
          <input id="fTitle" placeholder="Título visible" style="width:200px">
          <select id="fTier" style="width:120px">
            <option value="free">Plan: FREE</option>
            <option value="basic">Plan: BASIC</option>
            <option value="pro">Plan: PRO</option>
            <option value="elite">Plan: ELITE</option>
          </select>
          <input id="fBadge" placeholder="Badge (ej. PRO / NUEVO)" style="width:140px">
          <input id="fOrder" type="number" value="1" style="width:80px" placeholder="Orden">
          <label style="display:flex;align-items:center;gap:4px;font-size:13px"><input id="fEnabled" type="checkbox" checked> Activa</label>
        </div>
        <div class="row" style="margin-top:8px;gap:8px">
          <input id="fDesc" placeholder="Descripción corta para el usuario" style="flex:2">
          <input id="fCfg" placeholder='Config JSON (ej. {"limit":5})' value="{}" style="flex:1">
          <button onclick="saveFeature()">Guardar Función</button>
          <button class="blue" onclick="resetFeatureForm()">Limpiar</button>
        </div>
      </div>

      <div class="card" style="overflow-x:auto">
        <div class="row" style="justify-content:space-between;margin-bottom:8px">
          <h2>Funciones Configuradas</h2>
          <button class="blue" onclick="loadFeatures()">↻ Recargar</button>
        </div>
        <table>
          <thead><tr><th>Pestaña</th><th>Función</th><th>Plan / Badge</th><th>Estado</th><th>Acciones</th></tr></thead>
          <tbody id="fBody"></tbody>
        </table>
      </div>
    </div>
  </main>
</div>

<!-- MODAL EDITAR USUARIO COMPLETO -->
<div class="modal-bg" id="editModal" onclick="if(event.target===this)closeEdit()">
  <div class="modal modal-pro">
    <div class="ep-header">
      <div class="ep-top">
        <div class="ep-avatar" id="epAvatar">DP</div>
        <div class="ep-meta">
          <h2 class="ep-title" id="epHeaderTitle">Expediente de Usuario</h2>
          <div class="ep-sub" id="epHeaderMeta">Cargando perfil...</div>
        </div>
        <div class="ep-quick">
          <button type="button" class="emerald" onclick="quickModalGrant220(24)">+24h</button>
          <button type="button" class="blue" onclick="quickModalGrant220(168)">+7d</button>
          <button type="button" class="amber" onclick="repairModalKv220()">Reparar KV</button>
          <button type="button" class="gray" onclick="closeEdit()">✕</button>
        </div>
      </div>
    </div>
    <input type="hidden" id="eId">
    <div class="ep-tabs" role="tablist">
      <button type="button" class="ep-tab active" data-eptab="profile" onclick="switchEditTab220('profile',this)">👤 Perfil</button>
      <button type="button" class="ep-tab" data-eptab="wallet" onclick="switchEditTab220('wallet',this)">👛 Wallet y Plan</button>
      <button type="button" class="ep-tab" data-eptab="progress" onclick="switchEditTab220('progress',this)">🏆 Progreso</button>
      <button type="button" class="ep-tab" data-eptab="security" onclick="switchEditTab220('security',this)">🛡️ Seguridad</button>
      <button type="button" class="ep-tab" data-eptab="history" onclick="switchEditTab220('history',this)">🕒 Historial y Notas</button>
    </div>
    <div class="ep-body">
      <div id="ep-pane-profile" class="ep-pane active">
        <div class="grid2">
          <div><label>ID de Usuario (Login)</label><input id="eUsername" style="width:100%"></div>
          <div><label>Rol</label><select id="eRole" style="width:100%"><option value="user">Driver (Normal)</option><option value="admin">Admin Principal</option></select></div>
          <div><label>Correo</label><input id="eEmail" style="width:100%"></div>
          <div><label>Nombre</label><input id="eName" style="width:100%"></div>
          <div><label>Teléfono</label><input id="ePhone" style="width:100%"></div>
          <div><label>Cuenta Verificada (Insignia Azul)</label><select id="eVerified" style="width:100%"><option value="0">No</option><option value="1">Sí (Verificado ✓)</option></select></div>
          <div><label>Device ID</label><input id="eDevice" style="width:100%"></div>
          <div><label>Nueva Contraseña (opcional)</label><input id="ePass" type="password" autocomplete="new-password" placeholder="Vacío = sin cambios" style="width:100%"></div>
        </div>
      </div>

      <div id="ep-pane-wallet" class="ep-pane">
        <div class="ep-wallet-grid">
          <div class="ep-wstat"><span>Saldo USD</span><b id="epWUsd">$0.00</b></div>
          <div class="ep-wstat"><span>Bono Promo</span><b id="epWPromo">$0.00</b></div>
          <div class="ep-wstat"><span>DP Tokens</span><b id="epWTokens">0</b></div>
          <div class="ep-wstat"><span>Pases en Bóveda</span><b id="epWPasses">0</b></div>
          <div class="ep-wstat"><span>Estado Wallet</span><b id="epWState">ACTIVA</b></div>
        </div>
        <div class="grid2" style="margin-bottom:14px">
          <div><label>Plan (Tier)</label><select id="eTier" style="width:100%"><option value="none">NONE</option><option value="basic">BASIC</option><option value="pro">PRO</option><option value="elite">ELITE</option></select></div>
          <div><label>Sumar/Restar Horas Licencia</label><input id="eAddHours" type="number" value="0" style="width:100%"></div>
        </div>
        <div style="background:#0c111c;border:1px solid rgba(56,189,248,.28);border-radius:12px;padding:12px">
          <label style="color:#38bdf8;font-size:12px;margin-bottom:8px">Ajuste Directo al Ledger de Wallet / Otorgar Pase</label>
          <div class="row" style="gap:8px;margin-bottom:8px">
            <select id="epAdjAsset" style="flex:1;min-width:150px">
              <option value="usd_cents">Saldo USD (centavos, ej. 500 = $5)</option>
              <option value="promo_cents">Bono Promo (centavos)</option>
              <option value="dp_tokens">DP Tokens</option>
              <option value="pass_12h">Otorgar Pase 12h PRO</option>
              <option value="pass_24h">Otorgar Pase 24h PRO</option>
              <option value="pass_48h">Otorgar Pase 48h PRO</option>
              <option value="pass_7d">Otorgar Pase 7d PRO</option>
            </select>
            <input id="epAdjAmt" type="number" value="500" style="width:110px" placeholder="Monto (+ o -)">
          </div>
          <div class="row" style="gap:8px">
            <input id="epAdjNote" placeholder="Motivo obligatorio del ajuste..." style="flex:1;min-width:180px">
            <button type="button" class="emerald" onclick="applyWalletAdjust220()">Aplicar Ajuste</button>
            <button type="button" class="amber" id="epFreezeBtn" onclick="toggleFreezeWallet220()">Congelar Wallet</button>
          </div>
          <div id="epWalletMsg" style="font-size:11px;color:#9aa4b8;margin-top:6px"></div>
        </div>
      </div>

      <div id="ep-pane-progress" class="ep-pane">
        <div class="grid2">
          <div><label>Rango (calculado a partir de XP)</label><select disabled id="eRank" style="width:100%"></select></div>
          <div><label>Nivel (calculado a partir de XP)</label><input readonly id="eLevel" type="number" min="1" max="100" style="width:100%"></div>
          <div><label>Diamantes</label><input id="eDiamonds" type="number" min="0" style="width:100%"></div>
          <div><label>Puntos XP</label><input id="eXp" type="number" style="width:100%"></div>
          <div><label>Ganancias Totales ($)</label><input id="eEarnings" type="number" step="0.01" style="width:100%"></div>
          <div><label>Órdenes Aceptadas</label><input id="eOrders" type="number" style="width:100%"></div>
          <div><label>Código de Referido</label><input id="eRefCode" style="width:100%"></div>
          <div><label>Cantidad de Referidos</label><input id="eRefCount" type="number" style="width:100%"></div>
        </div>
      </div>

      <div id="ep-pane-security" class="ep-pane">
        <div class="grid2">
          <div><label>Bloqueo Permanente</label><select id="eBlocked" style="width:100%"><option value="0">No</option><option value="1">Sí (Permanente)</option></select></div>
          <div><label>Bloqueo Temporal (Horas, 0=quitar)</label><input id="eBlockHours" type="number" min="0" max="8760" placeholder="Vacío = sin cambio" style="width:100%"></div>
        </div>
        <div style="margin-top:14px;padding:12px;background:#0c111c;border:1px solid rgba(148,163,184,.2);border-radius:12px">
          <div id="epKvSummary" style="font-size:12px;color:#cbd5e1;margin-bottom:8px">Sincronización D1 ↔ KV: sin consultar.</div>
          <div class="row" style="gap:8px">
            <button type="button" class="blue" onclick="repairModalKv220()">Resincronizar KV</button>
            <button type="button" class="red" onclick="revokeModalSession220()">Revocar Sesión Activa</button>
          </div>
        </div>
      </div>

      <div id="ep-pane-history" class="ep-pane">
        <label style="font-size:12px;color:#38bdf8;margin-bottom:6px">Notas de Soporte / Historial del Conductor</label>
        <div class="row" style="margin-bottom:8px">
          <input id="eNewNote" placeholder="Escribe una nota interna (ej. pidió reembolso, cambio de equipo...)" style="flex:1">
          <button class="blue" type="button" onclick="addUserNote()">+ Nota</button>
        </div>
        <div id="eNotesList" style="max-height:150px;overflow-y:auto;display:flex;flex-direction:column;gap:6px;margin-bottom:12px"></div>
        <label style="font-size:12px;color:#4ade80;margin-bottom:6px">Últimos Movimientos de Wallet</label>
        <div id="epUserTxList" style="max-height:160px;overflow-y:auto;display:flex;flex-direction:column;gap:6px;font-size:12px;color:#cbd5e1"></div>
      </div>
    </div>
    <div class="ep-footer">
      <button type="button" class="gray" onclick="closeEdit()">Cancelar</button>
      <button type="button" class="emerald" onclick="saveEditUser()">Guardar Cambios</button>
    </div>
  </div>
</div>

<div class="cmd-bg" id="cmdPaletteBg" onclick="if(event.target===this)closeCmdPalette()">
  <div class="cmd-box" role="dialog" aria-label="Buscador global">
    <div class="row" style="justify-content:space-between;margin-bottom:8px">
      <strong style="font-size:14px;color:#f8fafc">Buscador Rápido Admin (⌘K / Ctrl+K)</strong>
      <button type="button" class="gray" style="padding:4px 10px" onclick="closeCmdPalette()">ESC</button>
    </div>
    <input id="cmdPaletteInput" class="cmd-input" placeholder="Busca usuario, correo, cupón, ticket, clan o pestaña..." oninput="renderCmdPalette()">
    <div id="cmdPaletteList" class="cmd-list"></div>
  </div>
</div>

<script>
/* DP_NAV_2128 */
;(() => {
 if(typeof document==="undefined" || typeof document.querySelector!=="function")return;
 const nav=document.querySelector("#panel .sidebar nav.tabs");
 if(!nav || !nav.parentNode || !nav.children || !document.createElement || document.getElementById("dpAppearance2128"))return;
 const styles=[
  ["Obsidian Telemetry","#080e19","#111d30","#6ab9ff","12px","01234","left"],
  ["Cobalt Glass HUD","#040e25","#10285a","#67e8f9","20px 5px","03124","grid"],
  ["Carbon Amber Pro","#100e0b","#241d15","#fbbf24","4px 14px 14px 4px","10423","right"],
  ["Neon Cyber Tactical","#0d071b","#211435","#e879f9","2px","40231","top"],
  ["iOS Platinum Light","#e8eef7","#ffffff","#075cad","18px","03412","left"],
  ["Stealth OLED Pure","#000000","#0b0b0b","#c7f9e7","3px","04123","dense"],
  ["Liquid Glass Pro","#061b22","#10333f","#5eead4","26px","30214","right"],
  ["Hyper Racing HUD","#150a0f","#2b151b","#ff818e","3px 17px","02143","grid"],
  ["Solar Gold","#151108","#2a2113","#ffda75","20px 20px 6px 6px","12034","top"],
  ["Cyber Cobalt","#050d22","#102047","#91acff","8px","40312","dense"]
 ];
 const group=[];
 for(const child of Array.from(nav.children)){
   if(child.classList.contains("sb-group-lbl")) group.push([]);
   if(group.length) group[group.length-1].push(child);
 }
 const tools=document.createElement("div");
 tools.id="dpAppearance2128";
 const select=document.createElement("select");
 select.setAttribute("aria-label","Apariencia del panel");
 styles.forEach((row,i)=>select.add(new Option(row[0],String(i))));
 const search=document.createElement("input");
 search.type="search";search.placeholder="Filtrar pestañas";search.setAttribute("aria-label","Filtrar pestañas");
 tools.append(select,search);
 nav.before(tools);
 const root=document.documentElement;
 function apply(i){
   if(!Number.isInteger(i)||!styles[i])i=0;
   select.value=String(i);
   const [name,bg,box,accent,radius,order,layout]=styles[i];
   root.dataset.dpstyle=String(i);root.dataset.dpmenu=layout;
   const values={bg,box,accent,radius,ink:i===4?"#152439":"#f1f6ff",muted:i===4?"#475569":"#bbc9dc",duration:(160+i*19)+"ms"};
   Object.entries(values).forEach(([k,v])=>root.style.setProperty("--dp-"+k,v));
   if(group.length===5) for(const index of order) nav.append(...group[Number(index)]);
   try{localStorage.setItem("dp.appearance.v1",String(i))}catch{}
 }
 let initial=0;
 try{initial=Number(localStorage.getItem("dp.appearance.v1"))}catch{}
 apply(initial);
 select.onchange=()=>apply(Number(select.value));
 const clean=s=>s.toLowerCase().normalize("NFD").replace(/[\\u0300-\\u036f]/g,"");
 search.oninput=()=>{
   const q=clean(search.value.trim());
   for(const [head,...buttons] of group){
     buttons.forEach(btn=>btn.classList.toggle("dp-filtered",!!q&&!clean(btn.textContent).includes(q)));
     head.classList.toggle("dp-filtered",!!q&&buttons.every(b=>b.classList.contains("dp-filtered")));
   }
 };
})();
const $ = id => document.getElementById(id);
const RANKS = ${JSON.stringify(RANKS_16)};
$("eRank").innerHTML = RANKS.map(r => \`<option value="\${r}">\${r}</option>\`).join("");
let CACHE = { users: [], payments: [], announcements: [], config: {} };
try { localStorage.removeItem("dp_admin_key"); } catch (_) {}
let adminKey = "";
let updating = false;
const pendingWrites = new Set();
const safeText = v => String(v ?? "").replace(/[&<>"']/g, ch => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[ch]));
function csvCell(v) {
  let str = String(v ?? "");
  if (["=", "+", "-", "@"].includes(str.trimStart()[0])) str = "'" + str;
  return '"' + str.replace(/"/g, '""') + '"';
}
window.addEventListener("unhandledrejection", e => { showToast("Error: " + String(e.reason?.message || e.reason), "err"); });


function showTab(name, el) {
  var targetSec = $("tab-" + name);
  if (!targetSec) return;
  document.querySelectorAll(".section").forEach(function(s) { s.classList.remove("active"); });
  document.querySelectorAll(".tab").forEach(function(t) { t.classList.remove("active"); });
  document.querySelectorAll(".m-bnav-btn").forEach(function(b) { b.classList.remove("active"); });
  targetSec.classList.add("active");
  var sideBtn = el || (typeof document.querySelector === "function" ? document.querySelector('.sidebar .tab[data-tab="' + name + '"]') : null);
  if (sideBtn) {
    sideBtn.classList.add("active");
    document.querySelectorAll(".tab").forEach(function(t) { t.setAttribute("aria-pressed", String(t === sideBtn)); });
    var titleTxt = sideBtn.textContent.trim();
    if ($("currentSection")) $("currentSection").textContent = titleTxt;
    if ($("mSectionTitle")) $("mSectionTitle").textContent = titleTxt;
  }
  var mobBtn = typeof document.querySelector === "function" ? document.querySelector('.m-bnav-btn[data-mtab="' + name + '"]') : null;
  if (mobBtn) mobBtn.classList.add("active");
  if (name === "features") loadFeatures();
  if (name === "ranked") { loadSeasons(); loadPrizes(); loadBlitzAdmin(); loadClansAdmin(); }
  if (name === "audit") { loadAuditMetrics(); loadSaasMetrics(); loadOcrAdmin(); loadChurnAdmin(); }
  if (name === "tickets") loadTickets();
  if (name === "alerts") loadAlerts();
  if (name === "community212") loadCommunity212();
  if (name === "commercial213") loadCommercial213();
  if (name === "ops218") { loadOpsCenter218(); loadKvInspector218(); loadFlashAdmin218(); loadDuelsAdmin218(); }
  if (name === "sales224") loadSalesCenter224();
  if (name === "wallet220") loadWalletAdmin220();
  if (name === "store220") loadStoreAdmin220();
  if (name === "ux220") loadUxAdmin220();
  if (typeof closeMobileDrawer === "function") closeMobileDrawer();
  if (document.body && document.body.classList && document.body.classList.contains("mobile-view")) {
    try { window.scrollTo({ top: 0, behavior: "smooth" }); } catch (_) { try { window.scrollTo(0, 0); } catch (__) {} }
  }
}

async function api(path, body, otp) {
  const key = adminKey || String($("key").value || "").trim();
  if (!key) throw new Error("Ingresa tu clave administrativa.");
  const mutation = body !== undefined;
  const fingerprint = path + JSON.stringify(body ?? null);
  if (mutation && pendingWrites.has(fingerprint)) throw new Error("Operación ya en curso.");
  if (mutation) pendingWrites.add(fingerprint);
  try {
    const res = await fetch(path, {
      method: mutation ? "POST" : "GET", cache: "no-store",
      headers: { "Content-Type": "application/json", "x-admin-key": key, ...(otp ? {"x-dp-otp":otp} : {}) },
      body: mutation ? JSON.stringify(body) : undefined
    });
    const data = await res.json().catch(() => null);
    if (!res.ok || !data || data.error) throw new Error(data?.error || (res.status === 401 ? "Clave administrativa inválida" : "Respuesta inválida: " + res.status));
    if (mutation) showToast("Cambios guardados.", "ok");
    return data;
  } finally { if (mutation) pendingWrites.delete(fingerprint); }
}

async function loadData() {
  if (updating) return;
  updating = true;
  const loginKey = $("key").value.trim();
  $("key").disabled = true;
  try {
    $("syncStatus").textContent = "Sincronizando…";
    $("msg").textContent = "Cargando...";
    CACHE = await api("/admin/dashboard");
    if (!adminKey) { adminKey = loginKey; $("key").value = ""; showToast("Sesión iniciada", "ok"); }
    $("loginGate").style.display = "none"; $("panel").classList.add("visible");
    $("msg").textContent = "Conectado correctamente.";
    loadSeasons().catch(() => {});
    loadPrizes().catch(() => {});
    $("sUsers").textContent = CACHE.users.length;
    $("sBlocked").textContent = CACHE.users.filter(isBlocked).length;
    $("sExpiring").textContent = CACHE.users.filter(isExpiring).length;
    $("sActive").textContent = CACHE.users.filter(u => !u.is_blocked && !(u.blocked_until_ms > Date.now()) && (u.role === "admin" || u.expires_at_ms > Date.now())).length;
    $("sAdmins").textContent = CACHE.users.filter(u => u.role === "admin").length;
    $("sRefHours").textContent = (CACHE.config.referral_reward_hours || "24") + "h";
    $("cfgRefHours").value = CACHE.config.referral_reward_hours || "24";
    $("proMaintenance").checked=CACHE.config.maintenance_mode==="1";
    $("proMinVersion").value=CACHE.config.minimum_version_code||"0";
    $("proNotes").value=CACHE.config.release_notes||"";
    $("bTitle").value = CACHE.config.login_banner_title || "";
    $("bText").value = CACHE.config.login_banner_text || "";
    renderUsers(); renderRanked(); renderAnnouncements(); renderPayments(); renderCoupons(); renderMissions(); loadAlerts(); loadTickets(); renderRefRanking();
    $("sSeason").textContent = "Temporada " + (CACHE.config.season_number || "1");
    $("cfgShop6h").value = CACHE.config.shop_6h_diamonds || "200";
    $("cfgShop24h").value = CACHE.config.shop_24h_diamonds || "500";
    $("cfgShop72h").value = CACHE.config.shop_72h_diamonds || "1200";
    $("syncStatus").textContent = "Actualizado " + new Date().toLocaleTimeString();
  } catch (e) {
    $("msg").textContent = "Error: " + e.message;
    $("syncStatus").textContent = "Error de sincronización";
    showToast(e.message, "err");
  } finally { updating = false; $("key").disabled = false; }
}

let userPage=0;
const isBlocked = u => Boolean(u.is_blocked) || Number(u.blocked_until_ms || 0)>Date.now();
const isActive = u => !isBlocked(u) && (u.role === "admin" || Number(u.expires_at_ms)>Date.now());
const isExpiring = u => u.role !== "admin" && isActive(u) && Number(u.expires_at_ms)-Date.now()<=172800000;
function filteredUsers(){
  const q=$("searchUser").value.trim().toLowerCase(), status=$("userStatusFilter").value, sort=$("userSort").value;
  const list=CACHE.users.filter(u => [u.username,u.email,u.name,u.device_id].some(x=>String(x||"").toLowerCase().includes(q)) &&
    (status==="all" || (status==="active"&&isActive(u)) || (status==="blocked"&&isBlocked(u)) || (status==="expiring"&&isExpiring(u)) || (status==="inactive"&&!isBlocked(u)&&!isActive(u)) || (status==="online"&&Date.now()-Number(u.last_seen_ms||0)>=0&&Date.now()-Number(u.last_seen_ms||0)<=45000)));
  const expiry=u=>Number(u.expires_at_ms)>Date.now()?Number(u.expires_at_ms):Number.MAX_SAFE_INTEGER;
  return list.sort((a,b)=>sort==="seen"?Number(b.last_seen_ms||0)-Number(a.last_seen_ms||0):sort==="expiry"?expiry(a)-expiry(b):sort==="xp"?Number(b.xp_points||0)-Number(a.xp_points||0):Number(b.id)-Number(a.id));
}
function resetUserPage(){ userPage=0; renderUsers(); }
function changeUserPage(delta){ userPage+=delta; renderUsers(); }
function renderUsers() {
  const all=filteredUsers(), size=Number($("userPageSize").value)||25;
  userPage=Math.max(0,Math.min(userPage,Math.ceil(all.length/size)-1));
  const list=all.slice(userPage*size,(userPage+1)*size);
  $("userCount").textContent=all.length ? (userPage*size+1)+"–"+Math.min(all.length,(userPage+1)*size)+" de "+all.length : "Sin resultados";
  $("prevUsers").disabled=userPage===0;
  $("nextUsers").disabled=(userPage+1)*size>=all.length;
  $("uBody").innerHTML = list.map(u => {
    const tempBlk = Number(u.blocked_until_ms || 0) > Date.now();
    const active = !u.is_blocked && !tempBlk && (u.role === "admin" || u.expires_at_ms > Date.now());
    const exp = u.role === "admin" ? "ILIMITADO" : (u.expires_at_ms > 0 ? new Date(u.expires_at_ms).toLocaleString() : "-");
    const badge = u.is_blocked ? '<span class="badge off">BLOQUEADO</span>' :
                  tempBlk ? '<span class="badge warn">TEMP: ' + new Date(u.blocked_until_ms).toLocaleTimeString() + '</span>' :
                  active ? '<span class="badge ok">ACTIVO</span>' : '<span class="badge off">SIN PLAN</span>';
    const roleTag = u.role === "admin" ? ' <span class="badge adm">ADMIN</span>' : '';
    const verTag = u.is_verified ? ' <span class="badge" style="background:#0369a1;color:#e0f2fe">✓ VERIFICADO</span>' : '';
    const lastSeen = Number(u.last_seen_ms || 0);
    const diffSec = lastSeen > 0 ? Math.floor((Date.now() - lastSeen) / 1000) : -1;
    const onlineTag = (diffSec >= 0 && diffSec <= 45)
      ? ' <span class="badge" style="background:#065f46;color:#6ee7b7">● En línea</span>'
      : (diffSec > 45 ? ' <span class="badge" style="background:#1e293b;color:#94a3b8">Hace ' + Math.max(1, Math.floor(diffSec / 60)) + 'm</span>' : '');
    const otpTag = Number(u.reset_expires_ms || 0) > Date.now() ? '<button class="blue" onclick="revealResetCode(' + Number(u.id) + ')">Recuperación pendiente</button>' : '';
    const sessStartStr = Number(u.session_started_ms || 0) > 0 ? new Date(Number(u.session_started_ms)).toLocaleTimeString([], {hour:"2-digit", minute:"2-digit"}) : "-";
    const sessMin = Math.floor(Number(u.session_duration_ms || 0) / 60000);
    const dailyMin = Math.floor(Number(u.daily_online_ms || 0) / 60000);
    const devInfo = [u.app_version ? "v" + u.app_version : "", u.device_model || ""].filter(Boolean).join(" • ");
    const acLine = '<br><small style="color:#38bdf8">🤖 ✓' + Number((u.autoclick_accept||0)) + ' • ✕' + Number((u.autoclick_reject||0)) + ' • 🧭' + Number((u.autoclick_nav||0)) + ' • 💬' + Number((u.autoclick_msg||0)) + '</small>';
    const sessLine = '<br><small style="color:#94a3b8">⏱ Inicio: ' + sessStartStr + ' • Sesión: ' + sessMin + 'm • Hoy: ' + dailyMin + 'm' + (devInfo ? ' • ' + safeText(devInfo) : '') + '</small>';
    return \`<tr>
      <td><b>\${safeText(u.username || "DP-" + u.id)}</b>\${roleTag}\${verTag}\${onlineTag}\${otpTag}<br><small>\${safeText(u.email)}</small><br><small style="color:#64748b">\${safeText(u.device_id || "-")}</small>\${sessLine}\${acLine}</td>
      <td><b>\${safeText((u.tier || "none").toUpperCase())}</b><br><small>\${exp}</small></td>
      <td><span class="badge rank">\${safeText((u.rank_tier === "Leyenda" ? "Cósmico" : (u.rank_tier || "Bronce")))}</span><br><small>Nv.\${Number(u.user_level||1)} • 💎 \${Number(u.diamonds||0)}</small></td>
      <td><code>\${safeText(u.referral_code || "-")}</code><br><small>Invitados: \${Number(u.referral_count || 0)}</small></td>
      <td>\${badge}</td>
      <td class="row">
        <button class="blue" onclick="openEdit(\${Number(u.id)})">Editar</button>
        <button onclick="quickGrantById(\${Number(u.id)},24)">+24h</button>
        <button class="blue" onclick="revokeProSession(\${Number(u.id)})">Cerrar sesión</button>
        <button class="red" onclick="deleteUserById(\${Number(u.id)})">Borrar</button>
      </td>
    </tr>\`;
  }).join("");
}

function renderRefRanking() {
  const tb = $("refRankBody");
  if (!tb) return;
  const top = [...(CACHE.users || [])]
    .filter(u => Number(u.referral_count || 0) > 0)
    .sort((a, b) => Number(b.referral_count || 0) - Number(a.referral_count || 0))
    .slice(0, 30);
  if (!top.length) {
    tb.innerHTML = '<tr><td colspan="5" style="color:#94a3b8;text-align:center">Aún no hay referidos registrados.</td></tr>';
    return;
  }
  tb.innerHTML = top.map((u, i) =>
    '<tr>'
    + '<td><b>#' + (i + 1) + '</b></td>'
    + '<td><b>' + safeText((u.username || ("DP-" + u.id))) + '</b><br><small style="color:#94a3b8">' + safeText((u.email || "")) + '</small></td>'
    + '<td><code>' + safeText((u.referral_code || "-")) + '</code></td>'
    + '<td><span class="badge ok">' + Number(u.referral_count || 0) + ' invitados</span></td>'
    + '<td><b>' + safeText(String(u.tier || "none").toUpperCase()) + '</b></td>'
    + '</tr>'
  ).join("");
}

function renderRanked() {
  const sorted = [...CACHE.users].sort((a,b) => (b.total_earnings||0) - (a.total_earnings||0));
  $("rBody").innerHTML = sorted.map((u, i) => \`<tr>
    <td><b>#\${i+1}</b></td>
    <td><b>\${safeText(u.username || "DP-" + u.id)}</b></td>
    <td><span class="badge rank">\${safeText((u.rank_tier === "Leyenda" ? "Cósmico" : (u.rank_tier || "Bronce")))}</span></td>
    <td>Nv.\${Number(u.user_level||1)} • 💎 \${Number(u.diamonds||0)}</td>
    <td><b>$\${Number(u.total_earnings||0).toFixed(2)}</b></td>
    <td>\${Number(u.accepted_orders||0)} ord • \${Number(u.xp_points||0)} XP</td>
    <td><button class="blue" onclick="openEdit(\${Number(u.id)})">Editar</button></td>
  </tr>\`).join("");
}

let CACHE_PRIZES = [];
function togglePrizeFields() {
  const t = $("prType") ? $("prType").value : "xp";
  if ($("prUnit")) $("prUnit").style.display = (t === "time") ? "inline-block" : "none";
  if ($("prCoupon")) $("prCoupon").style.display = (t === "coupon") ? "inline-block" : "none";
  if ($("prVal")) $("prVal").style.display = (t === "coupon") ? "none" : "inline-block";
}
function formatPrizeReward(p) {
  const t = p.reward_type || (Number(p.boost_minutes || 0) > 0 ? "boost" : "xp");
  const v = Number(p.reward_value || 0);
  const unitMap = { minutes: "min", hours: "horas", days: "días", weeks: "semanas", months: "meses" };
  if (t === "time") return "⏱ +" + v + " " + (unitMap[p.time_unit] || "horas") + " PRO";
  if (t === "coupon") return "🎟️ Cupón: " + (p.coupon_code || "-");
  if (t === "diamonds") return "💎 +" + v + " Diamantes";
  if (t === "boost") return "🔥 Boost x2 (" + (v || p.boost_minutes || 15) + " min)";
  return "⚡ +" + (v || p.bonus_xp || 100) + " XP";
}
async function loadPrizes() {
  const data = await api("/admin/prizes");
  CACHE_PRIZES = data.prizes || [];
  $("prBody").innerHTML = CACHE_PRIZES.map(p => '<tr>'
    + '<td style="font-size:20px">' + safeText((p.emoji || '🎁')) + '</td>'
    + '<td><b>' + safeText(p.title) + '</b></td>'
    + '<td><span class="badge rank">' + safeText(formatPrizeReward(p)) + '</span></td>'
    + '<td>Orden #' + Number(p.sort_order || 0) + '</td>'
    + '<td class="row"><button class="blue" onclick="editPrize(' + Number(p.id) + ')">Editar</button><button class="red" onclick="deletePrize(' + Number(p.id) + ')">Borrar</button></td>'
    + '</tr>').join("");
}
function editPrize(id) {
  const p = CACHE_PRIZES.find(x => x.id === id);
  if (!p) return;
  $("prId").value = p.id;
  $("prEmoji").value = p.emoji || "🎁";
  $("prTitle").value = p.title || "";
  const t = p.reward_type || (Number(p.boost_minutes || 0) > 0 ? "boost" : "xp");
  if ($("prType")) $("prType").value = t;
  if ($("prVal")) $("prVal").value = p.reward_value || p.bonus_xp || p.boost_minutes || 100;
  if ($("prUnit")) $("prUnit").value = p.time_unit || "hours";
  if ($("prCoupon")) $("prCoupon").value = p.coupon_code || "";
  $("prOrder").value = p.sort_order || 0;
  togglePrizeFields();
}
function resetPrizeForm() {
  $("prId").value = ""; $("prEmoji").value = "🎁"; $("prTitle").value = "";
  if ($("prType")) $("prType").value = "xp";
  if ($("prVal")) $("prVal").value = 100;
  if ($("prUnit")) $("prUnit").value = "hours";
  if ($("prCoupon")) $("prCoupon").value = "";
  $("prOrder").value = 1;
  togglePrizeFields();
}
async function savePrize() {
  const t = $("prType") ? $("prType").value : "xp";
  const val = Number($("prVal") ? $("prVal").value : 0);
  const payload = {
    id: $("prId").value ? Number($("prId").value) : null,
    emoji: $("prEmoji").value || "🎁",
    title: $("prTitle").value.trim(),
    reward_type: t,
    reward_value: val,
    time_unit: $("prUnit") ? $("prUnit").value : "hours",
    coupon_code: $("prCoupon") ? $("prCoupon").value.trim().toUpperCase() : "",
    bonus_xp: t === "xp" ? val : 0,
    boost_minutes: t === "boost" ? val : 0,
    sort_order: Number($("prOrder").value || 0)
  };
  if (!payload.title) return alert("Escribe un nombre para el premio.");
  try {
    await api("/admin/prize", payload);
    resetPrizeForm();
    await loadPrizes();
    showToast("Premio guardado.", "ok");
  } catch (e) {
    alert("Error al guardar premio: " + (e.message || e));
  }
}
async function deletePrize(id) {
  if (!confirm("¿Eliminar este premio de la ruleta?")) return;
  try {
    await api("/admin/delete-prize", { id });
    await loadPrizes();
  } catch (e) {
    alert("Error al eliminar premio: " + (e.message || e));
  }
}

let CACHE_AUDIT = [];
async function loadAuditMetrics() {
  try {
    const d = await api("/admin/audit-metrics");
    const m = d.metrics || {};
    const cards = [
      { label: "Ingresos Hoy", val: "$" + Number(m.revToday || 0).toFixed(2), color: "#4ade80" },
      { label: "Ingresos 7 días", val: "$" + Number(m.rev7d || 0).toFixed(2), color: "#38bdf8" },
      { label: "Ingresos 30 días", val: "$" + Number(m.rev30d || 0).toFixed(2), color: "#a78bfa" },
      { label: "Usuarios Totales", val: String(m.totalUsers || 0), color: "#f8fafc" },
      { label: "PRO / ELITE Activos", val: String(m.proUsers || 0), color: "#facc15" },
      { label: "Usuarios FREE", val: String(m.freeUsers || 0), color: "#94a3b8" },
      { label: "Conversión PRO", val: Number(m.conversionPct || 0).toFixed(1) + "%", color: "#22c55e" }
    ];
    const grid = $("metricsGrid");
    if (grid) {
      grid.innerHTML = cards.map(c =>
        '<div style="background:#0f172a;border:1px solid #1e293b;border-radius:12px;padding:12px">'
        + '<div style="font-size:11px;color:#94a3b8">' + c.label + '</div>'
        + '<div style="font-size:20px;font-weight:800;color:' + c.color + ';margin-top:4px">' + c.val + '</div>'
        + '</div>'
      ).join("");
    }
    CACHE_AUDIT = d.logs || [];
    renderAuditLogs();
  } catch (e) {
    alert("Error cargando métricas/auditoría: " + (e.message || e));
  }
}

function renderAuditLogs() {
  const fType = $("auditTypeFilter") ? $("auditTypeFilter").value : "all";
  const q = $("auditSearch") ? $("auditSearch").value.trim().toLowerCase() : "";
  const filtered = CACHE_AUDIT.filter(r => {
    if (fType !== "all" && String(r.action_type || "") !== fType) return false;
    if (q) {
      const hay = (String(r.action_type || "") + " " + String(r.target || "") + " " + String(r.details || "")).toLowerCase();
      if (!hay.includes(q)) return false;
    }
    return true;
  });
  const tb = $("auditBody");
  if (!tb) return;
  if (!filtered.length) {
    tb.innerHTML = '<tr><td colspan="4" style="color:#94a3b8;text-align:center">Sin registros de auditoría para este filtro.</td></tr>';
    return;
  }
  tb.innerHTML = filtered.map(r => {
    const dt = new Date(Number(r.created_at_ms || 0)).toLocaleString();
    return '<tr>'
      + '<td style="white-space:nowrap">' + dt + '</td>'
      + '<td><b>' + safeText((r.action_type || '-')) + '</b></td>'
      + '<td>' + safeText((r.target || '-')) + '</td>'
      + '<td>' + safeText((r.details || '-')) + '</td>'
      + '</tr>';
  }).join("");
}

function exportAuditCsv() {
  const fType = $("auditTypeFilter") ? $("auditTypeFilter").value : "all";
  const q = $("auditSearch") ? $("auditSearch").value.trim().toLowerCase() : "";
  const rows = CACHE_AUDIT.filter(r => {
    if (fType !== "all" && String(r.action_type || "") !== fType) return false;
    if (q && !(String(r.action_type || "") + " " + String(r.target || "") + " " + String(r.details || "")).toLowerCase().includes(q)) return false;
    return true;
  });
  const esc = csvCell;
  const lines = ["Fecha,Tipo,Objetivo,Detalle"];
  rows.forEach(r => {
    lines.push([
      esc(new Date(Number(r.created_at_ms || 0)).toISOString()),
      esc(r.action_type),
      esc(r.target),
      esc(r.details)
    ].join(","));
  });
  const blob = new Blob([lines.join("\\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  const tag = new Date().toISOString().slice(0, 10).replace(/-/g, "");
  a.href = url;
  a.download = "DashPilot_AuditLog_" + tag + ".csv";
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

let CACHE_SEASONS = [];
async function loadSeasons() {
  const data = await api("/admin/seasons");
  CACHE_SEASONS = data.seasons || [];
  const act = CACHE_SEASONS.find(s => s.status === "active");
  if (act && $("sSeason")) $("sSeason").textContent = act.name;
  $("seBody").innerHTML = CACHE_SEASONS.map(s => {
    let winnersHtml = "";
    try {
      const w = JSON.parse(s.winners_json || "[]");
      if (w.length) winnersHtml = '<br><small style="color:#fbbf24">' + w.map((x, i) => '#' + (i+1) + ' ' + safeText(x.username) + ' ($' + Number(x.earnings||0).toFixed(0) + ')').join(' • ') + '</small>';
    } catch (_) {}
    const stBadge = s.status === "active"
      ? '<span class="badge ok">ACTIVA</span>'
      : (s.status === "scheduled" ? '<span class="badge adm">PROGRAMADA</span>' : '<span class="badge off">CERRADA</span>');
    const closeBtn = s.status !== "closed"
      ? '<button class="amber" onclick="closeSeasonById(' + Number(s.id) + ')">🏆 Cerrar y Premiar</button>'
      : '';
    return '<tr>'
      + '<td><b>' + safeText(s.name) + '</b></td>'
      + '<td><small>' + safeText((s.start_date || '-')) + ' → ' + safeText((s.end_date || 'Abierta')) + '</small></td>'
      + '<td><small>🥇 +' + Number(s.prize1_hours) + 'h / ' + Number(s.prize1_diamonds) + '💎<br>🥈 +' + Number(s.prize2_hours) + 'h / ' + Number(s.prize2_diamonds) + '💎<br>🥉 +' + Number(s.prize3_hours) + 'h / ' + Number(s.prize3_diamonds) + '💎</small></td>'
      + '<td>' + stBadge + winnersHtml + '</td>'
      + '<td class="row"><button class="blue" onclick="editSeason(' + Number(s.id) + ')">Editar</button>' + closeBtn + '<button class="red" onclick="deleteSeason(' + Number(s.id) + ')">Borrar</button></td>'
      + '</tr>';
  }).join("");
}
function editSeason(id) {
  const s = CACHE_SEASONS.find(x => x.id === id);
  if (!s) return;
  $("seId").value = s.id;
  $("seName").value = s.name;
  $("seStatus").value = s.status || "active";
  $("seStart").value = s.start_date || "";
  $("seEnd").value = s.end_date || "";
  $("seP1H").value = s.prize1_hours || 72;
  $("seP1D").value = s.prize1_diamonds || 300;
  $("seP2H").value = s.prize2_hours || 48;
  $("seP2D").value = s.prize2_diamonds || 200;
  $("seP3H").value = s.prize3_hours || 24;
  $("seP3D").value = s.prize3_diamonds || 100;
}
function resetSeasonForm() {
  $("seId").value = ""; $("seName").value = ""; $("seStatus").value = "active";
  $("seStart").value = ""; $("seEnd").value = "";
  $("seP1H").value = 72; $("seP1D").value = 300;
  $("seP2H").value = 48; $("seP2D").value = 200;
  $("seP3H").value = 24; $("seP3D").value = 100;
}
async function saveSeason() {
  const payload = {
    id: $("seId").value ? Number($("seId").value) : null,
    name: $("seName").value.trim(),
    status: $("seStatus").value,
    start_date: $("seStart").value,
    end_date: $("seEnd").value,
    prize1_hours: Number($("seP1H").value || 72),
    prize1_diamonds: Number($("seP1D").value || 300),
    prize2_hours: Number($("seP2H").value || 48),
    prize2_diamonds: Number($("seP2D").value || 200),
    prize3_hours: Number($("seP3H").value || 24),
    prize3_diamonds: Number($("seP3D").value || 100)
  };
  if (!payload.name) return alert("Escribe un nombre para la temporada.");
  try {
    await api("/admin/season", payload);
    resetSeasonForm();
    await loadSeasons();
    alert("Temporada guardada correctamente.");
  } catch (e) {
    alert("Error al guardar temporada: " + (e.message || e));
  }
}
async function deleteSeason(id) {
  if (!confirm("¿Eliminar esta temporada?")) return;
  try {
    await api("/admin/delete-season", { id });
    await loadSeasons();
  } catch (e) {
    alert("Error al eliminar temporada: " + (e.message || e));
  }
}
async function closeSeasonById(id) {
  if (!confirm("¿Cerrar esta temporada, premiar al Top 3 actual y reiniciar el ranking?")) return;
  try {
    const d = await api("/admin/close-season", { id });
    alert("Temporada cerrada. Premiados: " + (d.rewarded || 0) + " conductores.");
    await loadSeasons();
    if (typeof loadData === "function") await loadData();
  } catch (e) {
    alert("Error al cerrar temporada: " + (e.message || e));
  }
}

let CACHE_FEATURES = [];
async function loadFeatures() {
  const data = await api("/admin/features");
  CACHE_FEATURES = data.features || [];
  $("fBody").innerHTML = CACHE_FEATURES.map(f => \`<tr>
    <td><b>\${safeText(f.tab_key)}</b><br><small style="color:#94a3b8">#\${Number(f.sort_order||0)}</small></td>
    <td><b>\${safeText(f.title)}</b> <code>\${safeText(f.feature_key)}</code><br><small style="color:#94a3b8">\${safeText(f.description||"")}</small></td>
    <td><span class="badge adm">\${safeText((f.min_tier||"free").toUpperCase())}</span> \${f.badge ? '<span class="badge rank">' + safeText(f.badge) + '</span>' : ''}</td>
    <td>\${f.enabled ? '<span class="badge ok">ACTIVA</span>' : '<span class="badge off">APAGADA</span>'}</td>
    <td class="row">
      <button class="blue" onclick="editFeature(\${Number(f.id)})">Editar</button>
      <button onclick="toggleFeature(\${Number(f.id)}, \${f.enabled ? 0 : 1})">\${f.enabled ? "Apagar" : "Activar"}</button>
      <button class="red" onclick="deleteFeature(\${Number(f.id)})">Borrar</button>
    </td>
  </tr>\`).join("");
}
function editFeature(id) {
  const f = CACHE_FEATURES.find(x => x.id === id);
  if (!f) return;
  $("fId").value = f.id;
  $("fTab").value = f.tab_key;
  $("fKey").value = f.feature_key;
  $("fTitle").value = f.title;
  $("fDesc").value = f.description || "";
  $("fTier").value = f.min_tier || "free";
  $("fBadge").value = f.badge || "";
  $("fOrder").value = f.sort_order || 0;
  $("fCfg").value = f.config_json || "{}";
  $("fEnabled").checked = Boolean(f.enabled);
}
function resetFeatureForm() {
  $("fId").value = ""; $("fKey").value = ""; $("fTitle").value = "";
  $("fDesc").value = ""; $("fBadge").value = ""; $("fCfg").value = "{}"; $("fEnabled").checked = true;
}
async function saveFeature() {
  const payload = {
    id: $("fId").value ? Number($("fId").value) : null,
    tab_key: $("fTab").value,
    feature_key: $("fKey").value.trim(),
    title: $("fTitle").value.trim(),
    description: $("fDesc").value.trim(),
    min_tier: $("fTier").value,
    badge: $("fBadge").value.trim(),
    sort_order: Number($("fOrder").value || 0),
    config_json: $("fCfg").value.trim() || "{}",
    enabled: $("fEnabled").checked ? 1 : 0
  };
  if (!payload.feature_key || !payload.title) return alert("Completa clave y título.");
  try {
    await api("/admin/feature", payload);
    resetFeatureForm();
    await loadFeatures();
  } catch (e) {
    alert("Error al guardar función: " + (e.message || e));
  }
}
async function toggleFeature(id, enabled) {
  const f = CACHE_FEATURES.find(x => x.id === id);
  if (!f) return;
  await api("/admin/feature", { ...f, enabled });
  await loadFeatures();
}
async function deleteFeature(id) {
  if (!confirm("¿Eliminar esta función?")) return;
  await api("/admin/delete-feature", { id });
  await loadFeatures();
}

function renderAnnouncements() {
  $("aBody").innerHTML = (CACHE.announcements || []).map(a => \`<tr>
    <td>\${new Date(a.created_at_ms).toLocaleString()}</td>
    <td><b>\${safeText(a.title)}</b></td>
    <td>\${safeText(a.message)}</td>
    <td>\${a.active && Number(a.starts_at_ms||0)>Date.now() ? '<span class="badge warn">PROGRAMADO</span>' : a.active ? '<span class="badge ok">ACTIVO</span>' : '<span class="badge off">INACTIVO</span>'}</td>
    <td class="row">
      <button class="blue" onclick="editAnn(\${Number(a.id)})">Editar</button>
      <button class="red" onclick="delAnn(\${Number(a.id)})">Borrar</button>
    </td>
  </tr>\`).join("");
}



function renderMissions() {
  $("mBody").innerHTML = (CACHE.missions || []).map(function(m) {
    return "<tr>" +
      "<td><b>" + safeText(m.title) + "</b><br><small>" + safeText((m.description || "")) + "</small></td>" +
      "<td>" + Number(m.target_orders) + " órdenes</td>" +
      "<td>+" + Number(m.reward_xp) + " XP • +" + Number(m.reward_diamonds) + " 💎</td>" +
      "<td><button class='red' onclick='deleteMission(" + Number(m.id) + ")'>Borrar</button></td>" +
      "</tr>";
  }).join("");
}
async function createMission() {
  const title = $("mTitle").value.trim();
  if (!title) return alert("Escribe el título de la misión.");
  await api("/admin/mission", {
    title, description: $("mDesc").value.trim(),
    targetOrders: Number($("mTarget").value || 5),
    rewardXp: Number($("mXp").value || 100),
    rewardDiamonds: Number($("mDia").value || 25)
  });
  $("mTitle").value = ""; $("mDesc").value = "";
  loadData();
}
async function deleteMission(deleteId) {
  if (confirm("¿Eliminar misión?")) { await api("/admin/mission", { deleteId }); loadData(); }
}
async function saveShopConfig() {
  await api("/admin/config", {
    shop_6h_diamonds: String($("cfgShop6h").value || "200"),
    shop_24h_diamonds: String($("cfgShop24h").value || "500"),
    shop_72h_diamonds: String($("cfgShop72h").value || "1200")
  });
  alert("Precios de la Tienda de Diamantes guardados.");
  loadData();
}
async function closeSeason() {
  if (!confirm("¿Cerrar la temporada actual, premiar al Top 3 (+72h/+48h/+24h) y reiniciar el Ranked?")) return;
  const r = await api("/admin/new-season", {});
  alert("¡Nueva Temporada " + r.newSeason + " iniciada! Top 3 premiado.");
  loadData();
}

function toggleCouponFields() {
  const t = $("cpType") ? $("cpType").value : "percent";
  if ($("cpUnit")) $("cpUnit").style.display = (t === "time") ? "inline-block" : "none";
  if ($("cpTier")) $("cpTier").style.display = (t === "time") ? "inline-block" : "none";
}
function formatCouponBenefit(c) {
  const t = c.reward_type || "percent";
  const v = Number(c.reward_value || c.discount_percent || 0);
  const uMap = { minutes: "min", hours: "h", days: "días", weeks: "sem", months: "meses" };
  if (t === "fixed_usd") return "💵 -$" + v.toFixed(2) + " USD";
  if (t === "time") return "⏱ +" + v + " " + (uMap[c.time_unit] || "h") + " " + String(c.reward_tier || "pro").toUpperCase();
  if (t === "diamonds") return "💎 +" + v + " Diamantes";
  if (t === "xp") return "⚡ +" + v + " XP";
  if (t === "boost_xp") return "🔥 Boost x2 (" + v + " min)";
  return "🏷️ " + (c.discount_percent || v) + "% OFF";
}
function renderCoupons() {
  $("cpBody").innerHTML = (CACHE.coupons || []).map(function(c) {
    const exp = c.expires_at_ms > 0 ? new Date(c.expires_at_ms).toLocaleDateString() : "Sin límite";
    return "<tr>" +
      "<td><b><code>" + safeText(c.code) + "</code></b></td>" +
      "<td><span class='badge ok'>" + safeText(formatCouponBenefit(c)) + "</span></td>" +
      "<td>" + Number(c.used_count) + " / " + Number(c.max_uses) + "</td>" +
      "<td>" + exp + "</td>" +
      "<td><button class='red' onclick='deleteCoupon(" + Number(c.id) + ")'>Borrar</button></td>" +
      "</tr>";
  }).join("");
}
async function createCoupon() {
  const code = $("cpCode").value.trim().toUpperCase();
  const rewardType = $("cpType") ? $("cpType").value : "percent";
  const rewardValue = Number($("cpPct").value || 20);
  const timeUnit = $("cpUnit") ? $("cpUnit").value : "hours";
  const rewardTier = $("cpTier") ? $("cpTier").value : "pro";
  const maxUses = Number($("cpMax").value || 50);
  const days = Number($("cpDays").value || 0);
  if (!code) return alert("Escribe un código de cupón.");
  await api("/admin/coupon", { code, discountPercent: rewardType === "percent" ? rewardValue : 0, rewardType, rewardValue, timeUnit, rewardTier, maxUses, days });
  $("cpCode").value = "";
  showToast("Cupón " + code + " creado.", "ok");
  loadData();
}
async function deleteCoupon(deleteId) {
  if (confirm("¿Eliminar cupón?")) { await api("/admin/coupon", { deleteId }); loadData(); }
}

function renderPayments() {
  $("pBody").innerHTML = (CACHE.payments || []).map(p => \`<tr>
    <td>\${new Date(p.created_at_ms).toLocaleString()}</td>
    <td>\${safeText(p.user_email || "")}<br><code>\${safeText(p.device_id)}</code></td>
    <td>\${safeText(p.plan_id)}</td>
    <td>$\${(p.amount_cents/100).toFixed(2)}</td>
    <td>\${Number(p.duration_hours)}h</td>
  </tr>\`).join("");
}

function openEdit(id) {
  const u = CACHE.users.find(x => x.id === id);
  if (!u) return;
  $("eId").value = u.id;
  $("eUsername").value = u.username || "";
  $("eRole").value = u.role || "user";
  $("eEmail").value = u.email || "";
  $("eName").value = u.name || "";
  $("ePhone").value = u.phone || "";
  $("ePass").value = "";
  $("eDevice").value = u.device_id || "";
  $("eTier").value = u.tier || "none";
  $("eAddHours").value = 0;
  $("eBlocked").value = u.is_blocked ? "1" : "0";
  $("eBlockHours").value = "";
  $("eRank").value = RANKS.includes(u.rank_tier) ? u.rank_tier : "Bronce";
  $("eLevel").value = u.user_level || 1;
  $("eDiamonds").value = u.diamonds || 0;
  $("eEarnings").value = u.total_earnings || 0;
  $("eOrders").value = u.accepted_orders || 0;
  $("eXp").value = u.xp_points || 0;
  $("eRefCode").value = u.referral_code || "";
  $("eRefCount").value = u.referral_count || 0;
  $("eVerified").value = u.is_verified ? "1" : "0";
  $("editModal").style.display = "flex";
  loadUserNotes(u.id);
  if (typeof initEditModal220 === "function") initEditModal220(u);
}

async function loadUserNotes(userId) {
  const box = $("eNotesList");
  if (!box) return;
  box.innerHTML = '<small style="color:#94a3b8">Cargando notas...</small>';
  try {
    const d = await api("/admin/user-notes?userId=" + encodeURIComponent(userId));
    if (Number($("eId").value) !== Number(userId)) return;
    const list = d.notes || [];
    if (!list.length) {
      box.innerHTML = '<small style="color:#64748b">Sin notas registradas para este conductor.</small>';
      return;
    }
    box.innerHTML = list.map(n =>
      '<div style="background:#081020;border:1px solid #1e293b;border-radius:8px;padding:8px;display:flex;justify-content:space-between;align-items:center;gap:8px">'
      + '<div><div style="font-size:12px;color:#e2e8f0">' + safeText(n.note) + '</div>'
      + '<small style="color:#64748b">' + new Date(Number(n.created_at_ms || 0)).toLocaleString() + '</small></div>'
      + '<button class="red" type="button" style="padding:4px 8px;font-size:11px" onclick="deleteUserNote(' + Number(n.id) + ',' + Number(userId) + ')">✕</button>'
      + '</div>'
    ).join("");
  } catch (e) {
    box.innerHTML = '<small style="color:#f87171">Error cargando notas.</small>';
  }
}

async function addUserNote() {
  const userId = Number($("eId").value || 0);
  const note = ($("eNewNote").value || "").trim();
  if (!userId || !note) return;
  await api("/admin/user-note", { userId, note });
  $("eNewNote").value = "";
  loadUserNotes(userId);
}

async function deleteUserNote(id, userId) {
  if (!confirm("¿Eliminar esta nota de soporte?")) return;
  await api("/admin/delete-user-note", { id });
  loadUserNotes(userId);
}

function exportPaymentsCsv() {
  const rows = CACHE.payments || [];
  const esc = csvCell;
  const lines = ["Fecha,Correo,DeviceId,Plan,MontoUSD,Horas"];
  rows.forEach(p => {
    lines.push([
      esc(new Date(Number(p.created_at_ms || 0)).toISOString()),
      esc(p.user_email || ""),
      esc(p.device_id || ""),
      esc(p.plan_id || ""),
      esc((Number(p.amount_cents || 0) / 100).toFixed(2)),
      esc(p.duration_hours || 0)
    ].join(","));
  });
  const blob = new Blob([lines.join("\\n")], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = "DashPilot_Pagos_" + new Date().toISOString().slice(0, 10).replace(/-/g, "") + ".csv";
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
function closeEdit() { $("editModal").style.display = "none"; }

async function saveEditUser() {
  await api("/admin/edit-user", {
    id: Number($("eId").value),
    username: $("eUsername").value.trim(),
    role: $("eRole").value,
    email: $("eEmail").value.trim(),
    name: $("eName").value.trim(),
    phone: $("ePhone").value.trim(),
    password: $("ePass").value.trim(),
    deviceId: $("eDevice").value.trim(),
    tier: $("eTier").value,
    addHours: Number($("eAddHours").value || 0),
    isBlocked: $("eBlocked").value === "1",
    blockHours: $("eBlockHours").value === "" ? null : Number($("eBlockHours").value),
    rankTier: $("eRank").value,
    userLevel: Number($("eLevel").value || 1),
    diamonds: Number($("eDiamonds").value || 0),
    totalEarnings: Number($("eEarnings").value || 0),
    acceptedOrders: Number($("eOrders").value || 0),
    xpPoints: Number($("eXp").value || 0),
    referralCode: $("eRefCode").value.trim().toUpperCase(),
    referralCount: Number($("eRefCount").value || 0),
    isVerified: $("eVerified").value === "1"
  });
  closeEdit(); loadData();
}

async function createUser() {
  const email = $("cEmail").value.trim();
  const password = $("cPass").value.trim();
  if (!email || password.length < 8 || !/[A-Z]/.test(password) || !/[0-9]/.test(password)) return alert("Correo válido y contraseña de 8 caracteres, mayúscula y número.");
  await api("/admin/create-user", {
    username: $("cUser").value.trim(), email, password,
    name: $("cName").value.trim(), tier: $("cTier").value, hours: Number($("cHours").value || 0)
  });
  $("cUser").value = ""; $("cEmail").value = ""; $("cPass").value = ""; $("cName").value = "";
  loadData();
}

async function revealResetCode(id) {
  if (!confirm("¿Verificaste la identidad del usuario por el canal de soporte?")) return;
  try {
    const otp = prompt("Código TOTP administrativo (6 dígitos, si está configurado):") || "";
    const result = await api("/admin/reveal-reset-code", {userId:id, identityVerified:true}, otp.trim());
    alert("Código temporal: " + result.code + " — Entrégalo únicamente al titular verificado.");
  } catch (_) { alert("No se pudo consultar el código o ya venció."); }
}
async function quickGrantById(id,hours) {
  const u=CACHE.users.find(x=>Number(x.id)===id);
  if (!u || !confirm("¿Otorgar "+hours+" horas PRO a "+u.email+"?")) return;
  await api("/admin/grant",{email:u.email,deviceId:u.device_id||"",tier:"pro",hours});
  await loadData();
}
async function deleteUserById(id) {
  const u=CACHE.users.find(x=>Number(x.id)===id);
  if (!u || !confirm("¿Eliminar definitivamente a "+u.email+"?")) return;
  await api("/admin/delete-user",{email:u.email,deviceId:u.device_id||""});
  await loadData();
}

function editAnn(id) {
  const a = (CACHE.announcements || []).find(x => x.id === id);
  if (!a) return;
  $("aId").value = a.id; $("aTitle").value = a.title; $("aMsg").value = a.message; $("aUrl").value = a.action_url || "";
  const start = Number(a.starts_at_ms||0);
  $("aStart").value = start ? new Date(start-new Date(start).getTimezoneOffset()*60000).toISOString().slice(0,16) : "";
  $("aExpHours").value = Number(a.expires_at_ms||0)>0 ? Math.max(0,(Number(a.expires_at_ms)-Math.max(Date.now(),start))/3600000) : 0;
  if ($("aTarget")) $("aTarget").value=a.target||"global";
  if ($("aStyle")) $("aStyle").value=a.style||"info";
}
function resetAnnForm() { $("aStart").value = ""; $("aId").value = ""; $("aTitle").value = ""; $("aMsg").value = ""; $("aUrl").value = ""; }
async function saveAnnouncement() {
  const id = Number($("aId").value || 0);
  const title = $("aTitle").value.trim(), message = $("aMsg").value.trim(), actionUrl = $("aUrl").value.trim();
  const target = $("aTarget") ? $("aTarget").value : "global";
  const style = $("aStyle") ? $("aStyle").value : "info";
  const expiresHours = $("aExpHours") ? Number($("aExpHours").value || 0) : 0;
  if (!title || !message) return alert("Escribe título y mensaje.");
  const startsAtMs = $("aStart").value ? new Date($("aStart").value).getTime() : 0;
  await api("/admin/announcement", { id, title, message, actionUrl, target, style, expiresHours, startsAtMs, active: true });
  resetAnnForm(); loadData();
}
async function resolveAllAlerts() {
  if (!confirm("¿Marcar todas las alertas pendientes como resueltas?")) return;
  await api("/admin/resolve-all-alerts", {});
  loadAlerts();
}
async function delAnn(id) { if (confirm("¿Borrar anuncio?")) { await api("/admin/announcement", { deleteId: id }); loadData(); } }
async function clearAnnouncements() { await api("/admin/announcement", { clearAll: true }); loadData(); }


async function loadAlerts() {
  const box = $("alertsList");
  if (!box) return;
  try {
    const d = await api("/admin/alerts");
    const list = d.alerts || [];
    let openCount = 0;
    for (let i = 0; i < list.length; i++) {
      if (!list[i].resolved) openCount++;
    }
    const btn = $("alertsTabBtn");
    if (btn) {
      btn.textContent = openCount > 0 ? ("Centro de Alertas (" + openCount + ")") : "Centro de Alertas";
    }
    box.textContent = "";
    if (!list.length) {
      const empty = document.createElement("p");
      empty.style.color = "#94a3b8";
      empty.textContent = "Sin alertas de seguridad registradas.";
      box.appendChild(empty);
      return;
    }
    for (let i = 0; i < list.length; i++) {
      const a = list[i];
      const card = document.createElement("div");
      card.style.border = "1px solid #334155";
      card.style.borderRadius = "10px";
      card.style.padding = "12px";
      card.style.marginBottom = "10px";
      card.style.background = "#081020";

      const top = document.createElement("div");
      top.className = "row";
      top.style.justifyContent = "space-between";

      const title = document.createElement("div");
      const b = document.createElement("b");
      b.textContent = a.alert_type || "ALERTA";
      const code = document.createElement("code");
      code.textContent = a.user_id || "-";
      const badge = document.createElement("span");
      badge.className = a.resolved ? "badge gray" : "badge off";
      badge.textContent = a.resolved ? "RESUELTA" : "ACTIVA";
      title.appendChild(b);
      title.appendChild(document.createTextNode(" · Usuario: "));
      title.appendChild(code);
      title.appendChild(document.createTextNode(" "));
      title.appendChild(badge);

      const dateEl = document.createElement("small");
      dateEl.style.color = "#94a3b8";
      dateEl.textContent = a.created_at ? new Date(Number(a.created_at)).toLocaleString() : "";

      top.appendChild(title);
      top.appendChild(dateEl);

      const det = document.createElement("div");
      det.style.marginTop = "6px";
      det.style.color = "#e2e8f0";
      det.style.fontSize = "13px";
      det.textContent = a.details || "";

      const actions = document.createElement("div");
      actions.className = "row";
      actions.style.marginTop = "10px";

      if (!a.resolved) {
        const resBtn = document.createElement("button");
        resBtn.className = "blue";
        resBtn.textContent = "Marcar Resuelta";
        resBtn.onclick = function() { resolveAlert(Number(a.id) || 0); };
        actions.appendChild(resBtn);
      }

      const banBtn = document.createElement("button");
      banBtn.className = "red";
      banBtn.textContent = "Bloqueo Permanente (1 clic)";
      banBtn.onclick = function() {
        quickBanAlert(String(a.user_id || ""), String(a.alert_type || "Anti-Trampa"));
      };
      actions.appendChild(banBtn);

      card.appendChild(top);
      card.appendChild(det);
      card.appendChild(actions);
      box.appendChild(card);
    }
  } catch (e) {
    box.textContent = "";
    const err = document.createElement("p");
    err.style.color = "#f87171";
    err.textContent = "Error cargando alertas: " + (e && e.message ? e.message : e);
    box.appendChild(err);
  }
}

let CACHE_TICKETS = [];
async function loadTickets() {
  const box = $("ticketsList");
  try {
    const d = await api("/admin/tickets");
    CACHE_TICKETS = d.tickets || [];
    const openCount = CACHE_TICKETS.filter(t => t.status === "open").length;
    const btn = $("ticketsTabBtn");
    if (btn) btn.textContent = openCount > 0 ? ("Soporte / Tickets (" + openCount + ")") : "Soporte / Tickets";
    renderTickets();
  } catch (e) {
    if (box) box.innerHTML = '<p style="color:#f87171">Error cargando tickets: ' + safeText((e.message || e)) + '</p>';
  }
}

function renderTickets() {
  const box = $("ticketsList");
  if (!box) return;
  const f = $("ticketStatusFilter") ? $("ticketStatusFilter").value : "all";
  const list = CACHE_TICKETS.filter(t => f === "all" || t.status === f);
  if (!list.length) {
    box.innerHTML = '<p style="color:#94a3b8">No hay tickets en este estado.</p>';
    return;
  }
  box.innerHTML = list.map(t => {
    const badge = t.status === "open"
      ? '<span class="badge warn">ABIERTO</span>'
      : (t.status === "answered" ? '<span class="badge ok">RESPONDIDO</span>' : '<span class="badge gray">CERRADO</span>');
    const meta = [t.username || "", t.email || "", t.app_version ? ("v" + t.app_version) : "", t.device_id || ""].filter(Boolean).join(" • ");
    const dt = new Date(Number(t.created_at_ms || 0)).toLocaleString();
    const safeReply = safeText(t.admin_reply);
    return '<div style="border:1px solid #334155;border-radius:12px;padding:12px;margin-bottom:10px;background:#081020">'
      + '<div class="row" style="justify-content:space-between">'
      + '<div><b>#' + Number(t.id) + ' — ' + safeText(t.subject) + '</b> ' + badge + '</div>'
      + '<small style="color:#94a3b8">' + dt + '</small>'
      + '</div>'
      + '<div style="font-size:12px;color:#38bdf8;margin-top:4px">' + safeText(meta) + '</div>'
      + '<div style="margin-top:8px;color:#e2e8f0;font-size:13px">' + safeText(t.message) + '</div>'
      + '<div class="row" style="margin-top:10px">'
      + '<input id="tkReply_' + Number(t.id) + '" value="' + safeReply + '" placeholder="Escribe la respuesta para el conductor..." style="flex:1;min-width:220px">'
      + '<button onclick="replyTicketAnswered(' + Number(t.id) + ')">Responder</button>'
      + '<button class="gray" onclick="replyTicketClosed(' + Number(t.id) + ')">Cerrar</button>'
      + '<button class="red" onclick="deleteTicket(' + Number(t.id) + ')">Borrar</button>'
      + '</div>'
      + '</div>';
  }).join("");
}

function replyTicketAnswered(id) { replyTicket(id, "answered"); }
function replyTicketClosed(id) { replyTicket(id, "closed"); }

async function replyTicket(id, status) {
  const inp = $("tkReply_" + id);
  const reply = inp ? inp.value.trim() : "";
  await api("/admin/reply-ticket", { id, status, reply });
  loadTickets();
}

async function deleteTicket(id) {
  if (!confirm("¿Eliminar este ticket?")) return;
  await api("/admin/delete-ticket", { id });
  loadTickets();
}

async function resolveAlert(id) {
  await api("/admin/resolve-alert", { id: id });
  loadAlerts();
}

async function quickBanAlert(userId, reason) {
  if (!userId || userId === "UNKNOWN") return;
  if (!confirm("Aplicar bloqueo permanente a " + userId + "?")) return;
  await api("/admin/quick-ban", { userId: userId, reason: reason });
  loadAlerts();
  loadData();
}

setInterval(function() {
  if (adminKey && $("panel").classList.contains("visible") && !document.hidden) loadAlerts();
}, 20000);

async function saveProPolicy() {
  if (!confirm("¿Guardar política de nuevos inicios de sesión?")) return;
  await api("/admin/config",{maintenance_mode:$("proMaintenance").checked?"1":"0",minimum_version_code:$("proMinVersion").value||"0",release_notes:$("proNotes").value});
}
async function loadCommercial213(){
  const box=$("commercial213Body"),status=$("commercial213Status");box.replaceChildren();status.textContent="Cargando...";
  const line=(value)=>{const p=document.createElement("p");p.textContent=value;box.appendChild(p);};
  const money=cents=>"$"+(Number(cents||0)/100).toFixed(2);
  const heading=t=>{const h=document.createElement("h3");h.textContent=t;box.appendChild(h);};
  try{
    const d=await api("/admin/commercial-213");status.textContent="Consultado: "+new Date(d.asOfMs).toLocaleString();
    heading("Comparación de 30 días");
    const current=(d.periods||[]).find(r=>r.period==="current")||{},previous=(d.periods||[]).find(r=>r.period==="previous")||{};
    line("Actual: "+money(current.cents)+" · "+Number(current.payments||0)+" pagos");
    line("Anterior: "+money(previous.cents)+" · "+Number(previous.payments||0)+" pagos");
    line("Diferencia: "+money(Number(current.cents||0)-Number(previous.cents||0)));
    heading("Planes · últimos 30 días");
    for(const r of d.plans||[])line(r.plan_id+" · "+r.payments+" pagos · "+money(r.cents));
    heading("Membresías por nivel");
    for(const r of d.memberships||[])line(r.tier+" · "+r.accounts+" cuentas · "+Number(r.active||0)+" activas · "+Number(r.expiring||0)+" vencen en 7 días");
    heading("Checkout observado desde la nueva versión");
    for(const r of d.funnel||[])line(r.plan_id+" · "+r.opened+" sesiones creadas · "+Number(r.recorded||0)+" con pago registrado");
    if(!(d.funnel||[]).length)line("Aún no hay sesiones observadas.");
    line("Una sesión no conciliada no significa abandono; este informe no modifica el cobro.");
    heading("Cohortes de registro · compradores observados");
    for(const r of d.cohorts||[])line(r.month+" · "+r.registrations+" altas · "+Number(r.paid_accounts||0)+" con pago registrado en algún momento");
    heading("Mantenimiento reciente");
    for(const r of d.maintenance||[])line(new Date(r.at_ms).toLocaleString()+" · "+r.source+" · "+r.expired_pairs+" vínculos y "+r.old_checkouts+" observaciones retirados");
  }catch(e){status.textContent=String(e.message||e);}
}
async function cleanCommercial213(){
  if(!confirm("¿Limpiar hasta 1000 vínculos caducados y 1000 observaciones de checkout antiguas? Los pagos no se modifican."))return;
  try{await api("/admin/commercial-maintenance-213",{confirm:true});await loadCommercial213();}
  catch(e){$("commercial213Status").textContent=String(e.message||e);}
}
if(typeof document.addEventListener==="function")document.addEventListener("keydown",function(event){
  if(!(event.metaKey||event.ctrlKey)||event.key.toLowerCase()!=="k")return;
  if(!$("panel")?.classList.contains("visible"))return;
  event.preventDefault();
  let dialog=$("command213");
  if(!dialog){
    dialog=document.createElement("dialog");dialog.id="command213";dialog.style.cssText="width:min(90vw,500px);background:#1a1e28;color:white;border:1px solid #475569;border-radius:14px;padding:20px";
    const input=document.createElement("input"),results=document.createElement("div"),close=document.createElement("button");
    input.placeholder="Buscar módulo administrativo";input.setAttribute("aria-label",input.placeholder);input.style.width="100%";close.textContent="Cerrar";
    const render=()=>{results.replaceChildren();const term=input.value.toLowerCase();document.querySelectorAll(".sidebar .tab[data-tab]").forEach(tab=>{
      if(!tab.textContent.toLowerCase().includes(term)||tab.hidden)return;const btn=document.createElement("button");btn.textContent=tab.textContent;btn.style.cssText="display:block;width:100%;margin-top:6px;text-align:left";btn.onclick=()=>{dialog.close();tab.click();};results.appendChild(btn);
    });};
    input.oninput=render;close.onclick=()=>dialog.close();dialog.append(input,results,close);document.body.appendChild(dialog);render();
  }
  if(!dialog.open){dialog.showModal();dialog.querySelector("input").focus();}
});
async function loadCommunity212(){
  const box=$("community212Results");box.replaceChildren();
  const line=(value)=>{const p=document.createElement("p");p.textContent=value;box.appendChild(p);};
  function editor(label,states,current,action){
    const row=document.createElement("div"),text=document.createElement("span"),select=document.createElement("select"),btn=document.createElement("button");
    text.textContent=label+" ";for(const value of states){const opt=document.createElement("option");opt.value=value;opt.textContent=value;select.appendChild(opt);}
    if(states.includes(current))select.value=current;
    btn.textContent="Publicar";btn.onclick=async()=>{if(!confirm("¿Publicar este estado?"))return;try{await api("/admin/community-212",Object.assign({},action,{state:select.value,confirm:true}));await loadCommunity212();}catch(e){$("community212Status").textContent=String(e.message||e);}};
    row.append(text,select,btn);box.appendChild(row);
  }
  try{
    const d=await api("/admin/community-212");$("community212Status").textContent="";
    line("Roadmap · votos por función");
    for(const x of d.ideas||[])editor(x.title+" · "+x.votes,d.states,x.state,{action:"roadmap",idea:x.id});
    line("Reportes comunitarios (al menos 3 cuentas, ventana de hasta dos horas)");
    for(const x of d.incidents||[])line(x.platform+" · "+x.area+" · "+x.reports);
    if(!(d.incidents||[]).length)line("Sin grupos visibles. No implica ausencia de fallas.");
    line("Estado manual de los servicios · sin medición automática");
    for(const service of ["DashPilotAuto",...(d.platforms||[])]){
      const last=(d.services||[]).find(x=>x.service===service);
      editor(service+(last?" · "+new Date(last.updated_at_ms).toLocaleString():" · sin publicar"),["investigando","degradado","mantenimiento","resuelto","operativo"],last?.state,{action:"status",service:service});
    }
    line("Auditoría reciente (rol, acción, estado y fecha)");
    for(const row of d.audit||[])line(row.actor+" · "+row.action+" · "+row.target+" · "+row.state+" · "+new Date(row.created_at_ms).toLocaleString());
  }catch(e){$("community212Status").textContent=String(e.message||e);}
}
async function showOverviewPro(){
  const d=await api("/admin/overview-pro"), box=$("proOverview");
  box.replaceChildren();
  const c=d.counts||{};
  for(const pair of [["Registrados",c.users],["Membresías vigentes",c.memberships],["Vistos en 2 min",c.online],["Vencen en 7 días",c.expiring]]){
    const line=document.createElement("div");line.textContent=pair[0]+": "+Number(pair[1]||0);box.appendChild(line);
  }
  const days=Array.isArray(d.days)?d.days:[], max=Math.max(1,...days.map(x=>Number(x.cents)||0));
  const title=document.createElement("strong");title.textContent="Pagos registrados · últimos 30 días (UTC, USD)";box.appendChild(title);
  if(!days.length){const empty=document.createElement("span");empty.textContent="Sin pagos registrados";box.appendChild(empty);}
  for(const x of days){
    const row=document.createElement("div"), label=document.createElement("div"), bar=document.createElement("div");
    label.textContent=String(x.day)+" · $"+(Number(x.cents||0)/100).toFixed(2)+" · "+Number(x.payments||0)+" pagos";
    bar.style.cssText="height:8px;border-radius:4px;background:#ef4444;width:"+Math.max(0,Math.min(100,100*Number(x.cents||0)/max))+"%";
    row.append(label,bar);box.appendChild(row);
  }
}
async function proRead(path){const result=await api(path);$("proResult").textContent=JSON.stringify(result,null,2);}
async function exportProSummary(){
  const result=await api("/admin/export-summary");
  const link=document.createElement("a"); const url=URL.createObjectURL(new Blob([JSON.stringify(result,null,2)],{type:"application/json"}));
  link.href=url; link.download="dashpilot-resumen.json";link.click();setTimeout(()=>URL.revokeObjectURL(url),1000);
}
async function restoreProPolicy(){
  const f=$("policyFile").files[0];
  if(!f||f.size>2000000)throw Error("Selecciona un resumen JSON válido.");
  const snapshot=JSON.parse(await f.text());
  if(!snapshot.policy||typeof snapshot.policy!=="object")throw Error("El archivo no contiene política.");
  const allowed=["maintenance_mode","minimum_version_code","release_notes"];
  const policy=Object.fromEntries(allowed.filter(k=>k in snapshot.policy).map(k=>[k,String(snapshot.policy[k])]));
  if(!Object.keys(policy).length)throw Error("No hay ajustes operativos.");
  if(!confirm("¿Restaurar únicamente mantenimiento, versión mínima y novedades? No modifica usuarios ni pagos."))return;
  await api("/admin/config",policy);loadData();
}
async function revokeProSession(id){if(confirm("¿Cerrar la sesión del usuario?")){await api("/admin/revoke-session",{userId:id,confirm:true});loadData();}}
async function saveConfig() {
  await api("/admin/config", {
    referral_reward_hours: String($("cfgRefHours").value || "24"),
    login_banner_title: $("bTitle").value.trim(),
    login_banner_text: $("bText").value.trim()
  });
  showToast("Configuración guardada correctamente.", "ok");
  loadData();
}

function toggleKeyVis() {
  const el = $("key");
  if (el) el.type = el.type === "password" ? "text" : "password";
}

function logoutAdmin() {
  adminKey = "";
  $("key").value = "";
  try { localStorage.removeItem("dp_admin_key"); } catch (_) {}
  location.reload();
}

function showToast(text, kind) {
  const box = $("toastBox");
  if (!box) return;
  const el = document.createElement("div");
  el.className = "toast " + (kind || "");
  el.textContent = text;
  box.appendChild(el);
  setTimeout(function() { if (el.parentNode) el.parentNode.removeChild(el); }, 3400);
}

function exportUsersCsv() {
  const rows = filteredUsers();
  if (!rows.length) return showToast("No hay usuarios para exportar.", "err");
  const esc = csvCell;
  const lines = ["ID,Correo,Nombre,Rol,Plan,Rango,Nivel,Diamantes,Ganancias,Referidos,Bloqueado"];
  rows.forEach(u => {
    lines.push([
      esc(u.username || ("DP-" + u.id)),
      esc(u.email || ""),
      esc(u.name || ""),
      esc(u.role || "user"),
      esc(u.tier || "none"),
      esc(u.rank_tier || "Bronce"),
      esc(u.user_level || 1),
      esc(u.diamonds || 0),
      esc(Number(u.total_earnings || 0).toFixed(2)),
      esc(u.referral_count || 0),
      esc(u.is_blocked ? "SI" : "NO")
    ].join(","));
  });
  const NL = String.fromCharCode(10);
  const blob = new Blob([lines.join(NL)], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const a = document.createElement("a");
  a.href = url;
  a.download = "DashPilot_Usuarios_" + new Date().toISOString().slice(0, 10).replace(/-/g, "") + ".csv";
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
  showToast("CSV de usuarios descargado.", "ok");
}

setInterval(function() {
  const c = $("topClock");
  if (c) c.textContent = new Date().toLocaleTimeString();
}, 1000);

function fmtUsdCents(cents) {
  return "$" + (Number(cents || 0) / 100).toFixed(2);
}
function renderSaasCard(grid, label, value, color) {
  const box = document.createElement("div");
  box.style.cssText = "background:#14161a;border:1px solid #353740;border-radius:12px;padding:12px";
  const lbl = document.createElement("div");
  lbl.style.cssText = "font-size:11px;color:#b3b5bf";
  lbl.textContent = label;
  const val = document.createElement("div");
  val.style.cssText = "font-size:20px;font-weight:800;margin-top:4px;color:" + color;
  val.textContent = value;
  box.appendChild(lbl);
  box.appendChild(val);
  grid.appendChild(box);
}
async function loadSaasMetrics() {
  const grid = $("saasMetricsGrid");
  const note = $("saasMetricsNote");
  if (!grid) return;
  try {
    const d = await api("/admin/finance-summary");
    const s = d.saas || {};
    const tc = s.trialConversion || {};
    const items = [
      ["Equivalente 30d de planes prepagados", fmtUsdCents(s.planMrrCents), "#4ade80"],
      ["Pases cortos activos", fmtUsdCents(s.shortPassActiveCents), "#38bdf8"],
      ["Pagos registrados 7d (" + Number(s.payments7d || 0) + ")", fmtUsdCents(s.revenue7dCents), "#60a5fa"],
      ["Pagos registrados 30d (" + Number(s.payments30d || 0) + ")", fmtUsdCents(s.revenue30dCents), "#a78bfa"],
      ["Ticket medio 30d", fmtUsdCents(s.avgTicket30dCents), "#f8fafc"],
      ["Promedio por comprador 30d", fmtUsdCents(s.arpu30dCents), "#cbd5e1"],
      ["Promedio histórico por comprador", fmtUsdCents(s.ltvAllTimeCents), "#facc15"],
      ["Recompras", Number(s.repeatBuyerRatePct || 0).toFixed(1) + "%", "#2dd4bf"],
      ["Conv. prueba 72h", Number(tc.conversionPct || 0).toFixed(1) + "% (" + Number(tc.trialsConverted || 0) + "/" + Number(tc.trialsTotal || 0) + ")", "#22c55e"],
      ["Licencias activas", String(Number(s.activeLicenses || 0)) + " (" + Number(s.activePaidUsers || 0) + " pago / " + Number(s.activeTrials || 0) + " trial)", "#86efac"],
      ["Vencen en 24h", String(Number(s.expiring24h || 0)), "#fbbf24"],
      ["Vencidos 30d / Bloq.", String(Number(s.expiredLast30d || 0)) + " / " + String(Number(s.blockedUsers || 0)), "#fca5a5"]
    ];
    grid.replaceChildren();
    for (let i = 0; i < items.length; i++) {
      renderSaasCard(grid, items[i][0], items[i][1], items[i][2]);
    }
    if (note) {
      const tiers = (d.rows || []).map(function(r) {
        return String(r.tier || "none").toUpperCase() + ": " + fmtUsdCents(r.amount_cents) + " (" + Number(r.payments || 0) + ")";
      }).join(" · ");
      note.textContent = "Histórico: " + fmtUsdCents(s.revenueAllTimeCents) + " en " + Number(s.paymentsAllTime || 0) + " pagos (" + Number(s.uniqueBuyersAllTime || 0) + " compradores)." + (tiers ? " Por plan (30d): " + tiers + "." : "") + " Conversión basada en: " + String(tc.source || "n/a") + ".";
    }
  } catch (err) {
    grid.replaceChildren();
    if (note) note.textContent = "No se pudieron cargar métricas SaaS: " + String(err && err.message ? err.message : err);
  }
}
async function testOpsAlert() {
  const statusEl = $("opsAlertStatus");
  const btn = $("testAlertBtn");
  const key = adminKey || String($("key").value || "").trim();
  if (!key) {
    if (statusEl) statusEl.textContent = "Ingresa tu clave administrativa primero.";
    return;
  }
  const labels = {
    ok: "OK",
    not_configured: "sin configurar",
    network_error: "error de red",
    invalid_url: "URL inválida"
  };
  function fmtCh(v) {
    const s = String(v || "n/a");
    if (labels[s]) return labels[s];
    if (s.indexOf("http_") === 0) return "HTTP " + s.slice(5);
    return s;
  }
  if (btn) btn.disabled = true;
  if (statusEl) statusEl.textContent = "Enviando alerta de prueba...";
  try {
    const res = await fetch("/admin/test-alert", {
      method: "POST",
      cache: "no-store",
      headers: { "Content-Type": "application/json", "x-admin-key": key },
      body: "{}"
    });
    const d = await res.json().catch(function() { return {}; });
    if (res.status === 403) {
      if (statusEl) statusEl.textContent = "Solo el rol owner puede enviar alertas de prueba.";
      return;
    }
    const ch = d.channels || {};
    const summary = "Telegram: " + fmtCh(ch.telegram) + " · Discord: " + fmtCh(ch.discord);
    if (d.ok) {
      if (statusEl) statusEl.textContent = "Alerta enviada — " + summary;
      if (typeof showToast === "function") showToast("Alerta de prueba enviada.", "ok");
    } else if (!d.configured && res.status === 400) {
      if (statusEl) statusEl.textContent = "Sin canales configurados (" + summary + "). Configura TELEGRAM_BOT_TOKEN/TELEGRAM_CHAT_ID o DISCORD_WEBHOOK_URL.";
    } else {
      if (statusEl) statusEl.textContent = "Fallo al enviar — " + (d.error ? String(d.error) + " · " : "") + summary;
    }
  } catch (err) {
    if (statusEl) statusEl.textContent = "Error de conexión: " + String(err && err.message ? err.message : err);
  } finally {
    if (btn) btn.disabled = false;
  }
}

let OCR_DEFAULTS_CACHE = null;
const dpPlatformReviewBtn = document.getElementById("dpPlatformReviewBtn");
if (dpPlatformReviewBtn && typeof dpPlatformReviewBtn.addEventListener === "function") dpPlatformReviewBtn.addEventListener("click", function() {
  const result = document.getElementById("dpPlatformReviewResult");
  try {
    const pkg = document.getElementById("dpPlatformReviewSelect").value;
    const rules = JSON.parse(document.getElementById("ocrRulesEditor").value);
    const labels = rules.platformProfiles?.[pkg]?.offerLabels || OCR_DEFAULTS_CACHE?.platformProfiles?.[pkg]?.offerLabels;
    if (!Array.isArray(labels) || labels.length > 20 || labels.some(v => typeof v !== "string" || !v.trim() || v.length > 48))
      throw new Error("Revisar etiquetas del perfil");
    const normalized = labels.map(v => v.trim().toLowerCase());
    const sample = document.getElementById("dpPlatformReviewSample").value.slice(0,2400).split(String.fromCharCode(10)).map(v => v.trim().toLowerCase());
    const matched = normalized.filter(v => sample.includes(v));
    result.textContent = matched.length ? "Candidato de oferta (no verificado): " + matched.join(", ") : "Sin coincidencias de etiquetas";
  } catch (e) {
    result.textContent = "No se pudo evaluar la muestra: " + String(e.message || e);
  }
});
async function loadOcrAdmin() {
  const ed = $("ocrRulesEditor");
  const st = $("ocrRulesStatus");
  const box = $("ocrTelemetryBox");
  try {
    const r = await api("/admin/ocr-rules");
    OCR_DEFAULTS_CACHE = r.defaults || null;
    if (ed) ed.value = JSON.stringify(r.rules || {}, null, 2);
    if (st) st.textContent = "Reglas OCR cargadas (versión " + Number((r.rules && r.rules.version) || 1) + ").";
  } catch (err) {
    if (st) st.textContent = "Error cargando reglas OCR: " + String(err && err.message ? err.message : err);
  }
  try {
    const t = await api("/admin/ocr-telemetry");
    if (!box) return;
    box.replaceChildren();
    const head = document.createElement("div");
    head.style.cssText = "margin-bottom:8px;color:#e2e8f0;font-weight:700";
    head.textContent = "Total reportes (7d): " + Number(t.total7d || 0);
    box.appendChild(head);
    const rows = t.summary || [];
    if (!rows.length) {
      const p = document.createElement("div");
      p.textContent = "Sin fallos de lectura registrados en los últimos 7 días.";
      box.appendChild(p);
      return;
    }
    const tbl = document.createElement("table");
    const thead = document.createElement("thead");
    const hr = document.createElement("tr");
    ["App", "Versión", "Pantalla", "Motivo", "Hits"].forEach(function(h) {
      const th = document.createElement("th");
      th.textContent = h;
      hr.appendChild(th);
    });
    thead.appendChild(hr);
    tbl.appendChild(thead);
    const tb = document.createElement("tbody");
    rows.forEach(function(item) {
      const tr = document.createElement("tr");
      [item.app_pkg, item.app_version, item.screen_type, item.reason, String(Number(item.hits || 0))].forEach(function(val) {
        const td = document.createElement("td");
        td.textContent = String(val || "-");
        tr.appendChild(td);
      });
      tb.appendChild(tr);
    });
    tbl.appendChild(tb);
    box.appendChild(tbl);
  } catch (err) {
    if (box) box.textContent = "Error cargando telemetría OCR: " + String(err && err.message ? err.message : err);
  }
}
function resetOcrRulesDefault() {
  const ed = $("ocrRulesEditor");
  const st = $("ocrRulesStatus");
  if (!ed || !OCR_DEFAULTS_CACHE) return;
  ed.value = JSON.stringify(OCR_DEFAULTS_CACHE, null, 2);
  if (st) st.textContent = "Reglas base cargadas en el editor. Pulsa Guardar Reglas OCR para publicar.";
}
async function saveOcrRules() {
  const ed = $("ocrRulesEditor");
  const st = $("ocrRulesStatus");
  if (!ed) return;
  let parsed = null;
  try {
    parsed = JSON.parse(ed.value);
  } catch (err) {
    if (st) st.textContent = "JSON inválido: " + String(err && err.message ? err.message : err);
    return;
  }
  try {
    const res = await api("/admin/ocr-rules", { rules: parsed });
    ed.value = JSON.stringify(res.rules || parsed, null, 2);
    if (st) st.textContent = "Reglas OCR guardadas y activas en /app-config (v" + Number((res.rules && res.rules.version) || 1) + ").";
  } catch (err) {
    if (st) st.textContent = "No se pudieron guardar: " + String(err && err.message ? err.message : err);
  }
}

async function loadChurnAdmin() {
  const st = $("churnStatus");
  const box = $("churnStatsBox");
  try {
    const r = await api("/admin/churn-config");
    const c = r.config || {};
    if ($("chEnabled")) $("chEnabled").checked = Boolean(c.enabled);
    if ($("chCooldownDays")) $("chCooldownDays").value = String(c.cooldownDays || 30);
    if ($("chExpHours")) $("chExpHours").value = String(c.expiringWindowHours || 24);
    if ($("chExpType")) $("chExpType").value = String(c.expiringRewardType || "fixed_usd");
    if ($("chExpVal")) $("chExpVal").value = String(c.expiringRewardValue || 2);
    if ($("chInactDays")) $("chInactDays").value = String(c.inactiveDays || 5);
    if ($("chInactType")) $("chInactType").value = String(c.inactiveRewardType || "time");
    if ($("chInactVal")) $("chInactVal").value = String(c.inactiveRewardValue || 6);
    if ($("chInactUnit")) $("chInactUnit").value = String(c.inactiveTimeUnit || "hours");
    if (st) st.textContent = c.enabled ? "Motor Anti-Fuga ACTIVO." : "Motor Anti-Fuga PAUSADO.";
  } catch (err) {
    if (st) st.textContent = "Error cargando configuración: " + String(err && err.message ? err.message : err);
  }
  try {
    const s = await api("/admin/churn-stats");
    if (!box) return;
    box.replaceChildren();
    const head = document.createElement("div");
    head.style.cssText = "margin-bottom:8px;color:#e2e8f0;font-weight:700";
    head.textContent = "Últimos 30 días — Emitidos: " + Number(s.emitted || 0) + " · Canjeados: " + Number(s.redeemed || 0) + " (" + Number(s.conversionPct || 0).toFixed(1) + "%)";
    box.appendChild(head);
    const rows = s.recent || [];
    if (!rows.length) {
      const p = document.createElement("div");
      p.textContent = "Aún no se han emitido cupones automáticos de retención.";
      box.appendChild(p);
      return;
    }
    const tbl = document.createElement("table");
    const thead = document.createElement("thead");
    const hr = document.createElement("tr");
    ["Usuario", "Disparador", "Cupón", "Premio", "Estado"].forEach(function(h) {
      const th = document.createElement("th");
      th.textContent = h;
      hr.appendChild(th);
    });
    thead.appendChild(hr);
    tbl.appendChild(thead);
    const tb = document.createElement("tbody");
    rows.forEach(function(item) {
      const tr = document.createElement("tr");
      const used = Number(item.used_count || 0) > 0;
      const expired = Number(item.expires_at_ms || 0) < Date.now();
      const estado = used ? "Canjeado" : (expired ? "Expirado" : "Vigente");
      const premio = item.reward_type === "fixed_usd" ? ("-$" + Number(item.reward_value || 0).toFixed(2)) : (item.reward_type === "percent" ? (Number(item.reward_value || 0) + "% OFF") : ("+" + Number(item.reward_value || 0) + (item.time_unit === "days" ? "d" : "h")));
      ["#" + String(item.user_id || 0), String(item.trigger_type || ""), String(item.coupon_code || ""), premio, estado].forEach(function(val) {
        const td = document.createElement("td");
        td.textContent = val;
        tr.appendChild(td);
      });
      tb.appendChild(tr);
    });
    tbl.appendChild(tb);
    box.appendChild(tbl);
  } catch (err) {
    if (box) box.textContent = "Error cargando estadísticas: " + String(err && err.message ? err.message : err);
  }
}
async function saveChurnConfig() {
  const st = $("churnStatus");
  try {
    const payload = {
      enabled: Boolean($("chEnabled") && $("chEnabled").checked),
      cooldownDays: Number($("chCooldownDays") ? $("chCooldownDays").value : 30),
      expiringWindowHours: Number($("chExpHours") ? $("chExpHours").value : 24),
      expiringRewardType: String($("chExpType") ? $("chExpType").value : "fixed_usd"),
      expiringRewardValue: Number($("chExpVal") ? $("chExpVal").value : 2),
      inactiveDays: Number($("chInactDays") ? $("chInactDays").value : 5),
      inactiveRewardType: String($("chInactType") ? $("chInactType").value : "time"),
      inactiveRewardValue: Number($("chInactVal") ? $("chInactVal").value : 6),
      inactiveTimeUnit: String($("chInactUnit") ? $("chInactUnit").value : "hours")
    };
    const res = await api("/admin/churn-config", { config: payload });
    if (st) st.textContent = "Configuración Anti-Fuga guardada (" + (res.config && res.config.enabled ? "ACTIVO" : "PAUSADO") + ").";
  } catch (err) {
    if (st) st.textContent = "Error al guardar: " + String(err && err.message ? err.message : err);
  }
}

async function loadBlitzAdmin() {
  const tb = $("bzBody");
  const st = $("bzStatus");
  if (!tb) return;
  try {
    const d = await api("/admin/blitz-challenges");
    const list = d.challenges || [];
    tb.replaceChildren();
    if (st) st.textContent = "Retos registrados: " + list.length;
    list.forEach(function(ch) {
      const tr = document.createElement("tr");
      const now = Date.now();
      const active = Number(ch.active || 0) === 1;
      const ended = Number(ch.ends_at_ms || 0) < now;
      const modeTxt = (ch.scope === "clan" ? "CLAN" : "INDIV") + " · " + ch.target_value + " " + ch.metric;
      const rewardTxt = "+" + Number(ch.reward_xp || 0) + " XP / " + Number(ch.reward_diamonds || 0) + " 💎 / +" + Number(ch.reward_hours || 0) + "h";
      const stateTxt = (active ? (ended ? "Finalizado" : "Activo") : "Pausado") + " (" + Number(ch.claim_count || 0) + " recl.)";
      [ch.title, modeTxt, rewardTxt, stateTxt].forEach(function(val) {
        const td = document.createElement("td");
        td.textContent = String(val || "-");
        tr.appendChild(td);
      });
      const actTd = document.createElement("td");
      const tBtn = document.createElement("button");
      tBtn.className = "blue";
      tBtn.style.marginRight = "4px";
      tBtn.textContent = active ? "Pausar" : "Activar";
      tBtn.onclick = function() { toggleBlitz(ch.id, !active); };
      const dBtn = document.createElement("button");
      dBtn.className = "gray";
      dBtn.textContent = "Borrar";
      dBtn.onclick = function() { deleteBlitz(ch.id); };
      actTd.appendChild(tBtn);
      actTd.appendChild(dBtn);
      tr.appendChild(actTd);
      tb.appendChild(tr);
    });
  } catch (err) {
    if (st) st.textContent = "Error cargando retos: " + String(err && err.message ? err.message : err);
  }
}
async function createBlitzChallenge() {
  const st = $("bzStatus");
  try {
    await api("/admin/blitz-challenge", {
      title: String($("bzTitle") ? $("bzTitle").value : ""),
      description: String($("bzDesc") ? $("bzDesc").value : ""),
      scope: String($("bzScope") ? $("bzScope").value : "individual"),
      metric: String($("bzMetric") ? $("bzMetric").value : "orders"),
      targetValue: Number($("bzTarget") ? $("bzTarget").value : 25),
      durationHours: Number($("bzDur") ? $("bzDur").value : 48),
      startInHours: Number($("bzStart") ? $("bzStart").value : 0),
      rewardXp: Number($("bzXp") ? $("bzXp").value : 0),
      rewardDiamonds: Number($("bzDias") ? $("bzDias").value : 0),
      rewardHours: Number($("bzHrs") ? $("bzHrs").value : 0)
    });
    if ($("bzTitle")) $("bzTitle").value = "";
    if ($("bzDesc")) $("bzDesc").value = "";
    if (st) st.textContent = "Reto Weekend Blitz creado.";
    loadBlitzAdmin();
  } catch (err) {
    if (st) st.textContent = "Error creando reto: " + String(err && err.message ? err.message : err);
  }
}
async function toggleBlitz(id, active) {
  try {
    await api("/admin/toggle-blitz", { id: Number(id), active: Boolean(active) });
    loadBlitzAdmin();
  } catch (err) {
    if ($("bzStatus")) $("bzStatus").textContent = "Error: " + String(err && err.message ? err.message : err);
  }
}
async function deleteBlitz(id) {
  if (!confirm("¿Eliminar este reto Weekend Blitz?")) return;
  try {
    await api("/admin/delete-blitz", { id: Number(id) });
    loadBlitzAdmin();
  } catch (err) {
    if ($("bzStatus")) $("bzStatus").textContent = "Error: " + String(err && err.message ? err.message : err);
  }
}
async function loadClansAdmin() {
  const tb = $("clBody");
  const st = $("clPayStatus");
  if (!tb) return;
  try {
    const d = await api("/admin/clans");
    const list = d.clans || [];
    tb.replaceChildren();
    if (st) {
      const pCount = (d.payouts || []).length;
      st.textContent = "Clanes activos: " + list.length + " · Pagos Top 3 registrados: " + pCount;
    }
    list.forEach(function(c) {
      const tr = document.createElement("tr");
      [
        "#" + c.position,
        "[" + c.tag + "] " + c.name,
        c.inviteCode,
        c.memberCount + "/" + c.maxMembers,
        "$" + Number(c.totalEarnings || 0).toFixed(2),
        Number(c.totalOrders || 0) + " ord / " + Number(c.totalXp || 0) + " XP"
      ].forEach(function(val) {
        const td = document.createElement("td");
        td.textContent = String(val);
        tr.appendChild(td);
      });
      tb.appendChild(tr);
    });
  } catch (err) {
    if (st) st.textContent = "Error cargando clanes: " + String(err && err.message ? err.message : err);
  }
}
async function rewardTopClans() {
  const st = $("clPayStatus");
  const tag = String($("clTag") ? $("clTag").value : "").trim();
  if (!tag) {
    if (st) st.textContent = "Escribe una etiqueta única antes de premiar (ej. 2026-W52).";
    return;
  }
  if (!confirm("¿Acreditar premios a todos los miembros del Top 3 de clanes para '" + tag + "'?")) return;
  try {
    const res = await api("/admin/reward-top-clans", {
      rewardTag: tag,
      p1Hours: Number($("clP1H") ? $("clP1H").value : 24),
      p1Diamonds: Number($("clP1D") ? $("clP1D").value : 150),
      p2Hours: Number($("clP2H") ? $("clP2H").value : 12),
      p2Diamonds: Number($("clP2D") ? $("clP2D").value : 90),
      p3Hours: Number($("clP3H") ? $("clP3H").value : 6),
      p3Diamonds: Number($("clP3D") ? $("clP3D").value : 50)
    });
    const info = (res.rewarded || []).map(function(r) {
      return "#" + r.rank + " [" + r.tag + "] (" + r.members + " miemb.)";
    }).join(" · ");
    if (st) st.textContent = "Premios acreditados (" + tag + "): " + info;
    loadClansAdmin();
  } catch (err) {
    if (st) st.textContent = "Error premiando Top 3: " + String(err && err.message ? err.message : err);
  }
}

var DP_VIEW_MODE_KEY = "dp_admin_view_mode";
var deferredInstallPrompt = null;

function getNavUA() {
  try {
    return (typeof navigator !== "undefined" && navigator && navigator.userAgent) ? String(navigator.userAgent) : "";
  } catch (_) {
    return "";
  }
}
function isStandaloneMode() {
  try {
    var dm = typeof window !== "undefined" && window.matchMedia && window.matchMedia("(display-mode: standalone)").matches;
    var ios = typeof window !== "undefined" && window.navigator && window.navigator.standalone;
    return Boolean(dm || ios);
  } catch (_) {
    return false;
  }
}
function isIosSafari() {
  return /iPhone|iPad|iPod/i.test(getNavUA());
}
function shouldUseMobileView() {
  var saved = "auto";
  try { saved = localStorage.getItem(DP_VIEW_MODE_KEY) || "auto"; } catch (_) {}
  if (saved === "mobile") return true;
  if (saved === "desktop") return false;
  var ua = /Android|iPhone|iPod|Mobile|BlackBerry|IEMobile|Opera Mini/i.test(getNavUA());
  var w = (typeof window !== "undefined" && Number(window.innerWidth)) ? Number(window.innerWidth) : 1280;
  var sw = (typeof window !== "undefined" && window.screen && Number(window.screen.width)) ? Number(window.screen.width) : 9999;
  var narrow = w <= 900;
  var touch = false;
  try {
    touch = Boolean(typeof window !== "undefined" && window.matchMedia && window.matchMedia("(pointer: coarse)").matches && Math.min(sw, w) <= 1024);
  } catch (_) {}
  return Boolean(ua || narrow || touch);
}
function applyResponsiveMode() {
  if (typeof document === "undefined" || !document.body || !document.body.classList) return;
  var useMob = shouldUseMobileView();
  document.body.classList.toggle("mobile-view", useMob);
  document.body.classList.toggle("desktop-view", !useMob);
  if (!useMob) closeMobileDrawer();
  var tBtn = $("viewModeToggleBtn");
  if (tBtn) tBtn.textContent = useMob ? "🖥 Cambiar a escritorio" : "📱 Cambiar a vista móvil";
  document.body.classList.toggle("is-standalone", isStandaloneMode());
}
function toggleViewMode() {
  if (typeof document === "undefined" || !document.body || !document.body.classList) return;
  var currentlyMob = document.body.classList.contains("mobile-view");
  var next = currentlyMob ? "desktop" : "mobile";
  try { localStorage.setItem(DP_VIEW_MODE_KEY, next); } catch (_) {}
  applyResponsiveMode();
  showToast(next === "mobile" ? "Vista móvil activada." : "Vista escritorio activada.", "ok");
}
function openMobileDrawer() {
  if (typeof document !== "undefined" && document.body && document.body.classList) {
    document.body.classList.add("drawer-open");
  }
}
function closeMobileDrawer() {
  if (typeof document !== "undefined" && document.body && document.body.classList) {
    document.body.classList.remove("drawer-open");
  }
}
function extractBadgeCount(txt) {
  var s = String(txt || "");
  var a = s.lastIndexOf("(");
  var b = s.lastIndexOf(")");
  if (a !== -1 && b > a + 1) {
    var n = parseInt(s.slice(a + 1, b), 10);
    return n > 0 ? n : 0;
  }
  return 0;
}
function syncMobileBadges() {
  var pairs = [["alertsTabBtn", "mBadgeAlerts"], ["ticketsTabBtn", "mBadgeTickets"]];
  for (var i = 0; i < pairs.length; i++) {
    var src = $(pairs[i][0]);
    var dst = $(pairs[i][1]);
    if (!src || !dst || !dst.classList) continue;
    var n = extractBadgeCount(src.textContent);
    dst.textContent = n > 99 ? "99+" : String(n);
    dst.classList.toggle("show", n > 0);
  }
}
function labelTable(tbl) {
  if (!tbl || !tbl.tHead || !tbl.tBodies || !tbl.tBodies.length) return;
  var headRow = tbl.tHead.rows && tbl.tHead.rows[0];
  if (!headRow) return;
  var headers = [];
  for (var i = 0; i < headRow.cells.length; i++) {
    headers.push(String(headRow.cells[i].textContent || "").trim());
  }
  for (var b = 0; b < tbl.tBodies.length; b++) {
    var rows = tbl.tBodies[b].rows;
    for (var r = 0; r < rows.length; r++) {
      var tr = rows[r];
      var cells = tr.cells;
      if (cells.length === 1 && cells[0].colSpan > 1) {
        tr.classList.add("empty-row");
        cells[0].removeAttribute("data-label");
        continue;
      }
      tr.classList.remove("empty-row");
      for (var c = 0; c < cells.length; c++) {
        var lbl = headers[c] || "";
        if (cells[c].getAttribute("data-label") !== lbl) {
          cells[c].setAttribute("data-label", lbl);
        }
      }
    }
  }
}
var labelTimer = null;
function scheduleLabelTables() {
  if (labelTimer || typeof document === "undefined" || typeof document.querySelectorAll !== "function") return;
  labelTimer = setTimeout(function() {
    labelTimer = null;
    var tables = document.querySelectorAll("#panel table");
    for (var i = 0; i < tables.length; i++) labelTable(tables[i]);
    syncMobileBadges();
  }, 60);
}
function updateInstallButtons() {
  if (typeof document !== "undefined" && document.body && document.body.classList) {
    document.body.classList.toggle("is-standalone", isStandaloneMode());
  }
  var ids = ["installBtnLogin", "installBtnSidebar", "mInstallTopBtn"];
  for (var i = 0; i < ids.length; i++) {
    var el = $(ids[i]);
    if (!el) continue;
    el.title = deferredInstallPrompt ? "Instalar Panel Admin" : "Cómo instalar en este navegador";
  }
}
function promptInstallAdmin() {
  if (isStandaloneMode()) {
    showToast("El panel ya está instalado.", "ok");
    return;
  }
  if (deferredInstallPrompt) {
    var ev = deferredInstallPrompt;
    deferredInstallPrompt = null;
    ev.prompt();
    ev.userChoice.then(function(choice) {
      if (choice && choice.outcome === "accepted") {
        showToast("Instalando DashPilotAuto Admin...", "ok");
      }
      updateInstallButtons();
    }).catch(function() { updateInstallButtons(); });
    return;
  }
  var NL = String.fromCharCode(10);
  if (isIosSafari()) {
    alert("Para instalar en iPhone/iPad:" + NL + "1. Toca el botón Compartir en Safari." + NL + "2. Elige 'Agregar a pantalla de inicio'." + NL + "3. Pulsa 'Agregar'.");
    return;
  }
  alert("Para instalar el Panel Admin:" + NL + "1. Abre el menú de tu navegador (⋮)." + NL + "2. Toca 'Instalar aplicación' o 'Agregar a pantalla de inicio'.");
}
if (typeof window !== "undefined" && typeof window.addEventListener === "function") {
  window.addEventListener("beforeinstallprompt", function(e) {
    e.preventDefault();
    deferredInstallPrompt = e;
    updateInstallButtons();
  });
  window.addEventListener("appinstalled", function() {
    deferredInstallPrompt = null;
    if (typeof document !== "undefined" && document.body && document.body.classList) {
      document.body.classList.add("is-standalone");
    }
    showToast("DP Admin instalado en tu dispositivo.", "ok");
  });
  var resizeTimer = null;
  window.addEventListener("resize", function() {
    if (resizeTimer) clearTimeout(resizeTimer);
    resizeTimer = setTimeout(applyResponsiveMode, 120);
  });
  window.addEventListener("keydown", function(e) {
    if (e.key === "Escape") {
      closeMobileDrawer();
      if ($("editModal") && $("editModal").style.display === "flex") closeEdit();
    }
  });
}
if (typeof document !== "undefined" && document.body && document.body.classList) {
  applyResponsiveMode();
  updateInstallButtons();
  scheduleLabelTables();
  if (typeof window !== "undefined" && window.MutationObserver && $("panel")) {
    var panelObs = new MutationObserver(scheduleLabelTables);
    panelObs.observe($("panel"), { childList: true, subtree: true, characterData: true });
  }
}
if (typeof navigator !== "undefined" && navigator && "serviceWorker" in navigator && navigator.serviceWorker && typeof navigator.serviceWorker.register === "function") {
  navigator.serviceWorker.register("/admin/sw.js", { scope: "/admin" }).catch(function() {});
}

var CACHE_CLANS_218 = [];
function openCmdPalette() {
  var bg = $("cmdPaletteBg");
  var inp = $("cmdPaletteInput");
  if (!bg) return;
  bg.style.display = "flex";
  if (inp) { inp.value = ""; try { inp.focus(); } catch (_) {} }
  if (!CACHE_CLANS_218.length && adminKey) {
    api("/admin/clans").then(function(d) { CACHE_CLANS_218 = d.clans || []; renderCmdPalette(); }).catch(function() {});
  }
  renderCmdPalette();
}
function closeCmdPalette() {
  var bg = $("cmdPaletteBg");
  if (bg) bg.style.display = "none";
}
function renderCmdPalette() {
  var listEl = $("cmdPaletteList");
  if (!listEl || typeof document === "undefined" || typeof document.createElement !== "function") return;
  var q = String($("cmdPaletteInput") ? $("cmdPaletteInput").value : "").trim().toLowerCase();
  listEl.replaceChildren();
  var items = [];
  var tabDefs = [
    ["users", "Usuarios y Control"], ["alerts", "Centro de Alertas"], ["tickets", "Soporte / Tickets"],
    ["audit", "Auditoría y Métricas"], ["announcements", "Anuncios y Banners"], ["ranked", "Ranked, Clanes y Blitz"],
    ["community212", "Comunidad y Estado"], ["commercial213", "Comercial y Membresías"], ["ops218", "Centro Ops, D1-KV, Flash y Duelos"], ["sales224", "Centro de Ventas (Planes, Tienda y Recargas)"], ["wallet220", "Wallet, Ledger y Gift Drops"], ["store220", "Tienda, DashPass y Pases"], ["ux220", "Tutorial y Badges UX"],
    ["payments", "Pagos y Cupones"], ["features", "Funciones por Pestaña"], ["config", "Referidos y Config"]
  ];
  tabDefs.forEach(function(td) {
    if (!q || td[1].toLowerCase().indexOf(q) !== -1 || td[0].indexOf(q) !== -1) {
      items.push({ tag: "Pestaña", label: td[1], run: function() { showTab(td[0], null); } });
    }
  });
  (CACHE.users || []).forEach(function(u) {
    if (items.length > 26) return;
    var hay = (String(u.username || "") + " " + String(u.email || "") + " " + String(u.name || "") + " " + String(u.device_id || "")).toLowerCase();
    if (q && hay.indexOf(q) !== -1) {
      items.push({
        tag: "Usuario",
        label: String(u.username || ("DP-" + u.id)) + " · " + String(u.email || ""),
        run: function() { showTab("users", null); openEdit(Number(u.id)); }
      });
    }
  });
  (CACHE.coupons || []).forEach(function(c) {
    if (items.length > 32) return;
    if (q && String(c.code || "").toLowerCase().indexOf(q) !== -1) {
      items.push({
        tag: "Cupón",
        label: String(c.code) + " (" + Number(c.used_count || 0) + "/" + Number(c.max_uses || 0) + ")",
        run: function() { showTab("payments", null); }
      });
    }
  });
  (CACHE_CLANS_218 || []).forEach(function(c) {
    if (items.length > 36) return;
    var hay = (String(c.tag || "") + " " + String(c.name || "") + " " + String(c.inviteCode || "")).toLowerCase();
    if (q && hay.indexOf(q) !== -1) {
      items.push({
        tag: "Clan",
        label: "[" + String(c.tag) + "] " + String(c.name) + " · " + String(c.inviteCode || ""),
        run: function() { showTab("ranked", null); }
      });
    }
  });
  (CACHE_TICKETS || []).forEach(function(t) {
    if (items.length > 40) return;
    var hay = ("#" + t.id + " " + String(t.subject || "") + " " + String(t.email || "") + " " + String(t.username || "")).toLowerCase();
    if (q && hay.indexOf(q) !== -1) {
      items.push({
        tag: "Ticket",
        label: "#" + Number(t.id) + " " + String(t.subject || ""),
        run: function() { showTab("tickets", null); }
      });
    }
  });
  if (!items.length) {
    var empty = document.createElement("div");
    empty.style.cssText = "color:#94a3b8;font-size:13px;padding:12px;text-align:center";
    empty.textContent = "Sin coincidencias para '" + q + "'.";
    listEl.appendChild(empty);
    return;
  }
  items.slice(0, 18).forEach(function(it) {
    var btn = document.createElement("button");
    btn.type = "button";
    btn.className = "cmd-item";
    var lbl = document.createElement("span");
    lbl.textContent = it.label;
    var tg = document.createElement("span");
    tg.className = "cmd-tag";
    tg.textContent = it.tag;
    btn.appendChild(lbl);
    btn.appendChild(tg);
    btn.onclick = function() { closeCmdPalette(); it.run(); };
    listEl.appendChild(btn);
  });
}
if (typeof window !== "undefined" && typeof window.addEventListener === "function") {
  window.addEventListener("keydown", function(e) {
    if ((e.metaKey || e.ctrlKey) && String(e.key || "").toLowerCase() === "k") {
      if (typeof e.preventDefault === "function") e.preventDefault();
      if ($("panel") && $("panel").classList && $("panel").classList.contains("visible")) openCmdPalette();
    } else if (e.key === "Escape") {
      closeCmdPalette();
    }
  });
}

async function loadKvInspector218() {
  var tb = $("kvInspectBody"), st = $("kvInspectStatus");
  if (!tb) return;
  if (st) st.textContent = "Comparando D1 contra LICENSES_KV...";
  try {
    var q = encodeURIComponent(String($("kvSearchInput") ? $("kvSearchInput").value : "").trim());
    var d = await api("/admin/ops-kv-inspect-218?q=" + q);
    var rows = d.items || [];
    tb.replaceChildren();
    var mismatches = 0;
    rows.forEach(function(it) {
      if (it.mismatch) mismatches++;
      var tr = document.createElement("tr");
      var d1Txt = String(it.d1Tier || "none").toUpperCase() + (it.d1Blocked ? " (BLOQ)" : "") + " · " + (it.d1ExpiresAtMs > 0 ? new Date(it.d1ExpiresAtMs).toLocaleDateString() : "-");
      var kvTxt = it.kvFound ? (String(it.kvTier || "none").toUpperCase() + (it.kvBlocked ? " (BLOQ)" : "") + " · " + (it.kvExpiresAtMs > 0 ? new Date(it.kvExpiresAtMs).toLocaleDateString() : "-")) : "SIN CLAVE KV";
      [String(it.username || ("#" + it.id)) + " (" + String(it.deviceId || "-") + ")", d1Txt, kvTxt, it.mismatch ? "DESFASE" : "OK"].forEach(function(val) {
        var td = document.createElement("td");
        td.textContent = val;
        tr.appendChild(td);
      });
      var act = document.createElement("td");
      var btn = document.createElement("button");
      btn.type = "button";
      btn.className = it.mismatch ? "amber" : "blue";
      btn.textContent = "Resincronizar KV";
      btn.onclick = function() { repairKvUser218(it.id); };
      act.appendChild(btn);
      tr.appendChild(act);
      tb.appendChild(tr);
    });
    if (st) st.textContent = "Inspeccionados: " + rows.length + " · Desfases detectados: " + mismatches;
  } catch (err) {
    if (st) st.textContent = "Error inspeccionando D1/KV: " + String(err && err.message ? err.message : err);
  }
}
async function repairKvUser218(userId) {
  try {
    await api("/admin/ops-kv-repair-218", { userId: Number(userId) });
    loadKvInspector218();
  } catch (err) {
    if ($("kvInspectStatus")) $("kvInspectStatus").textContent = "Error reparando KV: " + String(err && err.message ? err.message : err);
  }
}
async function loadOpsCenter218() {
  var sum = $("opsCenterSummary"), dlqTb = $("opsDlqBody"), box = $("opsIncModBox"), st = $("opsCenterStatus");
  if (!sum) return;
  try {
    var d = await api("/admin/ops-center-218");
    sum.replaceChildren();
    var m = d.metrics || {};
    [
      ["Muestras 24h", String(Number(m.samples24h || 0)), "#38bdf8"],
      ["Errores 5xx (24h)", String(Number(m.errors5xx24h || 0)), Number(m.errors5xx24h || 0) > 0 ? "#f87171" : "#4ade80"],
      ["Latencia Media", Number(m.avgMs24h || 0).toFixed(0) + " ms", "#facc15"],
      ["Webhooks DLQ", String((d.dlq || []).length), (d.dlq || []).length > 0 ? "#fbbf24" : "#4ade80"],
      ["Incidentes Activos", String((d.incidents || []).filter(function(x) { return x.state !== "resolved"; }).length), "#f87171"],
      ["Moderación Pend.", String((d.moderation || []).length), "#a78bfa"]
    ].forEach(function(card) {
      renderSaasCard(sum, card[0], card[1], card[2]);
    });
    if (dlqTb) {
      dlqTb.replaceChildren();
      (d.dlq || []).forEach(function(item) {
        var tr = document.createElement("tr");
        [String(item.event_hash || "").slice(0, 12), String(item.event_type || "-"), String(item.status || 0), String(item.attempts || 1)].forEach(function(v) {
          var td = document.createElement("td");
          td.textContent = v;
          tr.appendChild(td);
        });
        var tdA = document.createElement("td");
        var b = document.createElement("button");
        b.type = "button";
        b.className = "blue";
        b.textContent = "Marcar Resuelto";
        b.onclick = function() { resolveDlq218(item.event_hash); };
        tdA.appendChild(b);
        tr.appendChild(tdA);
        dlqTb.appendChild(tr);
      });
    }
    if (box) {
      var incTxt = (d.incidents || []).slice(0, 5).map(function(i) { return "[" + i.service + "] " + i.state + " (" + i.reason + ")"; }).join(" · ") || "Sin incidentes recientes.";
      var modTxt = (d.moderation || []).slice(0, 5).map(function(r) { return "Clan #" + r.clan_id + " (" + r.reason + "/" + r.state + ")"; }).join(" · ") || "Sin reportes pendientes.";
      box.textContent = "Incidentes: " + incTxt + " | Moderación: " + modTxt;
    }
    if (st) st.textContent = "Centro operativo actualizado " + new Date().toLocaleTimeString();
  } catch (err) {
    if (st) st.textContent = "Error Centro Ops: " + String(err && err.message ? err.message : err);
  }
}
async function resolveDlq218(eventHash) {
  try {
    await api("/admin/ops-dlq-resolve-218", { eventHash: String(eventHash || "") });
    loadOpsCenter218();
  } catch (err) {
    if ($("opsCenterStatus")) $("opsCenterStatus").textContent = "Error DLQ: " + String(err && err.message ? err.message : err);
  }
}
async function loadFlashAdmin218() {
  var tb = $("flashBody218"), ab = $("abandonedBox218"), st = $("flashStatus218");
  if (!tb) return;
  try {
    var d = await api("/admin/flash-events-218");
    tb.replaceChildren();
    (d.events || []).forEach(function(ev) {
      var tr = document.createElement("tr");
      var active = Number(ev.active || 0) === 1 && Number(ev.ends_at_ms || 0) > Date.now();
      var ben = (ev.discount_percent > 0 ? ("-" + ev.discount_percent + "% ") : "") + "XP x" + Number(ev.xp_multiplier || 1).toFixed(1) + (ev.diamonds_bonus > 0 ? (" +" + ev.diamonds_bonus + "💎") : "");
      [ev.title + " [" + ev.badge + "]", ben, new Date(Number(ev.ends_at_ms || 0)).toLocaleString(), active ? "ACTIVO" : "INACTIVO"].forEach(function(v) {
        var td = document.createElement("td");
        td.textContent = String(v);
        tr.appendChild(td);
      });
      var tdA = document.createElement("td");
      var tBtn = document.createElement("button");
      tBtn.type = "button"; tBtn.className = "blue"; tBtn.style.marginRight = "4px";
      tBtn.textContent = Number(ev.active || 0) === 1 ? "Pausar" : "Activar";
      tBtn.onclick = function() { toggleFlash218(ev.id, Number(ev.active || 0) !== 1); };
      var dBtn = document.createElement("button");
      dBtn.type = "button"; dBtn.className = "gray";
      dBtn.textContent = "Borrar";
      dBtn.onclick = function() { deleteFlash218(ev.id); };
      tdA.appendChild(tBtn); tdA.appendChild(dBtn);
      tr.appendChild(tdA);
      tb.appendChild(tr);
    });
    if (ab) {
      var list = d.abandoned || [];
      ab.textContent = list.length ? list.slice(0, 8).map(function(a) {
        return String(a.email || a.device_id || "Invitado") + " (" + a.plan_id + " $" + (Number(a.amount_cents || 0) / 100).toFixed(2) + ")";
      }).join(" · ") : "Sin carritos abandonados registrados.";
    }
    if (st) st.textContent = "Eventos Flash: " + (d.events || []).length + " · Carritos abandonados: " + (d.abandoned || []).length;
  } catch (err) {
    if (st) st.textContent = "Error Flash: " + String(err && err.message ? err.message : err);
  }
}
async function createFlashEvent218() {
  try {
    await api("/admin/flash-events-218", {
      title: String($("flTitle") ? $("flTitle").value : ""),
      badge: String($("flBadge") ? $("flBadge").value : "FLASH"),
      discountPercent: Number($("flDisc") ? $("flDisc").value : 0),
      xpMultiplier: Number($("flXp") ? $("flXp").value : 1),
      diamondsBonus: Number($("flDia") ? $("flDia").value : 0),
      durationHours: Number($("flDur") ? $("flDur").value : 6)
    });
    if ($("flTitle")) $("flTitle").value = "";
    loadFlashAdmin218();
  } catch (err) {
    if ($("flashStatus218")) $("flashStatus218").textContent = "Error: " + String(err && err.message ? err.message : err);
  }
}
async function toggleFlash218(id, active) {
  await api("/admin/flash-events-218", { toggleId: Number(id), active: Boolean(active) });
  loadFlashAdmin218();
}
async function deleteFlash218(id) {
  if (!confirm("¿Eliminar este evento Flash?")) return;
  await api("/admin/flash-events-218", { deleteId: Number(id) });
  loadFlashAdmin218();
}
async function loadDuelsAdmin218() {
  var tb = $("duelsBody218"), st = $("duelsStatus218");
  if (!tb) return;
  try {
    var d = await api("/admin/clan-duels-218");
    tb.replaceChildren();
    (d.duels || []).forEach(function(du) {
      var tr = document.createElement("tr");
      [
        du.weekKey,
        "[" + du.clanA.tag + "] vs [" + du.clanB.tag + "]",
        "$" + Number(du.clanA.score || 0).toFixed(0) + " - $" + Number(du.clanB.score || 0).toFixed(0),
        "+" + du.rewardDiamonds + "💎 / +" + du.rewardHours + "h",
        du.status
      ].forEach(function(v) {
        var td = document.createElement("td");
        td.textContent = String(v);
        tr.appendChild(td);
      });
      tb.appendChild(tr);
    });
    if (st) st.textContent = "Duelos registrados: " + (d.duels || []).length;
  } catch (err) {
    if (st) st.textContent = "Error duelos: " + String(err && err.message ? err.message : err);
  }
}
async function autoMatchClanDuels218() {
  try {
    var r = await api("/admin/clan-duels-218", { autoMatch: true });
    if ($("duelsStatus218")) $("duelsStatus218").textContent = "Emparejados " + Number(r.created || 0) + " duelos 1v1.";
    loadDuelsAdmin218();
  } catch (err) {
    if ($("duelsStatus218")) $("duelsStatus218").textContent = "Error: " + String(err && err.message ? err.message : err);
  }
}

var EP_WALLET_FROZEN_220 = false;
var CACHE_STORE_220 = [];
function switchEditTab220(pane, btn) {
  if (typeof document === "undefined" || typeof document.querySelectorAll !== "function") return;
  document.querySelectorAll(".ep-pane").forEach(function(p) { p.classList.remove("active"); });
  document.querySelectorAll(".ep-tab").forEach(function(t) { t.classList.remove("active"); });
  var target = $("ep-pane-" + pane);
  if (target) target.classList.add("active");
  if (btn && btn.classList) btn.classList.add("active");
}
function initEditModal220(u) {
  var uname = String(u.username || ("DP-" + u.id));
  if ($("epAvatar")) $("epAvatar").textContent = uname.replace(/[^A-Za-z0-9]/g, "").slice(0, 2).toUpperCase() || "DP";
  if ($("epHeaderTitle")) $("epHeaderTitle").textContent = uname + " · " + String(u.name || "Driver");
  if ($("epHeaderMeta")) $("epHeaderMeta").textContent = String(u.email || "") + " · Plan " + String(u.tier || "none").toUpperCase();
  var firstBtn = typeof document !== "undefined" && typeof document.querySelector === "function" ? document.querySelector('.ep-tab[data-eptab="profile"]') : null;
  switchEditTab220("profile", firstBtn);
  if ($("epWalletMsg")) $("epWalletMsg").textContent = "";
  loadEditUserWallet220(u.id);
}
async function loadEditUserWallet220(userId) {
  try {
    var d = await api("/admin/user-wallet-220?userId=" + encodeURIComponent(userId));
    var a = d.account || {};
    EP_WALLET_FROZEN_220 = Boolean(a.isFrozen);
    if ($("epWUsd")) $("epWUsd").textContent = "$" + (Number(a.usdCents || 0) / 100).toFixed(2);
    if ($("epWPromo")) $("epWPromo").textContent = "$" + (Number(a.promoCents || 0) / 100).toFixed(2);
    if ($("epWTokens")) $("epWTokens").textContent = String(Number(a.dpTokens || 0));
    if ($("epWPasses")) $("epWPasses").textContent = String((d.passes || []).filter(function(p) { return p.status === "stored"; }).length);
    if ($("epWState")) $("epWState").textContent = EP_WALLET_FROZEN_220 ? "CONGELADA" : ("VIP " + Number(a.vipLevel || 0));
    if ($("epFreezeBtn")) $("epFreezeBtn").textContent = EP_WALLET_FROZEN_220 ? "Descongelar Wallet" : "Congelar Wallet";
    if ($("epKvSummary")) $("epKvSummary").textContent = d.kvStatus || "KV verificado.";
    var txBox = $("epUserTxList");
    if (txBox) {
      txBox.replaceChildren();
      var txs = d.transactions || [];
      if (!txs.length) {
        txBox.textContent = "Sin movimientos de wallet registrados.";
      } else {
        txs.slice(0, 12).forEach(function(tx) {
          var row = document.createElement("div");
          row.style.cssText = "background:#0c111c;border:1px solid #1e293b;border-radius:8px;padding:7px 9px";
          row.textContent = new Date(Number(tx.created_at_ms || 0)).toLocaleDateString() + " · " + String(tx.kind) + " · " + String(tx.asset) + " (" + Number(tx.amount || 0) + ") — " + String(tx.note || "");
          txBox.appendChild(row);
        });
      }
    }
  } catch (err) {
    if ($("epWalletMsg")) $("epWalletMsg").textContent = "Error cargando wallet: " + String(err && err.message ? err.message : err);
  }
}
async function applyWalletAdjust220() {
  var uid = Number($("eId").value || 0);
  var asset = String($("epAdjAsset") ? $("epAdjAsset").value : "usd_cents");
  var amount = Number($("epAdjAmt") ? $("epAdjAmt").value : 0);
  var note = String($("epAdjNote") ? $("epAdjNote").value : "").trim();
  if (!uid || !note) {
    if ($("epWalletMsg")) $("epWalletMsg").textContent = "Escribe un motivo obligatorio antes de ajustar.";
    return;
  }
  try {
    await api("/admin/wallet-adjust-220", { userId: uid, asset: asset, amount: amount, note: note });
    if ($("epAdjNote")) $("epAdjNote").value = "";
    if ($("epWalletMsg")) $("epWalletMsg").textContent = "Ajuste registrado en ledger inmutable.";
    loadEditUserWallet220(uid);
  } catch (err) {
    if ($("epWalletMsg")) $("epWalletMsg").textContent = "Error: " + String(err && err.message ? err.message : err);
  }
}
async function toggleFreezeWallet220() {
  var uid = Number($("eId").value || 0);
  var next = !EP_WALLET_FROZEN_220;
  if (!confirm(next ? "¿Congelar la billetera de este usuario?" : "¿Descongelar la billetera de este usuario?")) return;
  await api("/admin/wallet-adjust-220", { userId: uid, freeze: next, note: next ? "Congelación administrativa" : "Descongelación administrativa" });
  loadEditUserWallet220(uid);
}
async function quickModalGrant220(hours) {
  var uid = Number($("eId").value || 0);
  if (!uid) return;
  await quickGrantById(uid, hours);
  loadEditUserWallet220(uid);
}
async function repairModalKv220() {
  var uid = Number($("eId").value || 0);
  if (!uid) return;
  await api("/admin/ops-kv-repair-218", { userId: uid });
  loadEditUserWallet220(uid);
}
async function revokeModalSession220() {
  var uid = Number($("eId").value || 0);
  if (!uid) return;
  await revokeProSession(uid);
}

async function loadWalletAdmin220() {
  var sum = $("w220Summary"), st = $("w220Status"), gdTb = $("gdBody220"), txTb = $("wTxBody220");
  if (!sum) return;
  try {
    var d = await api("/admin/wallet-overview-220");
    var t = d.totals || {}, p = d.policy || {};
    sum.replaceChildren();
    [
      ["Saldo USD Total", "$" + (Number(t.usdCents || 0) / 100).toFixed(2), "#4ade80"],
      ["Crédito Promo", "$" + (Number(t.promoCents || 0) / 100).toFixed(2), "#38bdf8"],
      ["DP Tokens", String(Number(t.dpTokens || 0)), "#facc15"],
      ["Pases Guardados", String(Number(t.storedPasses || 0)), "#c084fc"],
      ["Wallets Congeladas", String(Number(t.frozenCount || 0)), "#f87171"]
    ].forEach(function(c) { renderSaasCard(sum, c[0], c[1], c[2]); });
    if ($("wpP2pTokens")) $("wpP2pTokens").checked = Boolean(p.p2pTokensEnabled);
    if ($("wpP2pUsd")) $("wpP2pUsd").checked = Boolean(p.p2pUsdEnabled);
    if ($("wpDailyUsd")) $("wpDailyUsd").value = String(Math.round(Number(p.dailyTransferLimitUsdCents || 5000) / 100));
    if ($("wpCashback")) $("wpCashback").value = String(Number(p.cashbackPct || 5));
    if ($("wpTopupBonus")) $("wpTopupBonus").value = String(Number(p.topupBonusPct || 10));
    if ($("wpTopupTok")) $("wpTopupTok").value = String(Number(p.topupTokensPerUsd || 10));
    if (gdTb) {
      gdTb.replaceChildren();
      (d.giftDrops || []).forEach(function(g) {
        var tr = document.createElement("tr");
        [g.code, g.title, g.reward_type + " (" + g.reward_value + ")", g.claimed_count + "/" + g.max_claims, Number(g.active || 0) === 1 ? "ACTIVO" : "PAUSADO"].forEach(function(v) {
          var td = document.createElement("td"); td.textContent = String(v); tr.appendChild(td);
        });
        var tdA = document.createElement("td");
        var b = document.createElement("button"); b.type = "button"; b.className = "gray"; b.textContent = "Borrar";
        b.onclick = function() { deleteGiftDrop220(g.id); };
        tdA.appendChild(b); tr.appendChild(tdA); gdTb.appendChild(tr);
      });
    }
    if (txTb) {
      txTb.replaceChildren();
      (d.transactions || []).forEach(function(tx) {
        var tr = document.createElement("tr");
        [new Date(Number(tx.created_at_ms || 0)).toLocaleString(), "#" + tx.user_id, tx.kind, tx.asset + " (" + tx.amount + ")", tx.note || "-"].forEach(function(v) {
          var td = document.createElement("td"); td.textContent = String(v); tr.appendChild(td);
        });
        txTb.appendChild(tr);
      });
    }
    if (st) st.textContent = "Consola Wallet actualizada " + new Date().toLocaleTimeString();
  } catch (err) {
    if (st) st.textContent = "Error cargando Wallet: " + String(err && err.message ? err.message : err);
  }
}
async function saveWalletPolicy220() {
  await api("/admin/wallet-policy-220", {
    p2pTokensEnabled: Boolean($("wpP2pTokens") && $("wpP2pTokens").checked),
    p2pUsdEnabled: Boolean($("wpP2pUsd") && $("wpP2pUsd").checked),
    dailyTransferLimitUsdCents: Math.round(Number($("wpDailyUsd") ? $("wpDailyUsd").value : 50) * 100),
    cashbackPct: Number($("wpCashback") ? $("wpCashback").value : 5),
    topupBonusPct: Number($("wpTopupBonus") ? $("wpTopupBonus").value : 10),
    topupTokensPerUsd: Number($("wpTopupTok") ? $("wpTopupTok").value : 10)
  });
  loadWalletAdmin220();
}
async function createGiftDrop220() {
  await api("/admin/gift-drop-220", {
    code: String($("gdCode") ? $("gdCode").value : ""),
    title: String($("gdTitle") ? $("gdTitle").value : "Regalo DashPilot"),
    rewardType: String($("gdType") ? $("gdType").value : "dp_tokens"),
    rewardValue: Number($("gdVal") ? $("gdVal").value : 100),
    maxClaims: Number($("gdMax") ? $("gdMax").value : 10),
    days: Number($("gdDays") ? $("gdDays").value : 7)
  });
  if ($("gdCode")) $("gdCode").value = "";
  if ($("gdTitle")) $("gdTitle").value = "";
  loadWalletAdmin220();
}
async function deleteGiftDrop220(id) {
  if (!confirm("¿Eliminar este Gift Drop?")) return;
  await api("/admin/gift-drop-220", { deleteId: Number(id) });
  loadWalletAdmin220();
}

async function loadStoreAdmin220() {
  var tb = $("stBody220"), st = $("st220Status");
  if (!tb) return;
  try {
    var d = await api("/admin/store-catalog-220");
    CACHE_STORE_220 = d.items || [];
    tb.replaceChildren();
    CACHE_STORE_220.forEach(function(it) {
      var tr = document.createElement("tr");
      var prices = "$" + (Number(it.price_usd_cents || 0) / 100).toFixed(2) + " / " + Number(it.price_tokens || 0) + " tok / " + Number(it.price_diamonds || 0) + " 💎";
      [String(it.icon || "🛍️") + " " + String(it.title) + " (" + String(it.item_key) + ")", String(it.category), prices, Number(it.active || 0) === 1 ? "ACTIVO" : "PAUSADO"].forEach(function(v) {
        var td = document.createElement("td"); td.textContent = v; tr.appendChild(td);
      });
      var tdA = document.createElement("td"); tdA.className = "row";
      var eBtn = document.createElement("button"); eBtn.type = "button"; eBtn.className = "blue"; eBtn.textContent = "Editar";
      eBtn.onclick = function() { editStoreItem220(it.id); };
      var dBtn = document.createElement("button"); dBtn.type = "button"; dBtn.className = "gray"; dBtn.textContent = "Borrar";
      dBtn.onclick = function() { deleteStoreItem220(it.id); };
      tdA.appendChild(eBtn); tdA.appendChild(dBtn); tr.appendChild(tdA); tb.appendChild(tr);
    });
    if (st) st.textContent = "Artículos en catálogo: " + CACHE_STORE_220.length;
  } catch (err) {
    if (st) st.textContent = "Error catálogo: " + String(err && err.message ? err.message : err);
  }
}
function editStoreItem220(id) {
  var it = CACHE_STORE_220.find(function(x) { return Number(x.id) === Number(id); });
  if (!it) return;
  if ($("stId")) $("stId").value = it.id;
  if ($("stKey")) $("stKey").value = it.item_key || "";
  if ($("stCat")) $("stCat").value = it.category || "pass";
  if ($("stIcon")) $("stIcon").value = it.icon || "🛍️";
  if ($("stTitle")) $("stTitle").value = it.title || "";
  if ($("stBadge")) $("stBadge").value = it.badge || "";
  if ($("stDesc")) $("stDesc").value = it.description || "";
  if ($("stUsd")) $("stUsd").value = (Number(it.price_usd_cents || 0) / 100).toFixed(2);
  if ($("stTok")) $("stTok").value = String(it.price_tokens || 0);
  if ($("stDia")) $("stDia").value = String(it.price_diamonds || 0);
  if ($("stPayload")) $("stPayload").value = it.payload_json || "{}";
}
function resetStoreForm220() {
  ["stId", "stKey", "stTitle", "stBadge", "stDesc"].forEach(function(k) { if ($(k)) $(k).value = ""; });
  if ($("stUsd")) $("stUsd").value = "4.99";
  if ($("stTok")) $("stTok").value = "0";
  if ($("stDia")) $("stDia").value = "0";
  if ($("stPayload")) $("stPayload").value = "{}";
}
async function saveStoreItem220() {
  await api("/admin/store-catalog-220", {
    id: $("stId") && $("stId").value ? Number($("stId").value) : null,
    itemKey: String($("stKey") ? $("stKey").value : ""),
    category: String($("stCat") ? $("stCat").value : "pass"),
    icon: String($("stIcon") ? $("stIcon").value : "🛍️"),
    title: String($("stTitle") ? $("stTitle").value : ""),
    badge: String($("stBadge") ? $("stBadge").value : ""),
    description: String($("stDesc") ? $("stDesc").value : ""),
    priceUsdCents: Math.round(Number($("stUsd") ? $("stUsd").value : 0) * 100),
    priceTokens: Number($("stTok") ? $("stTok").value : 0),
    priceDiamonds: Number($("stDia") ? $("stDia").value : 0),
    payloadJson: String($("stPayload") ? $("stPayload").value : "{}")
  });
  resetStoreForm220();
  loadStoreAdmin220();
}
async function deleteStoreItem220(id) {
  if (!confirm("¿Eliminar artículo del catálogo?")) return;
  await api("/admin/store-catalog-220", { deleteId: Number(id) });
  loadStoreAdmin220();
}

async function loadUxAdmin220() {
  var st = $("ux220Status");
  try {
    var d = await api("/admin/ux-config-220");
    var c = d.config || {};
    if ($("uxEnabled")) $("uxEnabled").checked = Boolean(c.enabled);
    if ($("uxVersion")) $("uxVersion").value = String(c.tourVersion || 1);
    if ($("uxWelcomeEs")) $("uxWelcomeEs").value = String(c.welcomeTitleEs || "");
    if ($("uxWelcomeEn")) $("uxWelcomeEn").value = String(c.welcomeTitleEn || "");
    if ($("uxJsonEditor")) $("uxJsonEditor").value = JSON.stringify({ steps: c.steps || [], tabBadges: c.tabBadges || {} }, null, 2);
    if (st) st.textContent = "Configuración UX cargada (versión tutorial " + Number(c.tourVersion || 1) + ").";
  } catch (err) {
    if (st) st.textContent = "Error UX: " + String(err && err.message ? err.message : err);
  }
}
async function saveUxAdmin220() {
  var st = $("ux220Status");
  var parsed = {};
  try { parsed = JSON.parse($("uxJsonEditor") ? $("uxJsonEditor").value : "{}"); }
  catch (e) { if (st) st.textContent = "JSON inválido: " + e.message; return; }
  await api("/admin/ux-config-220", {
    enabled: Boolean($("uxEnabled") && $("uxEnabled").checked),
    tourVersion: Number($("uxVersion") ? $("uxVersion").value : 1),
    welcomeTitleEs: String($("uxWelcomeEs") ? $("uxWelcomeEs").value : ""),
    welcomeTitleEn: String($("uxWelcomeEn") ? $("uxWelcomeEn").value : ""),
    steps: Array.isArray(parsed.steps) ? parsed.steps : [],
    tabBadges: parsed.tabBadges && typeof parsed.tabBadges === "object" ? parsed.tabBadges : {}
  });
  if (st) st.textContent = "Configuración de Tutorial y Badges publicada en /app-config.";
}

var CACHE_SALES_PLANS_224 = [];
var CACHE_SALES_STORE_224 = [];
var CACHE_SALES_TOPUPS_224 = [];
var SALES_ICONS_224 = ["⚡","💎","👑","🎟️","🔥","🚀","🪙","📦","🎨","✨","💳","💵","🎁","🛡️","🏆","🌟","⏱️","🏁"];

function renderIconPicker224(containerId, inputId) {
  var box = $(containerId);
  if (!box || typeof document === "undefined" || typeof document.createElement !== "function") return;
  box.replaceChildren();
  SALES_ICONS_224.forEach(function(ico) {
    var b = document.createElement("button");
    b.type = "button";
    b.className = "icon-chip";
    b.textContent = ico;
    b.onclick = function() { if ($(inputId)) $(inputId).value = ico; };
    box.appendChild(b);
  });
}
function switchSalesPane224(name, btn) {
  if (typeof document === "undefined" || typeof document.querySelectorAll !== "function") return;
  document.querySelectorAll(".sales-pane").forEach(function(p) { p.classList.remove("active"); });
  document.querySelectorAll(".sales-stab").forEach(function(t) { t.classList.remove("active"); });
  var target = $("sales-pane-" + name);
  if (target) target.classList.add("active");
  if (btn && btn.classList) btn.classList.add("active");
}
async function loadSalesCenter224() {
  renderIconPicker224("spIconPicker", "spIcon");
  renderIconPicker224("ssIconPicker", "ssIcon");
  renderIconPicker224("suIconPicker", "suIcon");
  var st = $("sales224Status");
  if (st) st.textContent = "Cargando planes, catálogo y recargas...";
  try {
    var res = await Promise.all([
      api("/admin/sales-plans-224"),
      api("/admin/store-catalog-220"),
      api("/admin/sales-topups-224")
    ]);
    CACHE_SALES_PLANS_224 = res[0].plans || [];
    CACHE_SALES_STORE_224 = res[1].items || [];
    CACHE_SALES_TOPUPS_224 = res[2].packs || [];
    renderSalesPlans224();
    renderSalesStore224();
    renderSalesTopups224();
    if (st) st.textContent = "Planes: " + CACHE_SALES_PLANS_224.length + " · Tienda: " + CACHE_SALES_STORE_224.length + " · Recargas: " + CACHE_SALES_TOPUPS_224.length;
  } catch (err) {
    if (st) st.textContent = "Error cargando Centro de Ventas: " + String(err && err.message ? err.message : err);
  }
}
function renderSalesPlans224() {
  var tb = $("spBody224");
  if (!tb) return;
  tb.replaceChildren();
  CACHE_SALES_PLANS_224.forEach(function(p) {
    var tr = document.createElement("tr");
    var isAct = Number(p.active || 0) === 1;
    [
      String(p.icon || "⭐") + " " + String(p.label || p.plan_id) + " (" + String(p.plan_id) + ")",
      String(p.tier || "").toUpperCase() + " · " + String(p.duration || "") + " (" + Number(p.duration_hours || 0) + "h)",
      "$" + (Number(p.amount_cents || 0) / 100).toFixed(2),
      String(p.badge || "-"),
      isAct ? "ACTIVO" : "PAUSADO"
    ].forEach(function(v) {
      var td = document.createElement("td"); td.textContent = v; tr.appendChild(td);
    });
    var tdA = document.createElement("td"); tdA.className = "row";
    var eB = document.createElement("button"); eB.type = "button"; eB.className = "blue"; eB.textContent = "Editar";
    eB.onclick = function() { editSalesPlan224(p.plan_id); };
    var tB = document.createElement("button"); tB.type = "button"; tB.className = isAct ? "amber" : "emerald"; tB.textContent = isAct ? "Pausar" : "Activar";
    tB.onclick = function() { toggleSalesPlan224(p.plan_id, !isAct); };
    var dB = document.createElement("button"); dB.type = "button"; dB.className = "gray"; dB.textContent = "Eliminar";
    dB.onclick = function() { deleteSalesPlan224(p.plan_id); };
    tdA.appendChild(eB); tdA.appendChild(tB); tdA.appendChild(dB);
    tr.appendChild(tdA); tb.appendChild(tr);
  });
}
function editSalesPlan224(planId) {
  var p = CACHE_SALES_PLANS_224.find(function(x) { return x.plan_id === planId; });
  if (!p) return;
  if ($("spEditOriginalId")) $("spEditOriginalId").value = p.plan_id;
  if ($("spPlanId")) $("spPlanId").value = p.plan_id;
  if ($("spIcon")) $("spIcon").value = p.icon || "⭐";
  if ($("spTier")) $("spTier").value = p.tier || "pro";
  if ($("spDuration")) $("spDuration").value = p.duration || "monthly";
  if ($("spHours")) $("spHours").value = String(p.duration_hours || 24);
  if ($("spUsd")) $("spUsd").value = (Number(p.amount_cents || 0) / 100).toFixed(2);
  if ($("spLabel")) $("spLabel").value = p.label || "";
  if ($("spName")) $("spName").value = p.name || "";
  if ($("spBadge")) $("spBadge").value = p.badge || "";
  if ($("spOrder")) $("spOrder").value = String(p.sort_order || 0);
}
function resetSalesPlanForm224() {
  ["spEditOriginalId","spPlanId","spLabel","spName","spBadge"].forEach(function(k) { if ($(k)) $(k).value = ""; });
  if ($("spIcon")) $("spIcon").value = "⚡";
  if ($("spHours")) $("spHours").value = "720";
  if ($("spUsd")) $("spUsd").value = "4.49";
}
async function saveSalesPlan224() {
  try {
    await api("/admin/sales-plans-224", {
      originalPlanId: String($("spEditOriginalId") ? $("spEditOriginalId").value : ""),
      planId: String($("spPlanId") ? $("spPlanId").value : ""),
      icon: String($("spIcon") ? $("spIcon").value : "⭐"),
      tier: String($("spTier") ? $("spTier").value : "pro"),
      duration: String($("spDuration") ? $("spDuration").value : "monthly"),
      durationHours: Number($("spHours") ? $("spHours").value : 24),
      amountCents: Math.round(Number($("spUsd") ? $("spUsd").value : 0) * 100),
      label: String($("spLabel") ? $("spLabel").value : ""),
      name: String($("spName") ? $("spName").value : ""),
      badge: String($("spBadge") ? $("spBadge").value : ""),
      sortOrder: Number($("spOrder") ? $("spOrder").value : 10)
    });
    resetSalesPlanForm224();
    loadSalesCenter224();
  } catch (err) {
    if ($("sales224Status")) $("sales224Status").textContent = "Error guardando plan: " + String(err && err.message ? err.message : err);
  }
}
async function toggleSalesPlan224(planId, active) {
  await api("/admin/sales-plans-224", { togglePlanId: planId, active: Boolean(active) });
  loadSalesCenter224();
}
async function deleteSalesPlan224(planId) {
  if (!confirm("¿Eliminar el plan '" + planId + "'?")) return;
  await api("/admin/sales-plans-224", { deletePlanId: planId });
  loadSalesCenter224();
}

function renderSalesStore224() {
  var tb = $("ssBody224");
  if (!tb) return;
  tb.replaceChildren();
  CACHE_SALES_STORE_224.forEach(function(it) {
    var tr = document.createElement("tr");
    var isAct = Number(it.active || 0) === 1;
    var pr = "$" + (Number(it.price_usd_cents || 0) / 100).toFixed(2) + " / " + Number(it.price_tokens || 0) + " 🪙 / " + Number(it.price_diamonds || 0) + " 💎";
    [
      String(it.icon || "🛍️") + " " + String(it.title) + " (" + String(it.item_key) + ")",
      String(it.category || ""),
      pr,
      isAct ? "ACTIVO" : "PAUSADO"
    ].forEach(function(v) {
      var td = document.createElement("td"); td.textContent = v; tr.appendChild(td);
    });
    var tdA = document.createElement("td"); tdA.className = "row";
    var eB = document.createElement("button"); eB.type = "button"; eB.className = "blue"; eB.textContent = "Editar";
    eB.onclick = function() { editSalesStore224(it.id); };
    var tB = document.createElement("button"); tB.type = "button"; tB.className = isAct ? "amber" : "emerald"; tB.textContent = isAct ? "Pausar" : "Activar";
    tB.onclick = function() { toggleSalesStore224(it.id, !isAct); };
    var dB = document.createElement("button"); dB.type = "button"; dB.className = "gray"; dB.textContent = "Eliminar";
    dB.onclick = function() { deleteSalesStore224(it.id); };
    tdA.appendChild(eB); tdA.appendChild(tB); tdA.appendChild(dB);
    tr.appendChild(tdA); tb.appendChild(tr);
  });
}
function editSalesStore224(id) {
  var it = CACHE_SALES_STORE_224.find(function(x) { return Number(x.id) === Number(id); });
  if (!it) return;
  if ($("ssId")) $("ssId").value = it.id;
  if ($("ssIcon")) $("ssIcon").value = it.icon || "🛍️";
  if ($("ssKey")) $("ssKey").value = it.item_key || "";
  if ($("ssCat")) $("ssCat").value = it.category || "pass";
  if ($("ssTitle")) $("ssTitle").value = it.title || "";
  if ($("ssBadge")) $("ssBadge").value = it.badge || "";
  if ($("ssDesc")) $("ssDesc").value = it.description || "";
  if ($("ssUsd")) $("ssUsd").value = (Number(it.price_usd_cents || 0) / 100).toFixed(2);
  if ($("ssTok")) $("ssTok").value = String(it.price_tokens || 0);
  if ($("ssDia")) $("ssDia").value = String(it.price_diamonds || 0);
  if ($("ssPayload")) $("ssPayload").value = it.payload_json || "{}";
}
function resetSalesStoreForm224() {
  ["ssId","ssKey","ssTitle","ssBadge","ssDesc"].forEach(function(k) { if ($(k)) $(k).value = ""; });
  if ($("ssIcon")) $("ssIcon").value = "🎟️";
  if ($("ssUsd")) $("ssUsd").value = "4.99";
  if ($("ssTok")) $("ssTok").value = "0";
  if ($("ssDia")) $("ssDia").value = "0";
  if ($("ssPayload")) $("ssPayload").value = "{}";
}
async function saveSalesStore224() {
  try {
    await api("/admin/store-catalog-220", {
      id: $("ssId") && $("ssId").value ? Number($("ssId").value) : null,
      itemKey: String($("ssKey") ? $("ssKey").value : ""),
      category: String($("ssCat") ? $("ssCat").value : "pass"),
      icon: String($("ssIcon") ? $("ssIcon").value : "🛍️"),
      title: String($("ssTitle") ? $("ssTitle").value : ""),
      badge: String($("ssBadge") ? $("ssBadge").value : ""),
      description: String($("ssDesc") ? $("ssDesc").value : ""),
      priceUsdCents: Math.round(Number($("ssUsd") ? $("ssUsd").value : 0) * 100),
      priceTokens: Number($("ssTok") ? $("ssTok").value : 0),
      priceDiamonds: Number($("ssDia") ? $("ssDia").value : 0),
      payloadJson: String($("ssPayload") ? $("ssPayload").value : "{}")
    });
    resetSalesStoreForm224();
    loadSalesCenter224();
  } catch (err) {
    if ($("sales224Status")) $("sales224Status").textContent = "Error guardando artículo: " + String(err && err.message ? err.message : err);
  }
}
async function toggleSalesStore224(id, active) {
  await api("/admin/store-catalog-220", { toggleId: Number(id), active: Boolean(active) });
  loadSalesCenter224();
}
async function deleteSalesStore224(id) {
  if (!confirm("¿Eliminar este artículo de la tienda?")) return;
  await api("/admin/store-catalog-220", { deleteId: Number(id) });
  loadSalesCenter224();
}

function renderSalesTopups224() {
  var tb = $("suBody224");
  if (!tb) return;
  tb.replaceChildren();
  CACHE_SALES_TOPUPS_224.forEach(function(pk) {
    var tr = document.createElement("tr");
    var isAct = Number(pk.active || 0) === 1;
    [
      String(pk.icon || "💵") + " " + String(pk.title || ""),
      "$" + (Number(pk.amount_cents || 0) / 100).toFixed(2),
      String(pk.badge || "-"),
      isAct ? "ACTIVO" : "PAUSADO"
    ].forEach(function(v) {
      var td = document.createElement("td"); td.textContent = v; tr.appendChild(td);
    });
    var tdA = document.createElement("td"); tdA.className = "row";
    var eB = document.createElement("button"); eB.type = "button"; eB.className = "blue"; eB.textContent = "Editar";
    eB.onclick = function() { editSalesTopup224(pk.id); };
    var tB = document.createElement("button"); tB.type = "button"; tB.className = isAct ? "amber" : "emerald"; tB.textContent = isAct ? "Pausar" : "Activar";
    tB.onclick = function() { toggleSalesTopup224(pk.id, !isAct); };
    var dB = document.createElement("button"); dB.type = "button"; dB.className = "gray"; dB.textContent = "Eliminar";
    dB.onclick = function() { deleteSalesTopup224(pk.id); };
    tdA.appendChild(eB); tdA.appendChild(tB); tdA.appendChild(dB);
    tr.appendChild(tdA); tb.appendChild(tr);
  });
}
function editSalesTopup224(id) {
  var pk = CACHE_SALES_TOPUPS_224.find(function(x) { return Number(x.id) === Number(id); });
  if (!pk) return;
  if ($("suId")) $("suId").value = pk.id;
  if ($("suIcon")) $("suIcon").value = pk.icon || "💵";
  if ($("suTitle")) $("suTitle").value = pk.title || "";
  if ($("suUsd")) $("suUsd").value = (Number(pk.amount_cents || 0) / 100).toFixed(2);
  if ($("suBadge")) $("suBadge").value = pk.badge || "";
  if ($("suOrder")) $("suOrder").value = String(pk.sort_order || 0);
}
function resetSalesTopupForm224() {
  ["suId","suTitle","suBadge"].forEach(function(k) { if ($(k)) $(k).value = ""; });
  if ($("suIcon")) $("suIcon").value = "💵";
  if ($("suUsd")) $("suUsd").value = "25";
}
async function saveSalesTopup224() {
  try {
    await api("/admin/sales-topups-224", {
      id: $("suId") && $("suId").value ? Number($("suId").value) : null,
      icon: String($("suIcon") ? $("suIcon").value : "💵"),
      title: String($("suTitle") ? $("suTitle").value : ""),
      amountCents: Math.round(Number($("suUsd") ? $("suUsd").value : 5) * 100),
      badge: String($("suBadge") ? $("suBadge").value : ""),
      sortOrder: Number($("suOrder") ? $("suOrder").value : 0)
    });
    resetSalesTopupForm224();
    loadSalesCenter224();
  } catch (err) {
    if ($("sales224Status")) $("sales224Status").textContent = "Error guardando recarga: " + String(err && err.message ? err.message : err);
  }
}
async function toggleSalesTopup224(id, active) {
  await api("/admin/sales-topups-224", { toggleId: Number(id), active: Boolean(active) });
  loadSalesCenter224();
}
async function deleteSalesTopup224(id) {
  if (!confirm("¿Eliminar este paquete de recarga?")) return;
  await api("/admin/sales-topups-224", { deleteId: Number(id) });
  loadSalesCenter224();
}
</script>
</body>
</html>`;


const MULTI_APP_LABEL_DEFAULTS = {
  "com.doordash.driverapp": ["accept","aceptar","decline","rechazar"],
  "com.ubercab.driver": ["accept","aceptar","delivery request","solicitud de entrega","match"],
  "com.instacart.shopper": ["accept batch","view batch","aceptar lote","aceptar pedido"],
  "com.walmart.sparkdriver": ["accept offer","aceptar oferta","accept","aceptar","round robin"],
  "com.amazon.rabbit": ["accept","aceptar","reserve","reservar","schedule block"]
};
function sanitizePlatformProfiles(input) {
  const out = {};
  const source = input && typeof input === "object" && !Array.isArray(input) ? input : {};
  for (const [pkg, defaults] of Object.entries(MULTI_APP_LABEL_DEFAULTS)) {
    const supplied = source[pkg]?.offerLabels;
    if (supplied !== undefined && (!Array.isArray(supplied) || !supplied.length || supplied.length > 20 ||
        supplied.some(v => typeof v !== "string" || !v.trim() || v.length > 48))) {
      throw new Error("Etiquetas de oferta inválidas: " + pkg);
    }
    out[pkg] = {offerLabels: [...new Set((supplied || defaults).map(v => v.trim().toLowerCase()))]};
  }
  return out;
}
const DEFAULT_OCR_RULES = {
  platformProfiles: sanitizePlatformProfiles(null),
  version: 1,
  payoutRegex: "\\$\\s*(\\d+(?:\\.\\d{1,2})?)",
  milesRegex: "(\\d+(?:\\.\\d+)?)\\s*(?:mi|miles|millas)",
  minutesRegex: "(\\d+)\\s*(?:min|mins|minutos|minutes)",
  stopsRegex: "(\\d+)\\s*(?:paradas|stops|pedidos|orders|entregas|pickups)",
  acceptKeywords: ["aceptar", "accept"],
  declineKeywords: ["rechazar", "decline", "rechazar oferta", "decline offer"],
  confirmDeclineKeywords: ["confirmar rechazo", "confirm decline"],
  arKeywords: ["aceptación", "aceptacion", "acceptance", "tasa de aceptación"]
};

function sanitizeOcrRules(input) {
  const src = input && typeof input === "object" ? input : {};
  const regexFields = ["payoutRegex", "milesRegex", "minutesRegex", "stopsRegex"];
  const kwFields = ["acceptKeywords", "declineKeywords", "confirmDeclineKeywords", "arKeywords"];
  const out = { version: Math.max(1, Math.min(9999, Math.trunc(Number(src.version || DEFAULT_OCR_RULES.version) || 1))),
    platformProfiles: sanitizePlatformProfiles(src.platformProfiles) };
  for (const f of regexFields) {
    const val = typeof src[f] === "string" && src[f].trim() ? src[f].trim() : DEFAULT_OCR_RULES[f];
    if (val.length > 240) throw new Error("Regex demasiado largo en " + f);
    new RegExp(val, "i");
    out[f] = val;
  }
  for (const f of kwFields) {
    const raw = Array.isArray(src[f]) ? src[f] : DEFAULT_OCR_RULES[f];
    const clean = raw
      .map(v => String(v || "").trim().toLowerCase())
      .filter(Boolean)
      .slice(0, 20)
      .map(v => v.slice(0, 48));
    if (!clean.length) throw new Error("Lista vacía en " + f);
    out[f] = clean;
  }
  return out;
}

function getOcrRulesFromConfig(config) {
  try {
    if (config && config.ocr_rules_json) {
      return sanitizeOcrRules(JSON.parse(config.ocr_rules_json));
    }
  } catch (_) {}
  return { ...DEFAULT_OCR_RULES };
}

const DEFAULT_CHURN_CONFIG = {
  enabled: true,
  expiringWindowHours: 24,
  expiringRewardType: "fixed_usd",
  expiringRewardValue: 2,
  expiringCouponHours: 48,
  inactiveDays: 5,
  inactiveRewardType: "time",
  inactiveRewardValue: 6,
  inactiveTimeUnit: "hours",
  inactiveRewardTier: "pro",
  inactiveCouponHours: 48,
  cooldownDays: 30
};

function sanitizeChurnConfig(input) {
  const src = input && typeof input === "object" ? input : {};
  const validTypes = new Set(["fixed_usd", "percent", "time"]);
  const validUnits = new Set(["hours", "days"]);
  const validTiers = new Set(["basic", "pro", "elite"]);
  const num = (v, def, min, max) => {
    const n = Number(v);
    return Number.isFinite(n) ? Math.max(min, Math.min(max, n)) : def;
  };
  const expType = validTypes.has(String(src.expiringRewardType || "")) ? String(src.expiringRewardType) : DEFAULT_CHURN_CONFIG.expiringRewardType;
  const inactType = validTypes.has(String(src.inactiveRewardType || "")) ? String(src.inactiveRewardType) : DEFAULT_CHURN_CONFIG.inactiveRewardType;
  const inactUnit = validUnits.has(String(src.inactiveTimeUnit || "")) ? String(src.inactiveTimeUnit) : DEFAULT_CHURN_CONFIG.inactiveTimeUnit;
  const inactTier = validTiers.has(String(src.inactiveRewardTier || "")) ? String(src.inactiveRewardTier) : DEFAULT_CHURN_CONFIG.inactiveRewardTier;
  return {
    enabled: src.enabled !== undefined ? Boolean(src.enabled) : DEFAULT_CHURN_CONFIG.enabled,
    expiringWindowHours: Math.round(num(src.expiringWindowHours, DEFAULT_CHURN_CONFIG.expiringWindowHours, 1, 168)),
    expiringRewardType: expType,
    expiringRewardValue: Number(num(src.expiringRewardValue, DEFAULT_CHURN_CONFIG.expiringRewardValue, 0.5, expType === "percent" ? 90 : 100).toFixed(2)),
    expiringCouponHours: Math.round(num(src.expiringCouponHours, DEFAULT_CHURN_CONFIG.expiringCouponHours, 6, 168)),
    inactiveDays: Math.round(num(src.inactiveDays, DEFAULT_CHURN_CONFIG.inactiveDays, 1, 90)),
    inactiveRewardType: inactType,
    inactiveRewardValue: Number(num(src.inactiveRewardValue, DEFAULT_CHURN_CONFIG.inactiveRewardValue, 0.5, inactType === "percent" ? 90 : 100).toFixed(2)),
    inactiveTimeUnit: inactUnit,
    inactiveRewardTier: inactTier,
    inactiveCouponHours: Math.round(num(src.inactiveCouponHours, DEFAULT_CHURN_CONFIG.inactiveCouponHours, 6, 168)),
    cooldownDays: Math.round(num(src.cooldownDays, DEFAULT_CHURN_CONFIG.cooldownDays, 1, 180))
  };
}

function getChurnConfig(config) {
  try {
    if (config && config.churn_config_json) {
      return sanitizeChurnConfig(JSON.parse(config.churn_config_json));
    }
  } catch (_) {}
  return { ...DEFAULT_CHURN_CONFIG };
}

function formatRetentionOffer(row) {
  const rType = String(row.reward_type || "fixed_usd");
  const rVal = Number(row.reward_value || 0);
  const tUnit = String(row.time_unit || "hours");
  const rTier = String(row.reward_tier || "pro").toUpperCase();
  const rewardLabel = rType === "fixed_usd"
    ? `$${rVal.toFixed(2)} USD OFF`
    : rType === "percent"
      ? `${Math.round(rVal)}% OFF`
      : `+${rVal}${tUnit === "days" ? "d" : "h"} ${rTier}`;
  const isExpiring = row.trigger_type === "expiring_24h";
  return {
    triggerType: row.trigger_type,
    code: row.coupon_code,
    rewardType: rType,
    rewardValue: rVal,
    timeUnit: tUnit,
    rewardTier: String(row.reward_tier || "pro"),
    rewardLabel,
    expiresAtMs: Number(row.expires_at_ms || 0),
    title: isExpiring ? "Tu licencia vence pronto" : "¡Bienvenido de vuelta!",
    message: isExpiring
      ? `Renueva ahora con ${rewardLabel} usando tu cupón exclusivo.`
      : `Reactiva tu turno con ${rewardLabel} de regalo.`
  };
}

async function evaluateChurnRetentionOffer(env, user, prevSeenMs, active) {
  try {
    if (!env.DB || !user || !user.id || user.role === "admin" || user.is_blocked) return null;
    const now = Date.now();
    if (Number(user.blocked_until_ms || 0) > now) return null;

    const cfgMap = await getConfigMap(env);
    const cfg = getChurnConfig(cfgMap);
    if (!cfg.enabled) return null;

    // 1. Devolver oferta vigente sin canjear si ya existe
    const existing = await env.DB.prepare(
      `SELECT o.trigger_type, o.coupon_code, o.reward_type, o.reward_value, o.time_unit, o.reward_tier, o.expires_at_ms
       FROM dp_churn_offers o
       INNER JOIN coupons c ON c.code = o.coupon_code
       WHERE o.user_id = ? AND o.expires_at_ms > ? AND c.active = 1 AND c.used_count < c.max_uses
       ORDER BY o.id DESC LIMIT 1`
    ).bind(user.id, now).first();
    if (existing) return formatRetentionOffer(existing);

    // 2. Verificar enfriamiento por cuenta
    const lastOffer = await env.DB.prepare(
      "SELECT created_at_ms FROM dp_churn_offers WHERE user_id = ? ORDER BY id DESC LIMIT 1"
    ).bind(user.id).first();
    if (lastOffer && (now - Number(lastOffer.created_at_ms || 0)) < cfg.cooldownDays * 86400000) {
      return null;
    }

    // 3. Evaluar disparadores
    const expMs = Number(user.expires_at_ms || 0);
    let triggerType = "";
    let rType = "";
    let rVal = 0;
    let tUnit = "hours";
    let rTier = "pro";
    let couponHours = 48;

    if (active && expMs > now && (expMs - now) <= cfg.expiringWindowHours * 3600000) {
      triggerType = "expiring_24h";
      rType = cfg.expiringRewardType;
      rVal = cfg.expiringRewardValue;
      couponHours = cfg.expiringCouponHours;
    } else if (!active && prevSeenMs > 0 && (now - prevSeenMs) >= cfg.inactiveDays * 86400000) {
      triggerType = "inactive_5d";
      rType = cfg.inactiveRewardType;
      rVal = cfg.inactiveRewardValue;
      tUnit = cfg.inactiveTimeUnit;
      rTier = cfg.inactiveRewardTier;
      couponHours = cfg.inactiveCouponHours;
    } else {
      return null;
    }

    const bytes = crypto.getRandomValues(new Uint8Array(4));
    const rand = Array.from(bytes, b => b.toString(36).toUpperCase()).join("").replace(/[^A-Z0-9]/g, "").slice(0, 6).padEnd(6, "X");
    const code = `${triggerType === "expiring_24h" ? "RET" : "BACK"}-${rand}`;
    const pct = rType === "percent" ? Math.min(95, Math.max(1, Math.round(rVal))) : 0;
    const couponExpMs = now + couponHours * 3600000;

    await env.DB.prepare(
      `INSERT INTO coupons (code, discount_percent, reward_type, reward_value, time_unit, reward_tier, max_uses, used_count, expires_at_ms, active, created_at_ms)
       VALUES (?, ?, ?, ?, ?, ?, 1, 0, ?, 1, ?)`
    ).bind(code, pct, rType, rVal, tUnit, rTier, couponExpMs, now).run();

    await env.DB.prepare(
      `INSERT INTO dp_churn_offers (user_id, trigger_type, coupon_code, reward_type, reward_value, time_unit, reward_tier, expires_at_ms, created_at_ms)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)`
    ).bind(user.id, triggerType, code, rType, rVal, tUnit, rTier, couponExpMs, now).run();

    return formatRetentionOffer({
      trigger_type: triggerType,
      coupon_code: code,
      reward_type: rType,
      reward_value: rVal,
      time_unit: tUnit,
      reward_tier: rTier,
      expires_at_ms: couponExpMs
    });
  } catch (_) {
    return null;
  }
}

const CLAN_MAX_MEMBERS = 15;
const CLAN_SWITCH_COOLDOWN_MS = 24 * 3600000;

function generateClanInviteCode() {
  const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  const bytes = crypto.getRandomValues(new Uint8Array(6));
  let out = "";
  for (let i = 0; i < bytes.length; i++) out += alphabet[bytes[i] % alphabet.length];
  return out;
}

function blitzMetricValue(metric, row) {
  if (metric === "earnings") return Number(row.total_earnings || 0);
  if (metric === "xp") return Number(row.xp_points || 0);
  return Number(row.accepted_orders || 0);
}

function blitzBaselineValue(metric, row) {
  if (metric === "earnings") return Number(row.baseline_earnings || 0);
  if (metric === "xp") return Number(row.baseline_xp || 0);
  return Number(row.baseline_orders || 0);
}

async function fetchTopClans(db, limit = 20) {
  const rows = (await db.prepare(
    `SELECT c.id, c.name, c.tag, c.description, c.invite_code, c.leader_user_id, c.max_members, c.created_at_ms,
            COUNT(CASE WHEN u.is_blocked = 0 THEN 1 END) AS member_count,
            COALESCE(SUM(CASE WHEN u.is_blocked = 0 THEN u.total_earnings ELSE 0 END), 0) AS total_earnings,
            COALESCE(SUM(CASE WHEN u.is_blocked = 0 THEN u.accepted_orders ELSE 0 END), 0) AS total_orders,
            COALESCE(SUM(CASE WHEN u.is_blocked = 0 THEN u.xp_points ELSE 0 END), 0) AS total_xp
     FROM dp_clans c
     LEFT JOIN dp_clan_members m ON m.clan_id = c.id
     LEFT JOIN users u ON u.id = m.user_id
     GROUP BY c.id
     HAVING member_count > 0
     ORDER BY total_earnings DESC, total_xp DESC, member_count DESC, c.id ASC
     LIMIT ?`
  ).bind(Math.max(1, Math.min(50, Number(limit || 20)))).all()).results || [];
  return rows.map((r, idx) => ({
    position: idx + 1,
    id: Number(r.id),
    name: String(r.name || ""),
    tag: String(r.tag || ""),
    description: String(r.description || ""),
    inviteCode: String(r.invite_code || ""),
    leaderUserId: Number(r.leader_user_id || 0),
    maxMembers: Number(r.max_members || CLAN_MAX_MEMBERS),
    memberCount: Number(r.member_count || 0),
    totalEarnings: Number(r.total_earnings || 0),
    totalOrders: Number(r.total_orders || 0),
    totalXp: Number(r.total_xp || 0)
  }));
}

async function enrollUserInActiveClanBlitz(db, user, clanId, nowMs) {
  if (!user || !clanId) return;
  const activeClanChallenges = (await db.prepare(
    "SELECT id FROM dp_blitz_challenges WHERE active = 1 AND scope = 'clan' AND starts_at_ms <= ? AND ends_at_ms >= ?"
  ).bind(nowMs, nowMs).all()).results || [];
  for (const ch of activeClanChallenges) {
    await db.prepare(
      `INSERT INTO dp_blitz_progress (challenge_id, user_id, clan_id, baseline_orders, baseline_earnings, baseline_xp, joined_at_ms)
       VALUES (?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(challenge_id, user_id) DO UPDATE SET
         clan_id = excluded.clan_id,
         baseline_orders = excluded.baseline_orders,
         baseline_earnings = excluded.baseline_earnings,
         baseline_xp = excluded.baseline_xp,
         joined_at_ms = excluded.joined_at_ms`
    ).bind(
      Number(ch.id),
      Number(user.id),
      Number(clanId),
      Number(user.accepted_orders || 0),
      Number(user.total_earnings || 0),
      Number(user.xp_points || 0),
      nowMs
    ).run();
  }
}

async function ensureBlitzProgressRows(db, challenges, user, myClanId, nowMs) {
  if (!user) return;
  for (const ch of challenges) {
    if (Number(ch.starts_at_ms || 0) > nowMs) continue;
    if (ch.scope === "individual") {
      await db.prepare(
        `INSERT OR IGNORE INTO dp_blitz_progress (challenge_id, user_id, clan_id, baseline_orders, baseline_earnings, baseline_xp, joined_at_ms)
         VALUES (?, ?, 0, ?, ?, ?, ?)`
      ).bind(
        Number(ch.id),
        Number(user.id),
        Number(user.accepted_orders || 0),
        Number(user.total_earnings || 0),
        Number(user.xp_points || 0),
        nowMs
      ).run();
    } else if (ch.scope === "clan" && myClanId > 0) {
      const members = (await db.prepare(
        `SELECT u.id, u.accepted_orders, u.total_earnings, u.xp_points
         FROM dp_clan_members m
         INNER JOIN users u ON u.id = m.user_id
         WHERE m.clan_id = ? AND u.is_blocked = 0`
      ).bind(myClanId).all()).results || [];
      for (const m of members) {
        await db.prepare(
          `INSERT OR IGNORE INTO dp_blitz_progress (challenge_id, user_id, clan_id, baseline_orders, baseline_earnings, baseline_xp, joined_at_ms)
           VALUES (?, ?, ?, ?, ?, ?, ?)`
        ).bind(
          Number(ch.id),
          Number(m.id),
          Number(myClanId),
          Number(m.accepted_orders || 0),
          Number(m.total_earnings || 0),
          Number(m.xp_points || 0),
          nowMs
        ).run();
      }
    }
  }
}

async function computeBlitzProgress(db, ch, user, myClanId) {
  const metric = String(ch.metric || "orders");
  if (!user) return 0;
  if (ch.scope === "individual") {
    const p = await db.prepare(
      "SELECT baseline_orders, baseline_earnings, baseline_xp FROM dp_blitz_progress WHERE challenge_id = ? AND user_id = ?"
    ).bind(Number(ch.id), Number(user.id)).first();
    if (!p) return 0;
    return Math.max(0, blitzMetricValue(metric, user) - blitzBaselineValue(metric, p));
  }
  if (!myClanId) return 0;
  const rows = (await db.prepare(
    `SELECT u.accepted_orders, u.total_earnings, u.xp_points, p.baseline_orders, p.baseline_earnings, p.baseline_xp
     FROM dp_clan_members m
     INNER JOIN users u ON u.id = m.user_id
     INNER JOIN dp_blitz_progress p ON p.challenge_id = ? AND p.user_id = m.user_id AND p.clan_id = m.clan_id
     WHERE m.clan_id = ? AND u.is_blocked = 0`
  ).bind(Number(ch.id), myClanId).all()).results || [];
  let sum = 0;
  for (const r of rows) {
    sum += Math.max(0, blitzMetricValue(metric, r) - blitzBaselineValue(metric, r));
  }
  return sum;
}

const DEFAULT_PLAN_ICONS_224 = {
  basic: "🛡️",
  pro: "⚡",
  elite: "👑"
};

const DEFAULT_TOPUP_PACKS_224 = [
  ["Recarga Rápida $5", "💵", "", 500, 1],
  ["Recarga $10", "💳", "", 1000, 2],
  ["Recarga Popular $25", "🔥", "+BONO", 2500, 3],
  ["Recarga PRO $50", "🚀", "TOP", 5000, 4],
  ["Recarga VIP $100", "👑", "MAX", 10000, 5]
];

async function ensureSalesSchema224(db) {
  if (!db) return;
  try {
    await db.prepare(
      `CREATE TABLE IF NOT EXISTS dp_billing_plans_224 (
        plan_id TEXT PRIMARY KEY, tier TEXT NOT NULL, duration TEXT NOT NULL,
        duration_hours INTEGER NOT NULL, label TEXT NOT NULL, name TEXT NOT NULL,
        amount_cents INTEGER NOT NULL, badge TEXT NOT NULL DEFAULT '',
        icon TEXT NOT NULL DEFAULT '⭐', sort_order INTEGER NOT NULL DEFAULT 0,
        active INTEGER NOT NULL DEFAULT 1, updated_at_ms INTEGER NOT NULL DEFAULT 0
      )`
    ).run();
    const pCnt = await db.prepare("SELECT COUNT(*) AS c FROM dp_billing_plans_224").first();
    if (!pCnt || Number(pCnt.c || 0) === 0) {
      const now = Date.now();
      let idx = 1;
      for (const [planId, item] of Object.entries(PRICE_MAP)) {
        const ico = DEFAULT_PLAN_ICONS_224[item.tier] || "⭐";
        await db.prepare(
          "INSERT OR IGNORE INTO dp_billing_plans_224 (plan_id, tier, duration, duration_hours, label, name, amount_cents, badge, icon, sort_order, active, updated_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)"
        ).bind(planId, item.tier, item.duration, item.durationHours, item.label || "", item.name || planId, item.amountCents, item.badge || "", ico, idx++, now).run();
      }
    }
  } catch (_) {}
  try {
    await db.prepare(
      `CREATE TABLE IF NOT EXISTS dp_topup_packs_224 (
        id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, icon TEXT NOT NULL DEFAULT '💵',
        badge TEXT NOT NULL DEFAULT '', amount_cents INTEGER NOT NULL,
        sort_order INTEGER NOT NULL DEFAULT 0, active INTEGER NOT NULL DEFAULT 1,
        updated_at_ms INTEGER NOT NULL DEFAULT 0
      )`
    ).run();
    const tCnt = await db.prepare("SELECT COUNT(*) AS c FROM dp_topup_packs_224").first();
    if (!tCnt || Number(tCnt.c || 0) === 0) {
      const now = Date.now();
      for (const row of DEFAULT_TOPUP_PACKS_224) {
        await db.prepare(
          "INSERT INTO dp_topup_packs_224 (title, icon, badge, amount_cents, sort_order, active, updated_at_ms) VALUES (?, ?, ?, ?, ?, 1, ?)"
        ).bind(row[0], row[1], row[2], row[3], row[4], now).run();
      }
    }
  } catch (_) {}
}

async function getActiveBillingPlans224(db) {
  try {
    if (db) {
      await ensureSalesSchema224(db);
      const rows = (await db.prepare(
        "SELECT plan_id, tier, duration, duration_hours, label, name, amount_cents, badge, icon FROM dp_billing_plans_224 WHERE active = 1 ORDER BY sort_order ASC, amount_cents ASC"
      ).all()).results || [];
      if (rows.length > 0) {
        return rows.map(r => ({
          planId: String(r.plan_id),
          tier: String(r.tier),
          duration: String(r.duration),
          durationHours: Number(r.duration_hours || 24),
          label: String(r.label || ""),
          name: String(r.name || r.label || r.plan_id),
          amountCents: Number(r.amount_cents || 0),
          priceUsd: `$${(Number(r.amount_cents || 0) / 100).toFixed(2)}`,
          badge: String(r.badge || ""),
          icon: String(r.icon || DEFAULT_PLAN_ICONS_224[r.tier] || "⭐")
        }));
      }
    }
  } catch (_) {}
  return Object.entries(PRICE_MAP).map(([planId, item]) => ({
    planId,
    tier: item.tier,
    duration: item.duration,
    durationHours: item.durationHours,
    label: item.label || "",
    name: item.name || planId,
    amountCents: item.amountCents,
    priceUsd: `$${(item.amountCents / 100).toFixed(2)}`,
    badge: item.badge || "",
    icon: DEFAULT_PLAN_ICONS_224[item.tier] || "⭐"
  }));
}

async function resolveBillingPlan224(db, planId, includeInactive = false) {
  if (typeof planId !== "string" || !planId) return null;
  try {
    if (db) {
      await ensureSalesSchema224(db);
      const sql = includeInactive
        ? "SELECT * FROM dp_billing_plans_224 WHERE plan_id = ? LIMIT 1"
        : "SELECT * FROM dp_billing_plans_224 WHERE plan_id = ? AND active = 1 LIMIT 1";
      const r = await db.prepare(sql).bind(planId).first();
      if (r) {
        return {
          tier: String(r.tier),
          duration: String(r.duration),
          durationHours: Number(r.duration_hours || 24),
          label: String(r.label || ""),
          name: String(r.name || r.label || planId),
          amountCents: Number(r.amount_cents || 0),
          badge: String(r.badge || ""),
          icon: String(r.icon || "⭐")
        };
      }
    }
  } catch (_) {}
  return Object.prototype.hasOwnProperty.call(PRICE_MAP, planId) ? PRICE_MAP[planId] : null;
}

async function getActiveTopupPacks224(db) {
  try {
    if (db) {
      await ensureSalesSchema224(db);
      const rows = (await db.prepare(
        "SELECT id, title, icon, badge, amount_cents FROM dp_topup_packs_224 WHERE active = 1 ORDER BY sort_order ASC, amount_cents ASC"
      ).all()).results || [];
      if (rows.length > 0) {
        return rows.map(r => ({
          id: Number(r.id),
          title: String(r.title || ""),
          icon: String(r.icon || "💵"),
          badge: String(r.badge || ""),
          amountCents: Number(r.amount_cents || 500)
        }));
      }
    }
  } catch (_) {}
  return DEFAULT_TOPUP_PACKS_224.map((r, i) => ({ id: i + 1, title: r[0], icon: r[1], badge: r[2], amountCents: r[3] }));
}

const DEFAULT_WALLET_POLICY_220 = {
  p2pTokensEnabled: true,
  p2pUsdEnabled: false,
  dailyTransferLimitUsdCents: 5000,
  dailyTransferLimitTokens: 2000,
  cashbackPct: 5,
  topupBonusPct: 10,
  topupTokensPerUsd: 10,
  topupTiersCents: [500, 1000, 2500, 5000, 10000]
};

const DEFAULT_UX_CONFIG_220 = {
  enabled: true,
  tourVersion: 1,
  welcomeTitleEs: "Domina tus turnos con DashPilotAuto",
  welcomeTitleEn: "Master your shifts with DashPilotAuto",
  steps: [
    { id: "welcome", icon: "rocket", titleEs: "Configura tu meta diaria", titleEn: "Set your daily goal", bodyEs: "Define cuánto quieres ganar hoy y deja que la burbuja calcule tu $/hr y $/mi real.", bodyEn: "Set your daily earnings target and let the bubble compute real $/hr and $/mi." },
    { id: "permissions", icon: "shield", titleEs: "Activa los 3 permisos obligatorios", titleEn: "Enable the 3 required permissions", bodyEs: "Accesibilidad, Burbuja flotante y Batería sin restricciones mantienen el radar activo.", bodyEn: "Accessibility, Floating Bubble, and Unrestricted Battery keep the radar alive." },
    { id: "filters", icon: "tune", titleEs: "Ajusta tus filtros clave", titleEn: "Tune your key filters", bodyEs: "Configura mínimo $/mi, pago mínimo y distancia máxima antes de salir a calle.", bodyEn: "Configure minimum $/mi, min payout, and max distance before going online." },
    { id: "practice", icon: "bolt", titleEs: "Prueba una oferta simulada", titleEn: "Try a simulated offer", bodyEs: "Observa el semáforo de rentabilidad y alertas de bebidas/sopas sin arriesgar tu AR.", bodyEn: "Review the profitability verdict and fragile-item alerts without risking your AR." },
    { id: "wallet", icon: "wallet", titleEs: "Wallet, DashPass y Clanes", titleEn: "Wallet, DashPass & Clans", bodyEs: "Recarga saldo, guarda pases 12h/48h, desbloquea temas exclusivos y compite en equipo.", bodyEn: "Top up credit, store 12h/48h passes, unlock themes, and compete with your clan." }
  ],
  tabBadges: {
    PERMISSIONS: "OBLIGATORIO",
    FILTERS: "ESENCIAL",
    BUBBLE: "ESENCIAL",
    PROTECTION: "RECOMENDADO",
    WALLET: "NUEVO",
    THEMES: "PRO",
    RANKED: "COMPITE"
  }
};

const DEFAULT_STORE_CATALOG_220 = [
  ["dashpass_pro", "dashpass", "DashPass PRO (Temporada)", "Desbloquea la ruta PRO de los 25 niveles de la temporada actual.", "🎟️", "POPULAR", 499, 500, 0, '{"dashpassPro":true}', 1],
  ["pass_12h_pro", "pass", "Pase Turno 12h PRO", "Guárdalo en tu bóveda y actívalo solo cuando salgas a repartir.", "⚡", "FLEX", 199, 200, 0, '{"hours":12,"tier":"pro"}', 2],
  ["pass_24h_pro", "pass", "Pase 24h PRO", "1 día completo PRO activable cuando tú decidas.", "🔥", "", 249, 250, 0, '{"hours":24,"tier":"pro"}', 3],
  ["pass_48h_pro", "pass", "Pase Fin de Semana 48h", "Ideal para viernes a domingo sin pagar días libres.", "🏁", "AHORRO", 399, 400, 0, '{"hours":48,"tier":"pro"}', 4],
  ["pack_5x12h_pro", "bundle", "Pack 5 Turnos 12h PRO", "5 pases de 12h guardados en tu bóveda (+50 DP Tokens gratis).", "📦", "-20%", 799, 800, 0, '{"passesCount":5,"hours":12,"tier":"pro","bonusTokens":50}', 5],
  ["tokens_500", "tokens", "Pack 500 DP Tokens", "Usa DP Tokens para cosméticos, pases, envíos P2P y mejoras.", "🪙", "BONUS", 499, 0, 0, '{"tokens":500}', 6],
  ["bundle_turbo", "bundle", "Bundle Turbo PRO", "48h PRO + 250 DP Tokens + Tema Solar Gold + Efecto Shimmer.", "🚀", "VIP", 899, 900, 0, '{"hours":48,"tier":"pro","bonusTokens":250,"unlockKeys":["theme_solar_gold","fx_shimmer_gold"]}', 7],
  ["theme_solar_gold", "theme", "Tema Solar Gold", "Paleta oscura premium con acentos oro metálico y HUD brillante.", "🎨", "EXCLUSIVO", 199, 180, 150, '{"themeId":"solar_gold"}', 8],
  ["theme_cyber_cobalt", "theme", "Tema Cyber Cobalt", "Azul neón de alto contraste inspirado en cabina nocturna.", "🌌", "NUEVO", 199, 180, 150, '{"themeId":"cyber_cobalt"}', 9],
  ["fx_shimmer_gold", "title_effect", "Efecto Título Shimmer Neón", "Animación fluida de brillo metálico continuo en encabezados.", "✨", "ANIMADO", 149, 120, 100, '{"titleFx":"shimmer_gold"}', 10]
];

function getWalletPolicy220(config) {
  try {
    if (config && config.wallet_policy_json) {
      const p = JSON.parse(config.wallet_policy_json);
      return { ...DEFAULT_WALLET_POLICY_220, ...p };
    }
  } catch (_) {}
  return { ...DEFAULT_WALLET_POLICY_220 };
}

function getUxConfig220(config) {
  try {
    if (config && config.onboarding_ux_json) {
      const c = JSON.parse(config.onboarding_ux_json);
      return { ...DEFAULT_UX_CONFIG_220, ...c };
    }
  } catch (_) {}
  return { ...DEFAULT_UX_CONFIG_220 };
}

function computeVipLevel220(totalSpentCents) {
  const s = Number(totalSpentCents || 0);
  if (s >= 20000) return 5;
  if (s >= 10000) return 4;
  if (s >= 5000) return 3;
  if (s >= 2000) return 2;
  if (s >= 500) return 1;
  return 0;
}

async function ensureWalletSchema220(db) {
  if (!db) return;
  const stmts = [
    `CREATE TABLE IF NOT EXISTS dp_wallet_accounts_220 (user_id INTEGER PRIMARY KEY, usd_cents INTEGER NOT NULL DEFAULT 0, promo_cents INTEGER NOT NULL DEFAULT 0, dp_tokens INTEGER NOT NULL DEFAULT 0, total_topup_cents INTEGER NOT NULL DEFAULT 0, total_spent_cents INTEGER NOT NULL DEFAULT 0, vip_level INTEGER NOT NULL DEFAULT 0, is_frozen INTEGER NOT NULL DEFAULT 0, pin_hash TEXT NOT NULL DEFAULT '', equipped_theme TEXT NOT NULL DEFAULT '', equipped_title_fx TEXT NOT NULL DEFAULT '', updated_at_ms INTEGER NOT NULL DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS dp_wallet_tx_220 (id INTEGER PRIMARY KEY AUTOINCREMENT, tx_ref TEXT UNIQUE NOT NULL, user_id INTEGER NOT NULL, counterparty_id INTEGER NOT NULL DEFAULT 0, kind TEXT NOT NULL, asset TEXT NOT NULL, amount INTEGER NOT NULL, note TEXT NOT NULL DEFAULT '', created_at_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS dp_user_passes_220 (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, pass_code TEXT NOT NULL, title TEXT NOT NULL, tier TEXT NOT NULL DEFAULT 'pro', duration_hours INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'stored', source TEXT NOT NULL DEFAULT 'store', created_at_ms INTEGER NOT NULL, activated_at_ms INTEGER NOT NULL DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS dp_store_catalog_220 (id INTEGER PRIMARY KEY AUTOINCREMENT, item_key TEXT UNIQUE NOT NULL, category TEXT NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL DEFAULT '', icon TEXT NOT NULL DEFAULT '🛍️', badge TEXT NOT NULL DEFAULT '', price_usd_cents INTEGER NOT NULL DEFAULT 0, price_tokens INTEGER NOT NULL DEFAULT 0, price_diamonds INTEGER NOT NULL DEFAULT 0, payload_json TEXT NOT NULL DEFAULT '{}', sort_order INTEGER NOT NULL DEFAULT 0, active INTEGER NOT NULL DEFAULT 1, updated_at_ms INTEGER NOT NULL DEFAULT 0)`,
    `CREATE TABLE IF NOT EXISTS dp_user_inventory_220 (user_id INTEGER NOT NULL, item_key TEXT NOT NULL, category TEXT NOT NULL DEFAULT 'cosmetic', source TEXT NOT NULL DEFAULT 'store', acquired_at_ms INTEGER NOT NULL, PRIMARY KEY (user_id, item_key))`,
    `CREATE TABLE IF NOT EXISTS dp_gift_drops_220 (id INTEGER PRIMARY KEY AUTOINCREMENT, code TEXT UNIQUE NOT NULL, creator_user_id INTEGER NOT NULL DEFAULT 0, title TEXT NOT NULL, reward_type TEXT NOT NULL, reward_value INTEGER NOT NULL, reward_tier TEXT NOT NULL DEFAULT 'pro', max_claims INTEGER NOT NULL DEFAULT 1, claimed_count INTEGER NOT NULL DEFAULT 0, message TEXT NOT NULL DEFAULT '', expires_at_ms INTEGER NOT NULL DEFAULT 0, active INTEGER NOT NULL DEFAULT 1, created_at_ms INTEGER NOT NULL)`,
    `CREATE TABLE IF NOT EXISTS dp_gift_claims_220 (drop_id INTEGER NOT NULL, user_id INTEGER NOT NULL, claimed_at_ms INTEGER NOT NULL, PRIMARY KEY (drop_id, user_id))`
  ];
  for (const s of stmts) { try { await db.prepare(s).run(); } catch (_) {} }
  try {
    const cnt = await db.prepare("SELECT COUNT(*) AS c FROM dp_store_catalog_220").first();
    if (!cnt || Number(cnt.c || 0) === 0) {
      const now = Date.now();
      for (const row of DEFAULT_STORE_CATALOG_220) {
        await db.prepare(
          "INSERT OR IGNORE INTO dp_store_catalog_220 (item_key, category, title, description, icon, badge, price_usd_cents, price_tokens, price_diamonds, payload_json, sort_order, active, updated_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)"
        ).bind(row[0], row[1], row[2], row[3], row[4], row[5], row[6], row[7], row[8], row[9], row[10], now).run();
      }
    }
  } catch (_) {}
}

async function ensureWalletAccount220(db, userId) {
  const now = Date.now();
  await db.prepare("INSERT OR IGNORE INTO dp_wallet_accounts_220 (user_id, updated_at_ms) VALUES (?, ?)").bind(userId, now).run();
  return await db.prepare("SELECT * FROM dp_wallet_accounts_220 WHERE user_id = ?").bind(userId).first();
}

async function hasDashPassPro220(db, user, seasonNumber) {
  if (user.role === "admin" || (["pro", "elite"].includes(String(user.tier || "")) && Number(user.expires_at_ms || 0) > Date.now())) {
    return true;
  }
  try {
    await ensureWalletSchema220(db);
    const inv = await db.prepare(
      "SELECT item_key FROM dp_user_inventory_220 WHERE user_id = ? AND item_key IN ('dashpass_pro', ?) LIMIT 1"
    ).bind(user.id, `dashpass_pro_s${seasonNumber}`).first();
    return Boolean(inv);
  } catch (_) {
    return false;
  }
}

async function creditWalletTopup220(env, session) {
  const meta = session?.metadata || {};
  const userId = Number(meta.userId || 0);
  const amountCents = Number(session?.amount_total || 0);
  const expected = Number(meta.expectedAmountCents || amountCents);
  const sessId = String(session?.id || "");
  if (!userId || !sessId || session?.currency !== "usd" || amountCents < 500 || amountCents > 25000 || amountCents !== expected) {
    return { status: 400, error: "Datos de recarga inválidos" };
  }
  await ensureWalletSchema220(env.DB);
  const acct = await ensureWalletAccount220(env.DB, userId);
  const txRef = `stripe_topup:${sessId}`;
  const now = Date.now();
  const ins = await env.DB.prepare(
    "INSERT OR IGNORE INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'topup', 'usd_cents', ?, ?, ?)"
  ).bind(txRef, userId, amountCents, `Recarga Stripe $${(amountCents / 100).toFixed(2)}`, now).run();
  if (ins.meta?.changes !== 1) return { status: 200, duplicate: true };

  const cfg = await getConfigMap(env);
  const pol = getWalletPolicy220(cfg);
  const promoBonus = Math.round(amountCents * Math.max(0, Math.min(50, Number(pol.topupBonusPct || 0))) / 100);
  const tokBonus = Math.round((amountCents / 100) * Math.max(0, Math.min(500, Number(pol.topupTokensPerUsd || 0))));
  const nextTopup = Number(acct.total_topup_cents || 0) + amountCents;
  const nextVip = computeVipLevel220(Number(acct.total_spent_cents || 0) + nextTopup);

  await env.DB.prepare(
    "UPDATE dp_wallet_accounts_220 SET usd_cents = usd_cents + ?, promo_cents = promo_cents + ?, dp_tokens = dp_tokens + ?, total_topup_cents = ?, vip_level = ?, updated_at_ms = ? WHERE user_id = ?"
  ).bind(amountCents, promoBonus, tokBonus, nextTopup, nextVip, now, userId).run();

  if (promoBonus > 0) {
    await env.DB.prepare(
      "INSERT OR IGNORE INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'topup_bonus', 'promo_cents', ?, 'Bono promocional por recarga', ?)"
    ).bind(`${txRef}:promo`, userId, promoBonus, now).run();
  }
  if (tokBonus > 0) {
    await env.DB.prepare(
      "INSERT OR IGNORE INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'topup_bonus', 'dp_tokens', ?, 'DP Tokens de regalo por recarga', ?)"
    ).bind(`${txRef}:tok`, userId, tokBonus, now).run();
  }
  return { status: 200, duplicate: false, amountCents, promoBonus, tokBonus };
}

async function grantStoreItemPayload220(db, user, item, seasonNumber, now) {
  let payload = {};
  try { payload = JSON.parse(item.payload_json || "{}"); } catch (_) {}
  const granted = [];
  if (item.category === "dashpass" || payload.dashpassPro) {
    await db.prepare(
      "INSERT OR REPLACE INTO dp_user_inventory_220 (user_id, item_key, category, source, acquired_at_ms) VALUES (?, ?, 'dashpass', 'store', ?)"
    ).bind(user.id, `dashpass_pro_s${seasonNumber}`, now).run();
    granted.push(`DashPass PRO Temp. ${seasonNumber}`);
  }
  if (item.category === "pass" || Number(payload.passesCount || 0) > 0 || (item.category === "bundle" && Number(payload.hours || 0) > 0)) {
    const cnt = Math.max(1, Math.min(10, Number(payload.passesCount || 1)));
    const hrs = Math.max(1, Number(payload.hours || 12));
    const tier = String(payload.tier || "pro");
    for (let i = 0; i < cnt; i++) {
      await db.prepare(
        "INSERT INTO dp_user_passes_220 (user_id, pass_code, title, tier, duration_hours, status, source, created_at_ms) VALUES (?, ?, ?, ?, ?, 'stored', 'store', ?)"
      ).bind(user.id, item.item_key, `${hrs}h ${tier.toUpperCase()}`, tier, hrs, now).run();
    }
    granted.push(`${cnt}x Pase ${hrs}h ${tier.toUpperCase()} en Bóveda`);
  }
  const addTok = Number(payload.tokens || 0) + Number(payload.bonusTokens || 0);
  if (addTok > 0) {
    await db.prepare("UPDATE dp_wallet_accounts_220 SET dp_tokens = dp_tokens + ?, updated_at_ms = ? WHERE user_id = ?").bind(addTok, now, user.id).run();
    granted.push(`+${addTok} DP Tokens`);
  }
  if (["theme", "title_effect", "cosmetic"].includes(item.category)) {
    await db.prepare(
      "INSERT OR REPLACE INTO dp_user_inventory_220 (user_id, item_key, category, source, acquired_at_ms) VALUES (?, ?, ?, 'store', ?)"
    ).bind(user.id, item.item_key, item.category, now).run();
    granted.push(item.title);
  }
  if (Array.isArray(payload.unlockKeys)) {
    for (const uk of payload.unlockKeys) {
      await db.prepare(
        "INSERT OR IGNORE INTO dp_user_inventory_220 (user_id, item_key, category, source, acquired_at_ms) VALUES (?, ?, 'cosmetic', 'bundle', ?)"
      ).bind(user.id, String(uk), now).run();
    }
  }
  return granted;
}

async function creditDirectStoreBuy220(env, session) {
  const meta = session?.metadata || {};
  const userId = Number(meta.userId || 0);
  const itemKey = String(meta.itemKey || "").trim();
  const amountCents = Number(session?.amount_total || 0);
  const expected = Number(meta.expectedAmountCents || amountCents);
  const sessId = String(session?.id || "");
  if (!userId || !itemKey || !sessId || session?.currency !== "usd" || amountCents < 50 || amountCents !== expected) {
    return { status: 400, error: "Datos de compra directa inválidos" };
  }
  await ensureWalletSchema220(env.DB);
  const user = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(userId).first();
  if (!user) return { status: 404, error: "Usuario no encontrado" };
  const item = await env.DB.prepare("SELECT * FROM dp_store_catalog_220 WHERE item_key = ?").bind(itemKey).first();
  if (!item) return { status: 404, error: "Artículo no encontrado" };
  const acct = await ensureWalletAccount220(env.DB, userId);
  const now = Date.now();
  const txRef = `stripe_store:${sessId}`;
  const ins = await env.DB.prepare(
    "INSERT OR IGNORE INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'store_stripe', 'usd_cents', ?, ?, ?)"
  ).bind(txRef, userId, -amountCents, `Compra Stripe: ${item.title}`, now).run();
  if (ins.meta?.changes !== 1) return { status: 200, duplicate: true };

  const cfg = await getConfigMap(env);
  const pol = getWalletPolicy220(cfg);
  const seasonNumber = Number(cfg.season_number || 1);
  const cashbackTokens = Math.max(0, Math.round((amountCents / 100) * Number(pol.cashbackPct || 0)));
  const nextSpent = Number(acct.total_spent_cents || 0) + amountCents;
  const nextVip = computeVipLevel220(nextSpent + Number(acct.total_topup_cents || 0));
  await env.DB.prepare(
    "UPDATE dp_wallet_accounts_220 SET total_spent_cents = ?, vip_level = ?, dp_tokens = dp_tokens + ?, updated_at_ms = ? WHERE user_id = ?"
  ).bind(nextSpent, nextVip, cashbackTokens, now, userId).run();

  const granted = await grantStoreItemPayload220(env.DB, user, item, seasonNumber, now);
  return { status: 200, duplicate: false, itemTitle: item.title, amountCents, granted };
}

const DASHPASS_LEVELS_25 = Array.from({ length: 25 }, (_, i) => {
  const lv = i + 1;
  return {
    level: lv,
    requiredPoints: lv * 200,
    freeRewardLabel: lv % 5 === 0 ? `+${lv * 10} 💎` : `+${lv * 40} XP`,
    freeXp: lv % 5 === 0 ? 0 : lv * 40,
    freeDiamonds: lv % 5 === 0 ? lv * 10 : 0,
    proRewardLabel: lv % 5 === 0 ? `+${lv >= 20 ? 12 : 6}h PRO` : `+${lv * 15} 💎`,
    proHours: lv % 5 === 0 ? (lv >= 20 ? 12 : 6) : 0,
    proDiamonds: lv % 5 === 0 ? 0 : lv * 15
  };
});

async function getActiveFlashEvent218(db) {
  try {
    const now = Date.now();
    const row = await db.prepare(
      "SELECT * FROM dp_flash_events_218 WHERE active = 1 AND starts_at_ms <= ? AND ends_at_ms > ? ORDER BY id DESC LIMIT 1"
    ).bind(now, now).first();
    if (!row) return null;
    return {
      id: Number(row.id),
      title: String(row.title || "Evento Flash"),
      badge: String(row.badge || "FLASH"),
      discountPercent: Number(row.discount_percent || 0),
      xpMultiplier: Number(row.xp_multiplier || 1.0),
      diamondsBonus: Number(row.diamonds_bonus || 0),
      startsAtMs: Number(row.starts_at_ms || 0),
      endsAtMs: Number(row.ends_at_ms || 0)
    };
  } catch (_) {
    return null;
  }
}

async function computeClanDuelScore218(db, duelId, clanId) {
  const rows = (await db.prepare(
    `SELECT u.total_earnings, u.accepted_orders, COALESCE(b.base_earnings, u.total_earnings) AS be, COALESCE(b.base_orders, u.accepted_orders) AS bo
     FROM dp_clan_members m
     INNER JOIN users u ON u.id = m.user_id
     LEFT JOIN dp_clan_duel_baselines b ON b.duel_id = ? AND b.user_id = u.id AND b.clan_id = m.clan_id
     WHERE m.clan_id = ? AND u.is_blocked = 0`
  ).bind(duelId, clanId).all()).results || [];
  let earn = 0, ord = 0;
  for (const r of rows) {
    earn += Math.max(0, Number(r.total_earnings || 0) - Number(r.be || 0));
    ord += Math.max(0, Number(r.accepted_orders || 0) - Number(r.bo || 0));
  }
  return { score: Number(earn.toFixed(2)), orders: ord };
}

async function formatDuel218(db, du) {
  if (!du) return null;
  const ca = await db.prepare("SELECT id, name, tag FROM dp_clans WHERE id = ?").bind(du.clan_a_id).first();
  const cb = await db.prepare("SELECT id, name, tag FROM dp_clans WHERE id = ?").bind(du.clan_b_id).first();
  if (!ca || !cb) return null;
  const sa = await computeClanDuelScore218(db, du.id, ca.id);
  const sb = await computeClanDuelScore218(db, du.id, cb.id);
  return {
    id: Number(du.id),
    weekKey: String(du.week_key || ""),
    startsAtMs: Number(du.starts_at_ms || 0),
    endsAtMs: Number(du.ends_at_ms || 0),
    status: String(du.status || "active"),
    rewardDiamonds: Number(du.reward_diamonds || 75),
    rewardHours: Number(du.reward_hours || 6),
    clanA: { id: Number(ca.id), name: String(ca.name), tag: String(ca.tag), score: sa.score, orders: sa.orders },
    clanB: { id: Number(cb.id), name: String(cb.name), tag: String(cb.tag), score: sb.score, orders: sb.orders }
  };
}

async function snapshotClanDuelBaselines218(db, duelId, clanId) {
  const members = (await db.prepare(
    "SELECT u.id, u.total_earnings, u.accepted_orders, u.xp_points FROM dp_clan_members m INNER JOIN users u ON u.id = m.user_id WHERE m.clan_id = ? AND u.is_blocked = 0"
  ).bind(clanId).all()).results || [];
  for (const m of members) {
    await db.prepare(
      "INSERT OR IGNORE INTO dp_clan_duel_baselines (duel_id, clan_id, user_id, base_earnings, base_orders, base_xp) VALUES (?, ?, ?, ?, ?, ?)"
    ).bind(duelId, clanId, m.id, Number(m.total_earnings || 0), Number(m.accepted_orders || 0), Number(m.xp_points || 0)).run();
  }
}

async function ensureSecuritySchema(db) {
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_clans (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL,
      tag TEXT NOT NULL UNIQUE,
      description TEXT DEFAULT '',
      invite_code TEXT NOT NULL UNIQUE,
      leader_user_id INTEGER NOT NULL,
      max_members INTEGER NOT NULL DEFAULT 15,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_clan_members (
      clan_id INTEGER NOT NULL,
      user_id INTEGER NOT NULL UNIQUE,
      role TEXT NOT NULL DEFAULT 'member',
      joined_at_ms INTEGER NOT NULL,
      PRIMARY KEY (clan_id, user_id)
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_clan_cooldowns (
      user_id INTEGER PRIMARY KEY,
      cooldown_until_ms INTEGER NOT NULL,
      updated_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_blitz_challenges (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      title TEXT NOT NULL,
      description TEXT DEFAULT '',
      scope TEXT NOT NULL DEFAULT 'individual',
      metric TEXT NOT NULL DEFAULT 'orders',
      target_value REAL NOT NULL,
      reward_xp INTEGER DEFAULT 0,
      reward_diamonds INTEGER DEFAULT 0,
      reward_hours INTEGER DEFAULT 0,
      starts_at_ms INTEGER NOT NULL,
      ends_at_ms INTEGER NOT NULL,
      active INTEGER NOT NULL DEFAULT 1,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_blitz_progress (
      challenge_id INTEGER NOT NULL,
      user_id INTEGER NOT NULL,
      clan_id INTEGER NOT NULL DEFAULT 0,
      baseline_orders INTEGER NOT NULL DEFAULT 0,
      baseline_earnings REAL NOT NULL DEFAULT 0,
      baseline_xp INTEGER NOT NULL DEFAULT 0,
      joined_at_ms INTEGER NOT NULL,
      PRIMARY KEY (challenge_id, user_id)
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_blitz_claims (
      challenge_id INTEGER NOT NULL,
      user_id INTEGER NOT NULL,
      claimed_at_ms INTEGER NOT NULL,
      PRIMARY KEY (challenge_id, user_id)
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_clan_payouts (
      reward_tag TEXT NOT NULL,
      clan_id INTEGER NOT NULL,
      rank_pos INTEGER NOT NULL,
      member_count INTEGER NOT NULL,
      hours_each INTEGER NOT NULL,
      diamonds_each INTEGER NOT NULL,
      rewarded_at_ms INTEGER NOT NULL,
      PRIMARY KEY (reward_tag, clan_id)
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_clan_messages (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      clan_id INTEGER NOT NULL,
      user_id INTEGER NOT NULL,
      username TEXT NOT NULL DEFAULT '',
      role TEXT NOT NULL DEFAULT 'member',
      message TEXT NOT NULL,
      is_pinned INTEGER NOT NULL DEFAULT 0,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_clan_duels (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      week_key TEXT NOT NULL,
      clan_a_id INTEGER NOT NULL,
      clan_b_id INTEGER NOT NULL,
      starts_at_ms INTEGER NOT NULL,
      ends_at_ms INTEGER NOT NULL,
      status TEXT NOT NULL DEFAULT 'active',
      winner_clan_id INTEGER NOT NULL DEFAULT 0,
      reward_diamonds INTEGER NOT NULL DEFAULT 75,
      reward_hours INTEGER NOT NULL DEFAULT 6,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_clan_duel_baselines (
      duel_id INTEGER NOT NULL,
      clan_id INTEGER NOT NULL,
      user_id INTEGER NOT NULL,
      base_earnings REAL NOT NULL DEFAULT 0,
      base_orders INTEGER NOT NULL DEFAULT 0,
      base_xp INTEGER NOT NULL DEFAULT 0,
      PRIMARY KEY (duel_id, user_id)
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_dashpass_claims (
      user_id INTEGER NOT NULL,
      season_number INTEGER NOT NULL,
      level INTEGER NOT NULL,
      track TEXT NOT NULL,
      claimed_at_ms INTEGER NOT NULL,
      PRIMARY KEY (user_id, season_number, level, track)
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_stripe_customers_218 (
      user_id INTEGER PRIMARY KEY,
      email TEXT NOT NULL DEFAULT '',
      stripe_customer_id TEXT NOT NULL DEFAULT '',
      subscription_id TEXT NOT NULL DEFAULT '',
      plan_id TEXT NOT NULL DEFAULT '',
      status TEXT NOT NULL DEFAULT 'active',
      updated_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_abandoned_checkouts_218 (
      session_id TEXT PRIMARY KEY,
      email TEXT NOT NULL DEFAULT '',
      device_id TEXT NOT NULL DEFAULT '',
      plan_id TEXT NOT NULL DEFAULT '',
      amount_cents INTEGER NOT NULL DEFAULT 0,
      expired_at_ms INTEGER NOT NULL,
      recovered_at_ms INTEGER NOT NULL DEFAULT 0
    )`).run();
  } catch (_) {}
  try { await ensureWalletSchema220(db); } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_flash_events_218 (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      title TEXT NOT NULL,
      badge TEXT NOT NULL DEFAULT 'FLASH',
      discount_percent INTEGER NOT NULL DEFAULT 0,
      xp_multiplier REAL NOT NULL DEFAULT 1.0,
      diamonds_bonus INTEGER NOT NULL DEFAULT 0,
      starts_at_ms INTEGER NOT NULL,
      ends_at_ms INTEGER NOT NULL,
      active INTEGER NOT NULL DEFAULT 1,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS security_alerts (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id TEXT,
      device_id TEXT,
      alert_type TEXT,
      severity TEXT DEFAULT 'HIGH',
      details TEXT,
      resolved INTEGER DEFAULT 0,
      created_at INTEGER
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS ocr_miss_telemetry (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      app_pkg TEXT NOT NULL,
      app_version TEXT NOT NULL,
      android_sdk INTEGER DEFAULT 0,
      screen_type TEXT NOT NULL,
      reason TEXT NOT NULL,
      token_count INTEGER DEFAULT 0,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS dp_churn_offers (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id INTEGER NOT NULL,
      trigger_type TEXT NOT NULL,
      coupon_code TEXT NOT NULL UNIQUE,
      reward_type TEXT NOT NULL,
      reward_value REAL NOT NULL,
      time_unit TEXT DEFAULT 'hours',
      reward_tier TEXT DEFAULT 'pro',
      expires_at_ms INTEGER NOT NULL,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN last_seen_ms INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN session_started_ms INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN session_duration_ms INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN daily_online_ms INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN daily_online_day TEXT DEFAULT ''").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN app_version TEXT DEFAULT ''").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN device_model TEXT DEFAULT ''").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN autoclick_accept INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN autoclick_reject INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN autoclick_nav INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN autoclick_msg INTEGER DEFAULT 0").run(); } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS user_settings_backups (
      email TEXT PRIMARY KEY,
      payload TEXT NOT NULL,
      updated_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS admin_audit_logs (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      action_type TEXT NOT NULL,
      target TEXT DEFAULT '',
      details TEXT DEFAULT '',
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try { await db.prepare("ALTER TABLE announcements ADD COLUMN style TEXT DEFAULT 'info'").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE announcements ADD COLUMN expires_at_ms INTEGER DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE announcements ADD COLUMN starts_at_ms INTEGER DEFAULT 0").run(); } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS roulette_prizes (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      title TEXT NOT NULL,
      emoji TEXT DEFAULT '🎁',
      bonus_xp INTEGER DEFAULT 100,
      boost_minutes INTEGER DEFAULT 0,
      sort_order INTEGER DEFAULT 0
    )`).run();
    const pc = await db.prepare("SELECT COUNT(*) AS c FROM roulette_prizes").first();
    if (!pc || Number(pc.c || 0) === 0) {
      const defaults = [
        ["Bono Rápido +100 XP", "⚡", 100, 0, 1],
        ["Impulso XP x2 (20m)", "🔥", 50, 20, 2],
        ["Cofre Dorado +250 XP", "🏆", 250, 0, 3],
        ["Descanso Café", "☕", 75, 10, 4]
      ];
      for (const d of defaults) {
        await db.prepare("INSERT INTO roulette_prizes (title, emoji, bonus_xp, boost_minutes, sort_order) VALUES (?,?,?,?,?)")
          .bind(d[0], d[1], d[2], d[3], d[4]).run();
      }
    }
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS seasons (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      name TEXT NOT NULL,
      status TEXT DEFAULT 'active',
      start_date TEXT DEFAULT '',
      end_date TEXT DEFAULT '',
      prize1_hours INTEGER DEFAULT 72,
      prize2_hours INTEGER DEFAULT 48,
      prize3_hours INTEGER DEFAULT 24,
      prize1_diamonds INTEGER DEFAULT 300,
      prize2_diamonds INTEGER DEFAULT 200,
      prize3_diamonds INTEGER DEFAULT 100,
      winners_json TEXT DEFAULT '[]',
      created_at_ms INTEGER DEFAULT 0,
      closed_at_ms INTEGER DEFAULT 0
    )`).run();
    const sc = await db.prepare("SELECT COUNT(*) AS c FROM seasons").first();
    if (!sc || Number(sc.c || 0) === 0) {
      const today = new Date().toISOString().slice(0, 10);
      await db.prepare(
        "INSERT INTO seasons (name, status, start_date, end_date, prize1_hours, prize2_hours, prize3_hours, prize1_diamonds, prize2_diamonds, prize3_diamonds, winners_json, created_at_ms) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)"
      ).bind("Temporada 1", "active", today, "", 72, 48, 24, 300, 200, 100, "[]", Date.now()).run();
    }
  } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS app_features (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      tab_key TEXT NOT NULL,
      feature_key TEXT NOT NULL,
      title TEXT NOT NULL,
      description TEXT DEFAULT '',
      enabled INTEGER DEFAULT 1,
      min_tier TEXT DEFAULT 'free',
      badge TEXT DEFAULT '',
      config_json TEXT DEFAULT '{}',
      sort_order INTEGER DEFAULT 0,
      updated_at_ms INTEGER DEFAULT 0
    )`).run();
    const cnt = await db.prepare("SELECT COUNT(*) AS c FROM app_features").first();
    if (!cnt || Number(cnt.c || 0) === 0) {
      const now = Date.now();
      const seeds = [
        ["FILTERS", "smart_stack_filter", "Filtro Inteligente de Stacks", "Evalúa pago mínimo por parada y millas en pedidos combinados.", 1, "pro", "PRO", "{}", 1],
        ["BUBBLE", "micro_hud_pill", "Micro-HUD Píldora", "Indicador compacto flotante con $/mi y estado del motor.", 1, "pro", "NUEVO", "{}", 1],
        ["VOICE", "auto_mute_calls", "Auto-Silencio en Llamadas", "Silencia la narración automáticamente cuando entra una llamada.", 1, "free", "ACTIVO", "{}", 1],
        ["ROUTES", "gate_code_vault", "Bóveda de Portones", "Detecta y copia códigos de acceso en un toque desde la burbuja.", 1, "pro", "PRO", "{}", 1],
        ["HISTORY", "manual_expenses", "Gastos y Desgaste IRS", "Registro manual de gasolina, extras y cálculo neto por hora.", 1, "free", "ACTIVO", "{}", 1]
      ];
      for (const s of seeds) {
        await db.prepare("INSERT INTO app_features (tab_key, feature_key, title, description, enabled, min_tier, badge, config_json, sort_order, updated_at_ms) VALUES (?,?,?,?,?,?,?,?,?,?)")
          .bind(s[0], s[1], s[2], s[3], s[4], s[5], s[6], s[7], s[8], now).run();
      }
    }
  } catch (_) {}
  try { await db.prepare("ALTER TABLE users ADD COLUMN ban_reason TEXT DEFAULT ''").run(); } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS user_notes (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      user_id INTEGER NOT NULL,
      note TEXT NOT NULL,
      created_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
  try { await db.prepare("ALTER TABLE coupons ADD COLUMN reward_type TEXT DEFAULT 'percent'").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE coupons ADD COLUMN reward_value REAL DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE coupons ADD COLUMN time_unit TEXT DEFAULT 'hours'").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE coupons ADD COLUMN reward_tier TEXT DEFAULT 'pro'").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE roulette_prizes ADD COLUMN reward_type TEXT DEFAULT 'xp'").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE roulette_prizes ADD COLUMN reward_value REAL DEFAULT 0").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE roulette_prizes ADD COLUMN time_unit TEXT DEFAULT 'minutes'").run(); } catch (_) {}
  try { await db.prepare("ALTER TABLE roulette_prizes ADD COLUMN coupon_code TEXT DEFAULT ''").run(); } catch (_) {}
  try {
    await db.prepare(`CREATE TABLE IF NOT EXISTS support_tickets (
      id INTEGER PRIMARY KEY AUTOINCREMENT,
      username TEXT DEFAULT '',
      email TEXT NOT NULL,
      device_id TEXT DEFAULT '',
      app_version TEXT DEFAULT '',
      subject TEXT NOT NULL,
      message TEXT NOT NULL,
      status TEXT DEFAULT 'open',
      admin_reply TEXT DEFAULT '',
      created_at_ms INTEGER NOT NULL,
      updated_at_ms INTEGER NOT NULL
    )`).run();
  } catch (_) {}
}

async function ensureAccountPro(db) {
  await db.prepare("CREATE TABLE IF NOT EXISTS dp_account_activity (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, event TEXT NOT NULL, created_at_ms INTEGER NOT NULL)").run();
  await db.prepare("CREATE INDEX IF NOT EXISTS dp_account_activity_user ON dp_account_activity(user_id,id)").run();
  await db.prepare("CREATE TABLE IF NOT EXISTS dp_admin_activity (id INTEGER PRIMARY KEY AUTOINCREMENT, actor TEXT NOT NULL, route TEXT NOT NULL, status INTEGER NOT NULL, created_at_ms INTEGER NOT NULL)").run();
}
async function ensureTotp(db) {
  await db.prepare("CREATE TABLE IF NOT EXISTS dp_totp(user_id INTEGER PRIMARY KEY, sealed TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 0, pending_until INTEGER NOT NULL, last_step INTEGER NOT NULL DEFAULT -1, recovery_hash TEXT NOT NULL DEFAULT '', attempt_window INTEGER NOT NULL DEFAULT 0, attempts INTEGER NOT NULL DEFAULT 0)").run();
}
const hexBytes = a=>Array.from(a,b=>b.toString(16).padStart(2,"0")).join("");
function base32Bytes(bytes) {
  const alphabet="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"; let bits=0,v=0,out="";
  for(const b of bytes){v=(v<<8)|b;bits+=8;while(bits>=5){out+=alphabet[(v>>>(bits-5))&31];bits-=5;}}
  if(bits)out+=alphabet[(v<<(5-bits))&31];return out;
}
async function totpCode(secret,step) {
  const buf=new ArrayBuffer(8);new DataView(buf).setBigUint64(0,BigInt(step));
  const key=await crypto.subtle.importKey("raw",secret,{name:"HMAC",hash:"SHA-1"},false,["sign"]);
  const mac=new Uint8Array(await crypto.subtle.sign("HMAC",key,buf));
  const o=mac[mac.length-1]&15;
  return String(((mac[o]&127)*16777216+mac[o+1]*65536+mac[o+2]*256+mac[o+3])%1000000).padStart(6,"0");
}
async function vaultKey(env) {
  const key=String(env.ACCOUNT_TOTP_KEY||"");
  if(!/^[a-fA-F0-9]{64}$/.test(key)) throw Error("TOTP key unavailable");
  return crypto.subtle.importKey("raw",Uint8Array.from(key.match(/../g),x=>parseInt(x,16)),{name:"AES-GCM"},false,["encrypt","decrypt"]);
}
async function sealTotp(env,id,secret) {
  const iv=crypto.getRandomValues(new Uint8Array(12)), key=await vaultKey(env);
  const enc=new Uint8Array(await crypto.subtle.encrypt({name:"AES-GCM",iv,additionalData:new TextEncoder().encode(String(id))},key,secret));
  return btoa(String.fromCharCode(...iv,...enc));
}
async function openTotp(env,id,sealed) {
  const raw=Uint8Array.from(atob(sealed),x=>x.charCodeAt(0)), key=await vaultKey(env);
  return new Uint8Array(await crypto.subtle.decrypt({name:"AES-GCM",iv:raw.slice(0,12),additionalData:new TextEncoder().encode(String(id))},key,raw.slice(12)));
}
async function totpHash(code) {return hexBytes(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(code))));}
async function reserveTotpAttempt(db,id,now) {
  const r=await db.prepare("UPDATE dp_totp SET attempts=CASE WHEN attempt_window<=? THEN 1 ELSE attempts+1 END, attempt_window=CASE WHEN attempt_window<=? THEN ? ELSE attempt_window END WHERE user_id=? AND (attempt_window<=? OR attempts<5)").bind(now-300000,now-300000,now,id,now-300000).run();
  return r.meta?.changes===1;
}
async function checkTotp(env,row,id,code,allowRecovery=false,requiredActive=1) {
  if(!await reserveTotpAttempt(env.DB,id,Date.now())) return {ok:false};
  const clean=String(code||"").trim().replace(/-/g,"").toUpperCase();
  if(allowRecovery && /^[A-F0-9]{32}$/.test(clean) && row.recovery_hash && await totpHash(clean)===row.recovery_hash) {
    // Consuming the single-use recovery code disables 2FA. Password and code
    // have both been checked; user must activate it again.
    const r=await env.DB.prepare("DELETE FROM dp_totp WHERE user_id=? AND active=1 AND recovery_hash=?").bind(id,row.recovery_hash).run();
    return {ok:r.meta?.changes===1,recovery:true};
  }
  if(!/^\d{6}$/.test(clean)) return {ok:false};
  const secret=await openTotp(env,id,row.sealed), current=Math.floor(Date.now()/30000);
  for(const step of [current,current-1,current+1]){
    if(step>Number(row.last_step) && await totpCode(secret,step)===clean){
      const r=await env.DB.prepare("UPDATE dp_totp SET last_step=?,attempts=0 WHERE user_id=? AND active=? AND sealed=? AND last_step<?").bind(step,id,requiredActive,row.sealed,step).run();
      return {ok:r.meta?.changes===1};
    }
  }
  return {ok:false};
}
export {base32Bytes,totpCode};
async function accountEvent(env, id, event) {
  try {
    await ensureAccountPro(env.DB);
    await env.DB.prepare("INSERT INTO dp_account_activity(user_id,event,created_at_ms) VALUES(?,?,?)").bind(id,event,Date.now()).run();
  } catch (_) {}
}
function adminRole(request, env) {
  if (isAdmin(request,env)) return "owner";
  const key = String(request.headers.get("x-admin-key") || "").trim();
  if (!key || key.length < 24) return "";
  for (const [role,secret] of [["support",env.ADMIN_SUPPORT_KEY],["finance",env.ADMIN_FINANCE_KEY],["operations",env.ADMIN_OPERATIONS_KEY]]) {
    if (secret && key === String(secret).trim()) return role;
  }
  return "";
}
const STAFF_ROUTES = {
  support: { GET: ["/admin/tickets"], POST:["/admin/reply-ticket"] },
  finance: { GET: ["/admin/finance-summary","/admin/commercial-213"], POST:[] },
  operations: { GET: ["/admin/health-pro","/admin/features","/admin/alerts","/admin/ocr-telemetry","/admin/community-212"], POST:["/admin/resolve-alert","/admin/community-212","/admin/commercial-maintenance-213"] }
};
function adminRoleAllowed(role, method, route) {
  return role === "owner" || !!STAFF_ROUTES[role]?.[method]?.includes(route);
}
const _opsAlertCooldown = new Map();
function maskEmailForAlert(email) {
  const s = String(email || "").trim().toLowerCase();
  const at = s.indexOf("@");
  if (at <= 0) return "";
  return `${s.slice(0, 2)}***@${s.slice(at + 1)}`;
}
function shouldSendAlert(key, cooldownMs) {
  if (!cooldownMs) return true;
  const now = Date.now();
  const prev = _opsAlertCooldown.get(key) || 0;
  if (now - prev < cooldownMs) return false;
  if (_opsAlertCooldown.size > 200) _opsAlertCooldown.clear();
  _opsAlertCooldown.set(key, now);
  return true;
}
async function dispatchOpsAlert(env, title, lines = []) {
  const tgToken = String(env?.TELEGRAM_BOT_TOKEN || "").trim();
  const tgChat = String(env?.TELEGRAM_CHAT_ID || "").trim();
  const discordUrl = String(env?.DISCORD_WEBHOOK_URL || "").trim();
  const result = { telegram: "not_configured", discord: "not_configured" };
  const text = [`[DashPilotAuto] ${String(title || "Alerta").slice(0, 140)}`, ...lines.map(l => String(l).slice(0, 260))].join("\n").slice(0, 1800);
  const tasks = [];
  if (tgToken && tgChat) {
    tasks.push(
      fetch(`https://api.telegram.org/bot${tgToken}/sendMessage`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ chat_id: tgChat, text, disable_web_page_preview: true })
      })
        .then(r => { result.telegram = r.ok ? "ok" : `http_${r.status}`; })
        .catch(() => { result.telegram = "network_error"; })
    );
  }
  if (discordUrl.startsWith("https://discord.com/api/webhooks/") || discordUrl.startsWith("https://discordapp.com/api/webhooks/")) {
    tasks.push(
      fetch(discordUrl, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ content: text })
      })
        .then(r => { result.discord = r.ok ? "ok" : `http_${r.status}`; })
        .catch(() => { result.discord = "network_error"; })
    );
  } else if (discordUrl) {
    result.discord = "invalid_url";
  }
  if (tasks.length) await Promise.allSettled(tasks);
  return result;
}
function sendOpsAlert(env, ctx, key, title, lines = [], cooldownMs = 60000) {
  const hasTg = Boolean(String(env?.TELEGRAM_BOT_TOKEN || "").trim() && String(env?.TELEGRAM_CHAT_ID || "").trim());
  const hasDc = Boolean(String(env?.DISCORD_WEBHOOK_URL || "").trim());
  if (!hasTg && !hasDc) return;
  if (!shouldSendAlert(String(key || title), cooldownMs)) return;
  const task = dispatchOpsAlert(env, title, lines).catch(() => {});
  if (ctx && typeof ctx.waitUntil === "function") ctx.waitUntil(task);
}

export default {
  async fetch(request, env, ctx) {
    const started214 = Date.now();
    const u = new URL(request.url);
    try {
      const protectedPaths215r2=["/community/moderation-215","/user/moderation-215","/community/pulse-215r2"];
      const paths216=["/user/journal-sync-216","/community/filters-216","/community/challenge-216","/user/fleet-216","/user/entitlements-216"];
      protectedPaths215r2.push(...paths216);
      const marker216=paths216.some(p=>u.pathname===p||u.pathname.startsWith(p+"/"))?"216-protected":"215r2-protected";
      if(protectedPaths215r2.some(p=>u.pathname===p||u.pathname.startsWith(p+"/"))){
        if(!sessionHeader(request))return new Response(JSON.stringify({error:"Sesión requerida"}),{status:401,headers:{"Content-Type":"application/json","Cache-Control":"no-store","X-DP-Route":marker216,"Vary":"Authorization"}});
        if(!protectedPaths215r2.includes(u.pathname))return new Response(JSON.stringify({error:"Ruta no encontrada"}),{status:404,headers:{"Content-Type":"application/json","Cache-Control":"no-store","X-DP-Route":marker216}});
        const r=await safetyRoute214(request,env,{sessionUser,adminRole,reserveAuthAttempt,licenseFromAccount});
        observe214(request,r.status,started214,env,ctx);
        const hdr=new Headers(r.headers);hdr.set("X-DP-Route",marker216);hdr.set("Cache-Control","no-store");hdr.set("Vary","Authorization");
        return new Response(r.body,{status:r.status,headers:hdr});
      }
      const response = await handleRequest(request, env, ctx);
      observe214(request,response.status,started214,env,ctx);
      if (u.pathname.startsWith("/admin/") && request.method === "POST") {
        const actor = adminRole(request,env);
        if (actor) {
          try {
            await ensureAccountPro(env.DB);
            await env.DB.prepare("INSERT INTO dp_admin_activity(actor,route,status,created_at_ms) VALUES(?,?,?,?)").bind(actor,u.pathname,response.status,Date.now()).run();
          } catch (_) {}
        }
      }
      return response;
    } catch (err) {
      observe214(request,503,started214,env,ctx);
      sendOpsAlert(env, ctx, `err503:${u.pathname}`, "Error 503 en Worker", [
        `Ruta: ${request.method} ${u.pathname}`,
        `Tipo: ${String(err?.name || "Error")}`
      ], 60000);
      return new Response(JSON.stringify({error:"Servicio temporalmente no disponible."}), {status:503,headers:{"Content-Type":"application/json","Cache-Control":"no-store"}});
    }
  },
  async scheduled(controller,env,ctx) {
    const work=maintenance213(env.DB,"scheduled").catch(error=>{
      sendOpsAlert(env,ctx,"commercial-maintenance-213","Error mantenimiento comercial",["Tipo: "+String(error?.name||"Error")],3600000);
      throw error;
    });
    if(ctx&&typeof ctx.waitUntil==="function")ctx.waitUntil(work);else await work;
  }
};
async function verifyStripeWebhook(request, env) {
  const secret = String(env.STRIPE_WEBHOOK_SECRET || "");
  if (!secret.startsWith("whsec_") || secret.length < 16) return { status: 503 };
  const header = request.headers.get("Stripe-Signature") || "";
  if (!header || header.length > 4096) return { status: 400 };
  const parts = header.split(",").map(s => s.trim());
  const times = parts.filter(s => s.startsWith("t=")).map(s => s.slice(2));
  if (times.length !== 1 || !/^\d{1,12}$/.test(times[0])) return { status: 400 };
  const t = Number(times[0]);
  if (Math.abs(Math.floor(Date.now()/1000)-t) > 300) return { status: 400 };
  const sigs = parts.filter(s => /^v1=[a-f0-9]{64}$/i.test(s)).map(s => s.slice(3));
  if (!sigs.length || sigs.length > 16) return { status: 400 };
  const raw = new Uint8Array(await request.arrayBuffer());
  if (!raw.length || raw.length > 2*1024*1024) return { status: 400 };
  const prefix = new TextEncoder().encode(times[0]+".");
  const payload = new Uint8Array(prefix.length+raw.length);
  payload.set(prefix); payload.set(raw,prefix.length);
  const key = await crypto.subtle.importKey("raw",new TextEncoder().encode(secret),{name:"HMAC",hash:"SHA-256"},false,["verify"]);
  for (const sig of sigs) {
    const bytes = Uint8Array.from(sig.match(/../g),x=>parseInt(x,16));
    if (await crypto.subtle.verify("HMAC",key,bytes,payload)) {
      try { return { status: 200, event: JSON.parse(new TextDecoder().decode(raw)) }; }
      catch (_) { return { status: 400 }; }
    }
  }
  return { status: 400 };
}

async function fulfillStripePayment(env, s) {
  const meta = s?.metadata || {};
  const item = Object.prototype.hasOwnProperty.call(PRICE_MAP,meta.planId) ? PRICE_MAP[meta.planId] : null;
  const session = String(s?.id || "");
  const device = String(meta.deviceId || "").trim();
  const email = String(meta.email || "").trim().toLowerCase();
  const amount = s?.amount_total;
  if (!item || !/^cs_[A-Za-z0-9_]{3,200}$/.test(session) || !device || device.length>256 ||
      email.length>320 || !["payment","subscription"].includes(s.mode) || s.currency!=="usd" ||
      !Number.isSafeInteger(amount) || amount<50 || amount>item.amountCents ||
      (meta.expectedAmountCents != null && String(amount)!==String(meta.expectedAmountCents))) return {status:400,error:"Datos de pago inválidos"};
  if (!env.DB || !env.LICENSES_KV) return {status:503,error:"Almacenamiento no disponible"};
  await env.DB.prepare(`CREATE TABLE IF NOT EXISTS dp_stripe_grants (
    session_id TEXT PRIMARY KEY, claim TEXT NOT NULL, user_id INTEGER, device_id TEXT NOT NULL,
    tier TEXT NOT NULL, expires_at_ms INTEGER NOT NULL, applied_at_ms INTEGER NOT NULL, kv_synced INTEGER NOT NULL DEFAULT 0
  )`).run();
  let grant = await env.DB.prepare("SELECT * FROM dp_stripe_grants WHERE session_id=?").bind(session).first();
  if (!grant) {
    const old = await env.DB.prepare("SELECT id FROM payments WHERE stripe_session_id=?").bind(session).first();
    if (old) return {status:200,duplicate:true};
    const byEmail = email ? await env.DB.prepare("SELECT id,email,device_id FROM users WHERE LOWER(email)=?").bind(email).first() : null;
    const byDevice = !byEmail ? ((await env.DB.prepare("SELECT id,email,device_id FROM users WHERE device_id=? LIMIT 2").bind(device).all()).results || []) : [];
    if (!byEmail && byDevice.length > 1) return {status:409,error:"Pago necesita revisión de identidad"};
    const user = byEmail || byDevice[0] || null;
    const prev = await env.LICENSES_KV.get(`dev:${device}`,{type:"json"}) || {};
    const previousGuest = Number(prev.expiresAtMs || 0);
    const now=Date.now(), claim=crypto.randomUUID(), duration=item.durationHours*3600000;
    const guestBase = !user && Number.isSafeInteger(previousGuest) && previousGuest>0 ? previousGuest : 0;
    // All D1 writes commit together. The unique session and per-attempt claim prevent double extension.
    await env.DB.batch([
      env.DB.prepare(`INSERT OR IGNORE INTO dp_stripe_grants
        (session_id,claim,user_id,device_id,tier,expires_at_ms,applied_at_ms)
        SELECT ?,?,?,?,?,MAX(?, ?,
          COALESCE((SELECT expires_at_ms FROM users WHERE id=?),0),
          CASE WHEN ? IS NULL THEN COALESCE((SELECT MAX(expires_at_ms) FROM dp_stripe_grants WHERE device_id=? AND user_id IS NULL),0) ELSE 0 END
        )+?,?
        WHERE NOT EXISTS(SELECT 1 FROM payments WHERE stripe_session_id=?)
          AND (? IS NULL OR EXISTS(SELECT 1 FROM users WHERE id=?))`)
        .bind(session,claim,user?.id??null,device,item.tier,now,guestBase,user?.id??null,user?.id??null,device,duration,now,session,user?.id??null,user?.id??null),
      env.DB.prepare(`INSERT INTO payments(user_email,device_id,plan_id,tier,amount_cents,duration_hours,stripe_session_id,created_at_ms)
        SELECT ?,?,?,?,?,?,?,? FROM dp_stripe_grants WHERE session_id=? AND claim=?`)
        .bind(user?.email||email,device,meta.planId,item.tier,amount,item.durationHours,session,now,session,claim),
      env.DB.prepare(`UPDATE users SET tier=?,expires_at_ms=(SELECT expires_at_ms FROM dp_stripe_grants WHERE session_id=?),trial_used=1
        WHERE id=(SELECT user_id FROM dp_stripe_grants WHERE session_id=? AND claim=?)`)
        .bind(item.tier,session,session,claim)
    ]);
    grant = await env.DB.prepare("SELECT * FROM dp_stripe_grants WHERE session_id=?").bind(session).first();
    if (!grant) {
      if (await env.DB.prepare("SELECT id FROM payments WHERE stripe_session_id=?").bind(session).first()) return {status:200,duplicate:true};
      return {status:503,error:"Pago pendiente de conciliación"};
    }
  }
  if (grant.kv_synced) return {status:200,duplicate:true};
  // Retry repairs KV from current D1 state without applying payment duration again.
  if (grant.user_id != null) {
    const user=await env.DB.prepare("SELECT device_id,tier,expires_at_ms,trial_used,is_blocked,blocked_until_ms FROM users WHERE id=?").bind(grant.user_id).first();
    if (!user) return {status:409,error:"Cuenta necesita revisión"};
    const targetDev = String(grant.device_id || user.device_id || "").trim();
    if (targetDev) {
      if (!user.device_id) {
        await env.DB.prepare("UPDATE users SET device_id=? WHERE id=?").bind(targetDev, grant.user_id).run();
      }
      const until=Number(user.blocked_until_ms||0), blocked=!!user.is_blocked || until>Date.now();
      const kvPayload = JSON.stringify({
        tier:blocked?"none":user.tier, expiresAtMs:blocked?0:Number(user.expires_at_ms||0),
        trialUsed:!!user.trial_used,isTrial:false,blocked,blockedUntilMs:until
      });
      await env.LICENSES_KV.put(`dev:${targetDev}`, kvPayload);
      if (user.device_id && user.device_id !== targetDev) {
        await env.LICENSES_KV.put(`dev:${user.device_id}`, kvPayload);
      }
    }
  } else {
    // A guest may have registered since checkout; do not overwrite a linked account on retry.
    const linked=await env.DB.prepare("SELECT id FROM users WHERE device_id=? LIMIT 1").bind(grant.device_id).first();
    if (linked) return {status:409,error:"Pago de invitado necesita conciliación"};
    const latest=await env.DB.prepare("SELECT tier,expires_at_ms FROM dp_stripe_grants WHERE device_id=? AND user_id IS NULL ORDER BY expires_at_ms DESC,rowid DESC LIMIT 1").bind(grant.device_id).first();
    const prev=await env.LICENSES_KV.get(`dev:${grant.device_id}`,{type:"json"})||{};
    const until=Number(prev.blockedUntilMs||0), blocked=!!prev.blocked||until>Date.now();
    await env.LICENSES_KV.put(`dev:${grant.device_id}`,JSON.stringify({
      tier:blocked?"none":latest.tier,expiresAtMs:blocked?0:Math.max(Number(prev.expiresAtMs||0),Number(latest.expires_at_ms)),
      trialUsed:true,isTrial:false,blocked,blockedUntilMs:until
    }));
  }
  await env.DB.prepare("UPDATE dp_stripe_grants SET kv_synced=1 WHERE session_id=?").bind(session).run();
  return {status:200};
}

// Community 2.1.2: fixed vocabulary, isolated from rankings, wallet and payments.
const COMMUNITY_IDEAS_212 = {
  receipts:"Escaneo de recibos", mileage:"Millaje de trabajo verificable", maps:"Mapas personales de rentabilidad",
  presets:"Biblioteca de filtros", accessibility:"Mejoras de accesibilidad", vehicles:"Registro de mantenimiento"
};
const COMMUNITY_STATES_212 = ["propuesta","evaluacion","planificada","desarrollo","pruebas","publicada"];
const COMMUNITY_PLATFORMS_212 = ["DoorDash","Uber Eats","Spark","Instacart","Amazon Flex"];
const COMMUNITY_AREAS_212 = ["Dallas–Fort Worth","Houston","Austin","San Antonio","Atlanta","Chicago","Los Angeles","Miami","Nueva York","Otra región"];
const COMMUNITY_NOTICES_212 = {welcome:"¡Bienvenidos al clan!", meeting:"Revisemos los objetivos del clan.", support:"Compartamos consejos de trabajo seguro.", rest:"Recuerda hacer pausas y descansar.", event:"Revisa los eventos activos del clan."};
const COMMUNITY_INCIDENTS_212 = ["operativo","investigando","degradado","mantenimiento","resuelto"];
const COMMUNITY_SCHEMA_READY_212 = new WeakMap();
async function communitySchema212(db) {
  const previous=COMMUNITY_SCHEMA_READY_212.get(db);
  if(previous)return previous;
  const task=(async()=>{for (const sql of [
    "CREATE TABLE IF NOT EXISTS dp_roadmap_votes_212 (user_id INTEGER NOT NULL,idea TEXT NOT NULL,PRIMARY KEY(user_id,idea))",
    "CREATE TABLE IF NOT EXISTS dp_roadmap_status_212 (idea TEXT PRIMARY KEY,state TEXT NOT NULL,updated_at_ms INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS dp_outages_212 (user_id INTEGER NOT NULL,platform TEXT NOT NULL,area TEXT NOT NULL,slot INTEGER NOT NULL,PRIMARY KEY(user_id,platform,slot))",
    "CREATE INDEX IF NOT EXISTS dp_outages_212_slot ON dp_outages_212(slot)",
    "CREATE TABLE IF NOT EXISTS dp_clan_notice_212 (clan_id INTEGER PRIMARY KEY,notice TEXT NOT NULL,updated_at_ms INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS dp_service_status_212 (service TEXT PRIMARY KEY,state TEXT NOT NULL,updated_at_ms INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS dp_community_audit_212 (id INTEGER PRIMARY KEY AUTOINCREMENT,actor TEXT NOT NULL,action TEXT NOT NULL,target TEXT NOT NULL,state TEXT NOT NULL,created_at_ms INTEGER NOT NULL)"
  ]) await db.prepare(sql).run();})();
  COMMUNITY_SCHEMA_READY_212.set(db,task);
  try{await task;}catch(e){COMMUNITY_SCHEMA_READY_212.delete(db);throw e;}
}
function communityOwn212(obj,key) { return typeof key==="string" && Object.prototype.hasOwnProperty.call(obj,key); }
async function communityBody212(request) {
  if (!(request.headers.get("content-type")||"").toLowerCase().startsWith("application/json")) return null;
  // Limit actual bytes even when the client omits Content-Length.
  const reader=request.body?.getReader(); if(!reader)return null;
  let total=0;const chunks=[];
  try { for(;;){const {done,value}=await reader.read();if(done)break;total+=value.byteLength;if(total>2048){await reader.cancel();return null;}chunks.push(value);} }
  catch(_){return null;}
  const bytes=new Uint8Array(total);let at=0;for(const chunk of chunks){bytes.set(chunk,at);at+=chunk.length;}
  try{const b=JSON.parse(new TextDecoder().decode(bytes));return b&&typeof b==="object"&&!Array.isArray(b)?b:null;}catch(_){return null;}
}
async function communitySnapshot212(db,userId,now) {
  const slot=Math.floor(now/3600000);
  const votes=(await db.prepare("SELECT v.idea,COUNT(*) AS votes,MAX(CASE WHEN v.user_id=? THEN 1 ELSE 0 END) AS mine FROM dp_roadmap_votes_212 v JOIN users u ON u.id=v.user_id WHERE u.is_blocked=0 GROUP BY v.idea").bind(userId).all()).results||[];
  const states=(await db.prepare("SELECT idea,state FROM dp_roadmap_status_212").all()).results||[];
  const ideas=Object.entries(COMMUNITY_IDEAS_212).map(([id,title])=>({id,title,votes:Number(votes.find(v=>v.idea===id)?.votes||0),mine:!!votes.find(v=>v.idea===id)?.mine,state:states.find(s=>s.idea===id)?.state||"propuesta"}));
  const incidents=(await db.prepare("SELECT o.platform,o.area,COUNT(DISTINCT o.user_id) AS reports FROM dp_outages_212 o JOIN users u ON u.id=o.user_id WHERE o.slot>=? AND u.is_blocked=0 GROUP BY o.platform,o.area HAVING COUNT(DISTINCT o.user_id)>=3 ORDER BY reports DESC LIMIT 50").bind(slot-1).all()).results||[];
  const mine=(await db.prepare("SELECT platform FROM dp_outages_212 WHERE user_id=? AND slot=?").bind(userId,slot).all()).results||[];
  return {ideas,incidents,reported:mine.map(r=>r.platform),platforms:COMMUNITY_PLATFORMS_212,areas:COMMUNITY_AREAS_212,states:COMMUNITY_STATES_212};
}
async function communityRoute212(request,env,json) {
  const path=new URL(request.url).pathname, method=request.method, now=Date.now(),db=env.DB;
  const admin=path.startsWith("/admin/");
  let actor="";
  if(path==="/status" && method==="GET"){
    const exists=await db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name='dp_service_status_212'").first();
    const services=exists?(await db.prepare("SELECT service,state,updated_at_ms FROM dp_service_status_212").all()).results||[]:[];
    return json({ok:true,source:"Estado comunicado manualmente; no es monitorización de disponibilidad.",services});
  }
  if(admin){
    const role=adminRole(request,env);
    if(!role)return json({error:"No autorizado"},401);
    if(role!=="owner"&&role!=="operations")return json({error:"Permiso insuficiente"},403);
    actor=role;
  }
  const user=admin?null:await sessionUser(request,env);
  if(!admin&&!user)return json({error:"Sesión requerida"},401);
  if(!["GET","POST"].includes(method))return json({error:"Método no permitido"},405);
  await communitySchema212(db);
  if(method==="GET"){
    if(path==="/community/overview"||path==="/admin/community-212"){
      const snapshot=await communitySnapshot212(db,user?.id||0,now);
      const services=(await db.prepare("SELECT service,state,updated_at_ms FROM dp_service_status_212").all()).results||[];
      const audit=admin?(await db.prepare("SELECT actor,action,target,state,created_at_ms FROM dp_community_audit_212 ORDER BY id DESC LIMIT 30").all()).results||[]:undefined;
      return json({ok:true,...snapshot,services,...(admin?{audit}: {})});
    }
    if(path==="/community/clan-notice"){
      await ensureSecuritySchema(db);
      const member=await db.prepare("SELECT clan_id,role FROM dp_clan_members WHERE user_id=?").bind(user.id).first();
      if(!member)return json({ok:true,member:false});
      const notice=await db.prepare("SELECT n.notice,n.updated_at_ms FROM dp_clan_notice_212 n JOIN dp_clan_members m ON m.clan_id=n.clan_id WHERE m.user_id=? AND n.updated_at_ms>=?").bind(user.id,now-7*86400000).first();
      return json({ok:true,member:true,canEdit:member.role==="leader",notice:notice?COMMUNITY_NOTICES_212[notice.notice]||"": "",updatedAtMs:notice?.updated_at_ms||0,templates:COMMUNITY_NOTICES_212});
    }
    return json({error:"Ruta no encontrada"},404);
  }
  const body=await communityBody212(request);
  if(!body)return json({error:"Solicitud inválida"},400);
  if(path==="/community/vote"){
    if(!communityOwn212(COMMUNITY_IDEAS_212,body.idea)||typeof body.enabled!=="boolean")return json({error:"Voto inválido"},400);
    if(!(await reserveAuthAttempt(request,env,"community_vote_212",90)))return json({error:"Espera antes de votar de nuevo"},429);
    if(body.enabled)await db.prepare("INSERT OR IGNORE INTO dp_roadmap_votes_212(user_id,idea) VALUES(?,?)").bind(user.id,body.idea).run();
    else await db.prepare("DELETE FROM dp_roadmap_votes_212 WHERE user_id=? AND idea=?").bind(user.id,body.idea).run();
    return json({ok:true});
  }
  if(path==="/community/report"){
    if(!COMMUNITY_PLATFORMS_212.includes(body.platform)||!COMMUNITY_AREAS_212.includes(body.area))return json({error:"Plataforma o región inválida"},400);
    if(!(await reserveAuthAttempt(request,env,"community_report_212",30)))return json({error:"Espera antes de reportar"},429);
    const slot=Math.floor(now/3600000);
    await db.prepare("DELETE FROM dp_outages_212 WHERE slot<?").bind(slot-24).run();
    const r=await db.prepare("INSERT OR IGNORE INTO dp_outages_212(user_id,platform,area,slot) VALUES(?,?,?,?)").bind(user.id,body.platform,body.area,slot).run();
    return json({ok:true,duplicate:r.meta?.changes!==1});
  }
  if(path==="/community/clan-notice"){
    if(!communityOwn212(COMMUNITY_NOTICES_212,body.notice)&&body.notice!=="")return json({error:"Aviso inválido"},400);
    if(!(await reserveAuthAttempt(request,env,"community_clan_212",20)))return json({error:"Espera antes de publicar"},429);
    await ensureSecuritySchema(db);
    const member=await db.prepare("SELECT clan_id,role FROM dp_clan_members WHERE user_id=?").bind(user.id).first();
    if(!member||member.role!=="leader")return json({error:"Solo el líder puede publicar"},403);
    if(body.notice==="")await db.prepare("DELETE FROM dp_clan_notice_212 WHERE clan_id IN (SELECT clan_id FROM dp_clan_members WHERE user_id=? AND role='leader')").bind(user.id).run();
    else await db.prepare("INSERT INTO dp_clan_notice_212(clan_id,notice,updated_at_ms) SELECT clan_id,?,? FROM dp_clan_members WHERE user_id=? AND role='leader' ON CONFLICT(clan_id) DO UPDATE SET notice=excluded.notice,updated_at_ms=excluded.updated_at_ms").bind(body.notice,now,user.id).run();
    return json({ok:true});
  }
  if(path==="/admin/community-212"){
    if(body.confirm!==true)return json({error:"Confirmación requerida"},400);
    if(body.action==="roadmap"&&communityOwn212(COMMUNITY_IDEAS_212,body.idea)&&COMMUNITY_STATES_212.includes(body.state)){
      await db.batch([
        db.prepare("INSERT INTO dp_roadmap_status_212(idea,state,updated_at_ms) VALUES(?,?,?) ON CONFLICT(idea) DO UPDATE SET state=excluded.state,updated_at_ms=excluded.updated_at_ms").bind(body.idea,body.state,now),
        db.prepare("INSERT INTO dp_community_audit_212(actor,action,target,state,created_at_ms) VALUES(?,?,?,?,?)").bind(actor,"roadmap",body.idea,body.state,now)
      ]);
      return json({ok:true});
    }
    if(body.action==="status"&&["DashPilotAuto",...COMMUNITY_PLATFORMS_212].includes(body.service)&&COMMUNITY_INCIDENTS_212.includes(body.state)){
      await db.batch([
        db.prepare("INSERT INTO dp_service_status_212(service,state,updated_at_ms) VALUES(?,?,?) ON CONFLICT(service) DO UPDATE SET state=excluded.state,updated_at_ms=excluded.updated_at_ms").bind(body.service,body.state,now),
        db.prepare("INSERT INTO dp_community_audit_212(actor,action,target,state,created_at_ms) VALUES(?,?,?,?,?)").bind(actor,"status",body.service,body.state,now)
      ]);
      return json({ok:true});
    }
    return json({error:"Acción inválida"},400);
  }
  return json({error:"Ruta no encontrada"},404);
}

async function handleRequest(request, env, ctx = null) {
    const url = new URL(request.url);
    const json = (data, status = 200) =>
      new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json", "Cache-Control": "no-store" } });

    if (url.pathname === "/admin/pro-214" || url.pathname.startsWith("/admin/pro-214/") || ["/user/wallet-214","/user/privacy-214","/community/moderation-215","/status/incidents-215"].includes(url.pathname)) {
      return safetyRoute214(request,env,{sessionUser,adminRole,reserveAuthAttempt,licenseFromAccount});
    }
    if (["/companion","/companion/exchange","/companion/read","/companion/logout","/user/web-pair-213","/user/web-revoke-213","/admin/commercial-213","/admin/commercial-maintenance-213"].includes(url.pathname)) {
      return commercialRoute213(request,env,json,{sessionUser,adminRole,reserveAuthAttempt,licenseFromAccount});
    }
    if (["/community/overview","/community/vote","/community/report","/community/clan-notice","/admin/community-212","/status"].includes(url.pathname)) {
      return communityRoute212(request,env,json);
    }
    if (request.method === "GET" && url.pathname === "/admin/staff") {
      return new Response(STAFF_HTML, {headers:{"Content-Type":"text/html; charset=utf-8","Cache-Control":"no-store","X-Frame-Options":"DENY","Referrer-Policy":"no-referrer"}});
    }
    if (request.method === "GET" && url.pathname === "/admin") {
      return new Response(ADMIN_HTML, { headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store", "X-Frame-Options": "DENY", "Referrer-Policy": "no-referrer" } });
    }
    if (request.method === "GET" && url.pathname === "/admin/manifest.webmanifest") {
      const manifest = {
        name: "DashPilotAuto Admin PRO",
        short_name: "DP Admin",
        description: "Panel administrador de DashPilotAuto con vista móvil y escritorio.",
        start_url: "/admin",
        scope: "/admin",
        display: "standalone",
        orientation: "any",
        background_color: "#121317",
        theme_color: "#b91c1c",
        lang: "es",
        icons: [
          { src: "/admin/icon-192.png", sizes: "192x192", type: "image/png", purpose: "any" },
          { src: "/admin/icon-192.png", sizes: "192x192", type: "image/png", purpose: "maskable" },
          { src: "/admin/icon-512.png", sizes: "512x512", type: "image/png", purpose: "any" },
          { src: "/admin/icon-512.png", sizes: "512x512", type: "image/png", purpose: "maskable" },
          { src: "/admin/icon.svg", sizes: "any", type: "image/svg+xml", purpose: "any" }
        ]
      };
      return new Response(JSON.stringify(manifest), {
        headers: { "Content-Type": "application/manifest+json; charset=utf-8", "Cache-Control": "no-cache" }
      });
    }
    if (request.method === "GET" && url.pathname === "/admin/sw.js") {
      return new Response(ADMIN_SW_JS, {
        headers: {
          "Content-Type": "application/javascript; charset=utf-8",
          "Service-Worker-Allowed": "/admin",
          "Cache-Control": "no-cache, no-store, must-revalidate"
        }
      });
    }
    if (request.method === "GET" && url.pathname === "/admin/icon.svg") {
      return new Response(ADMIN_ICON_SVG, {
        headers: { "Content-Type": "image/svg+xml", "Cache-Control": "public, max-age=86400" }
      });
    }
    if (request.method === "GET" && url.pathname === "/admin/icon-192.png") {
      return new Response(b64ToBytes(ADMIN_ICON_192_B64), {
        headers: { "Content-Type": "image/png", "Cache-Control": "public, max-age=86400" }
      });
    }
    if (request.method === "GET" && url.pathname === "/admin/icon-512.png") {
      return new Response(b64ToBytes(ADMIN_ICON_512_B64), {
        headers: { "Content-Type": "image/png", "Cache-Control": "public, max-age=86400" }
      });
    }

    if (request.method === "GET" && url.pathname === "/plans") {
      const plans = await getActiveBillingPlans224(env.DB);
      return json({ plans });
    }

    if (request.method === "GET" && url.pathname === "/app-config") {
      await ensureSecuritySchema(env.DB);
      const config = await getConfigMap(env);
      const ann = env.DB
        ? await env.DB.prepare("SELECT id, title, message, target, action_url, style, expires_at_ms, created_at_ms FROM announcements WHERE active = 1 AND COALESCE(starts_at_ms,0) <= ? AND (expires_at_ms = 0 OR expires_at_ms > ?) ORDER BY id DESC LIMIT 1").bind(Date.now(),Date.now()).first()
        : null;
      const feats = env.DB
        ? ((await env.DB.prepare("SELECT id, tab_key, feature_key, title, description, enabled, min_tier, badge, config_json, sort_order FROM app_features ORDER BY tab_key ASC, sort_order ASC, id ASC").all()).results || [])
        : [];
      return json({
        referralRewardHours: Number(config.referral_reward_hours || 24),
        loginBannerTitle: config.login_banner_title || "",
        loginBannerText: config.login_banner_text || "",
        globalAnnouncement: ann || null,
        maintenanceMode: config.maintenance_mode === "1", minimumVersionCode: Number(config.minimum_version_code || 0), releaseNotes: config.release_notes || "",
        features: feats,
        activeSeason: env.DB
          ? await env.DB.prepare("SELECT id, name, status, start_date, end_date, prize1_hours, prize2_hours, prize3_hours, prize1_diamonds, prize2_diamonds, prize3_diamonds FROM seasons WHERE status = 'active' ORDER BY id DESC LIMIT 1").first()
          : null,
        roulettePrizes: env.DB
          ? ((await env.DB.prepare("SELECT id, title, emoji, bonus_xp, boost_minutes, reward_type, reward_value, time_unit, coupon_code, sort_order FROM roulette_prizes ORDER BY sort_order ASC, id ASC").all()).results || [])
          : [],
        ocrRules: getOcrRulesFromConfig(config),
        activeFlashEvent: env.DB ? await getActiveFlashEvent218(env.DB) : null,
        walletPolicy: getWalletPolicy220(config),
        onboardingUx: getUxConfig220(config)
      });
    }

    if (request.method === "POST" && url.pathname === "/telemetry/ocr-miss") {
      if (!(await reserveAuthAttempt(request, env, "ocr_miss", 40))) return json({ error: "Demasiados reportes" }, 429);
      await ensureSecuritySchema(env.DB);
      const b = await request.json().catch(() => ({}));
      const appPkg = String(b.appPkg || "unknown").trim().replace(/[^a-zA-Z0-9._-]/g, "").slice(0, 64) || "unknown";
      const appVersion = String(b.appVersion || "0").trim().replace(/[^a-zA-Z0-9._-]/g, "").slice(0, 32) || "0";
      const androidSdk = Math.max(0, Math.min(99, Number(b.androidSdk || 0) || 0));
      const screenType = String(b.screenType || "offer").trim().replace(/[^a-zA-Z0-9._-]/g, "").slice(0, 40) || "offer";
      const reason = String(b.reason || "parse_miss").trim().slice(0, 80) || "parse_miss";
      const tokenCount = Math.max(0, Math.min(500, Number(b.tokenCount || 0) || 0));
      const now = Date.now();
      await env.DB.prepare(
        "INSERT INTO ocr_miss_telemetry (app_pkg, app_version, android_sdk, screen_type, reason, token_count, created_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?)"
      ).bind(appPkg, appVersion, androidSdk, screenType, reason, tokenCount, now).run();
      if (Math.random() < 0.05) {
        await env.DB.prepare("DELETE FROM ocr_miss_telemetry WHERE created_at_ms < ?").bind(now - 30 * 86400000).run();
      }
      return json({ ok: true });
    }

    // Leaderboard mostrando ID de usuario (username)
    if (request.method === "GET" && url.pathname === "/leaderboard") {
      const rows = (await env.DB.prepare(
        `SELECT id, username, total_earnings, accepted_orders, xp_points, user_level, diamonds, rank_tier, is_verified
         FROM users WHERE is_blocked = 0
         ORDER BY total_earnings DESC, xp_points DESC LIMIT 50`
      ).all()).results || [];
      const leaderboard = rows.map((r, idx) => ({
        position: idx + 1,
        displayName: (r.username && r.username.trim()) ? r.username.trim() : `DP-${String(r.id).padStart(4, "0")}`,
        totalEarnings: Number(r.total_earnings || 0),
        acceptedOrders: Number(r.accepted_orders || 0),
        xpPoints: Number(r.xp_points || 0),
        userLevel: Number(r.user_level || 1),
        diamonds: Number(r.diamonds || 0),
        rankTier: r.rank_tier || computeRankTier(r.xp_points, r.total_earnings),
        isVerified: Boolean(r.is_verified)
      }));
      return json({ leaderboard });
    }

    if (request.method === "GET" && url.pathname === "/clans/overview") {
      await ensureSecuritySchema(env.DB);
      const now = Date.now();
      const user = await sessionUser(request, env);
      const topClans = await fetchTopClans(env.DB, 20);
      let myClan = null;
      let myClanId = 0;
      let cooldownUntilMs = 0;

      if (user) {
        const cdRow = await env.DB.prepare("SELECT cooldown_until_ms FROM dp_clan_cooldowns WHERE user_id = ?").bind(user.id).first();
        if (cdRow && Number(cdRow.cooldown_until_ms || 0) > now) {
          cooldownUntilMs = Number(cdRow.cooldown_until_ms);
        }
        const memRow = await env.DB.prepare("SELECT clan_id, role FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
        if (memRow) {
          myClanId = Number(memRow.clan_id || 0);
          const clan = await env.DB.prepare("SELECT * FROM dp_clans WHERE id = ?").bind(myClanId).first();
          if (clan) {
            const members = (await env.DB.prepare(
              `SELECT u.id, u.username, m.role, m.joined_at_ms, u.total_earnings, u.accepted_orders, u.xp_points, u.user_level, u.rank_tier
               FROM dp_clan_members m
               INNER JOIN users u ON u.id = m.user_id
               WHERE m.clan_id = ? AND u.is_blocked = 0
               ORDER BY CASE WHEN m.role = 'leader' THEN 0 ELSE 1 END, u.total_earnings DESC, m.joined_at_ms ASC`
            ).bind(myClanId).all()).results || [];
            let sumEarn = 0, sumOrd = 0, sumXp = 0;
            const formattedMembers = members.map(m => {
              const e = Number(m.total_earnings || 0);
              const o = Number(m.accepted_orders || 0);
              const x = Number(m.xp_points || 0);
              sumEarn += e; sumOrd += o; sumXp += x;
              return {
                userId: Number(m.id),
                username: (m.username && String(m.username).trim()) ? String(m.username).trim() : ("DP-" + String(m.id).padStart(4, "0")),
                role: String(m.role || "member"),
                totalEarnings: e,
                acceptedOrders: o,
                xpPoints: x,
                userLevel: Number(m.user_level || 1),
                rankTier: String(m.rank_tier || "Bronce I")
              };
            });
            myClan = {
              id: Number(clan.id),
              name: String(clan.name || ""),
              tag: String(clan.tag || ""),
              description: String(clan.description || ""),
              inviteCode: String(clan.invite_code || ""),
              leaderUserId: Number(clan.leader_user_id || 0),
              maxMembers: Number(clan.max_members || CLAN_MAX_MEMBERS),
              isLeader: Number(clan.leader_user_id || 0) === Number(user.id),
              totalEarnings: sumEarn,
              totalOrders: sumOrd,
              totalXp: sumXp,
              members: formattedMembers
            };
          }
        }
      }

      const rawChallenges = (await env.DB.prepare(
        "SELECT * FROM dp_blitz_challenges WHERE active = 1 AND ends_at_ms >= ? ORDER BY starts_at_ms ASC, id DESC LIMIT 12"
      ).bind(now - 86400000).all()).results || [];

      if (user) {
        await ensureBlitzProgressRows(env.DB, rawChallenges, user, myClanId, now);
      }

      const claimedSet = new Set();
      if (user && rawChallenges.length > 0) {
        const claims = (await env.DB.prepare(
          "SELECT challenge_id FROM dp_blitz_claims WHERE user_id = ?"
        ).bind(user.id).all()).results || [];
        claims.forEach(c => claimedSet.add(Number(c.challenge_id)));
      }

      const challenges = [];
      for (const ch of rawChallenges) {
        const target = Math.max(1, Number(ch.target_value || 1));
        const prog = user ? await computeBlitzProgress(env.DB, ch, user, myClanId) : 0;
        const clampedProg = Number(ch.metric === "earnings" ? prog.toFixed(2) : Math.round(prog));
        const pct = Math.max(0, Math.min(1, prog / target));
        const claimed = claimedSet.has(Number(ch.id));
        const completed = prog >= target;
        const requiresClan = ch.scope === "clan" && myClanId === 0;
        const canClaim = Boolean(user) && !requiresClan && !claimed && completed && now >= Number(ch.starts_at_ms || 0) && now <= Number(ch.ends_at_ms || 0) + 86400000;
        challenges.push({
          id: Number(ch.id),
          title: String(ch.title || ""),
          description: String(ch.description || ""),
          scope: String(ch.scope || "individual"),
          metric: String(ch.metric || "orders"),
          targetValue: target,
          progress: clampedProg,
          progressPct: pct,
          completed,
          claimed,
          canClaim,
          requiresClan,
          rewardXp: Number(ch.reward_xp || 0),
          rewardDiamonds: Number(ch.reward_diamonds || 0),
          rewardHours: Number(ch.reward_hours || 0),
          startsAtMs: Number(ch.starts_at_ms || 0),
          endsAtMs: Number(ch.ends_at_ms || 0)
        });
      }

      let activeDuel = null;
      if (myClanId > 0) {
        const rawDuel = await env.DB.prepare(
          "SELECT * FROM dp_clan_duels WHERE status = 'active' AND ends_at_ms > ? AND (clan_a_id = ? OR clan_b_id = ?) ORDER BY id DESC LIMIT 1"
        ).bind(now, myClanId, myClanId).first();
        if (rawDuel) activeDuel = await formatDuel218(env.DB, rawDuel);
      }
      const decoratedTop = topClans.map(c => ({ ...c, isMine: myClanId > 0 && c.id === myClanId }));
      return json({
        ok: true,
        maxMembers: CLAN_MAX_MEMBERS,
        cooldownHours: 24,
        cooldownUntilMs,
        myClan,
        activeDuel,
        topClans: decoratedTop,
        challenges
      });
    }

    if (request.method === "POST" && url.pathname === "/clans/create") {
      if (!(await reserveAuthAttempt(request, env, "clan_write", 20))) return json({ error: "Demasiados intentos; espera unos minutos." }, 429);
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const now = Date.now();
      const existing = await env.DB.prepare("SELECT clan_id FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
      if (existing) return json({ error: "Ya perteneces a un clan. Sal primero para crear uno nuevo." }, 409);

      const cdRow = await env.DB.prepare("SELECT cooldown_until_ms FROM dp_clan_cooldowns WHERE user_id = ?").bind(user.id).first();
      if (cdRow && Number(cdRow.cooldown_until_ms || 0) > now) {
        const remMin = Math.ceil((Number(cdRow.cooldown_until_ms) - now) / 60000);
        const h = Math.floor(remMin / 60), m = remMin % 60;
        return json({ error: `Enfriamiento activo: espera ${h}h ${m}m para crear o unirte a otro clan.`, cooldownUntilMs: Number(cdRow.cooldown_until_ms) }, 429);
      }

      const b = await request.json().catch(() => ({}));
      const name = String(b.name || "").trim().replace(/\s+/g, " ").slice(0, 32);
      const tag = String(b.tag || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "").slice(0, 5);
      const description = String(b.description || "").trim().slice(0, 140);
      if (name.length < 3) return json({ error: "El nombre del clan debe tener al menos 3 caracteres." }, 400);
      if (tag.length < 3) return json({ error: "El TAG debe tener entre 3 y 5 letras o números." }, 400);

      const tagTaken = await env.DB.prepare("SELECT id FROM dp_clans WHERE UPPER(tag) = ?").bind(tag).first();
      if (tagTaken) return json({ error: "Ese TAG ya está ocupado por otro clan." }, 409);

      let clanId = 0, inviteCode = "";
      for (let attempt = 0; attempt < 3; attempt++) {
        inviteCode = generateClanInviteCode();
        try {
          const ins = await env.DB.prepare(
            "INSERT INTO dp_clans (name, tag, description, invite_code, leader_user_id, max_members, created_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?)"
          ).bind(name, tag, description, inviteCode, user.id, CLAN_MAX_MEMBERS, now).run();
          clanId = Number(ins.meta?.last_row_id || 0);
          if (clanId > 0) break;
        } catch (err) {
          if (String(err?.message || "").toLowerCase().includes("tag")) {
            return json({ error: "Ese TAG ya está ocupado por otro clan." }, 409);
          }
        }
      }
      if (!clanId) return json({ error: "No se pudo crear el clan. Intenta de nuevo." }, 500);

      await env.DB.prepare(
        "INSERT INTO dp_clan_members (clan_id, user_id, role, joined_at_ms) VALUES (?, ?, 'leader', ?)"
      ).bind(clanId, user.id, now).run();
      await enrollUserInActiveClanBlitz(env.DB, user, clanId, now);
      sendOpsAlert(env, ctx, `clan_create:${clanId}`, "Nuevo clan creado", [
        `Clan: [${tag}] ${name}`,
        `Líder: ${user.username || ("DP-" + user.id)} (${maskEmailForAlert(user.email)})`,
        `Código: ${inviteCode}`
      ], 10000);
      return json({ ok: true, clanId, inviteCode, message: `Clan [${tag}] ${name} creado.` });
    }

    if (request.method === "POST" && url.pathname === "/clans/join") {
      if (!(await reserveAuthAttempt(request, env, "clan_write", 20))) return json({ error: "Demasiados intentos; espera unos minutos." }, 429);
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const now = Date.now();
      const existing = await env.DB.prepare("SELECT clan_id FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
      if (existing) return json({ error: "Ya perteneces a un clan." }, 409);

      const cdRow = await env.DB.prepare("SELECT cooldown_until_ms FROM dp_clan_cooldowns WHERE user_id = ?").bind(user.id).first();
      if (cdRow && Number(cdRow.cooldown_until_ms || 0) > now) {
        const remMin = Math.ceil((Number(cdRow.cooldown_until_ms) - now) / 60000);
        const h = Math.floor(remMin / 60), m = remMin % 60;
        return json({ error: `Enfriamiento activo: espera ${h}h ${m}m para unirte a otro clan.`, cooldownUntilMs: Number(cdRow.cooldown_until_ms) }, 429);
      }

      const b = await request.json().catch(() => ({}));
      const inviteCode = String(b.inviteCode || "").trim().toUpperCase().replace(/[^A-Z0-9]/g, "");
      const clanIdReq = Number(b.clanId || 0);
      const clan = inviteCode
        ? await env.DB.prepare("SELECT * FROM dp_clans WHERE UPPER(invite_code) = ?").bind(inviteCode).first()
        : clanIdReq > 0
          ? await env.DB.prepare("SELECT * FROM dp_clans WHERE id = ?").bind(clanIdReq).first()
          : null;
      if (!clan) return json({ error: "Clan o código de invitación no encontrado." }, 404);

      const maxMem = Number(clan.max_members || CLAN_MAX_MEMBERS);
      const ins = await env.DB.prepare(
        `INSERT INTO dp_clan_members (clan_id, user_id, role, joined_at_ms)
         SELECT ?, ?, 'member', ?
         WHERE (SELECT COUNT(*) FROM dp_clan_members WHERE clan_id = ?) < ?`
      ).bind(clan.id, user.id, now, clan.id, maxMem).run();
      if (ins.meta?.changes !== 1) return json({ error: `Este clan ya está lleno (${maxMem}/${maxMem}).` }, 409);

      await enrollUserInActiveClanBlitz(env.DB, user, Number(clan.id), now);
      return json({ ok: true, clanId: Number(clan.id), message: `Te uniste a [${clan.tag}] ${clan.name}.` });
    }

    if (request.method === "POST" && url.pathname === "/clans/leave") {
      if (!(await reserveAuthAttempt(request, env, "clan_write", 20))) return json({ error: "Demasiados intentos; espera unos minutos." }, 429);
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const now = Date.now();
      const mem = await env.DB.prepare("SELECT clan_id, role FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
      if (!mem) return json({ error: "No perteneces a ningún clan." }, 400);

      const clanId = Number(mem.clan_id);
      const wasLeader = mem.role === "leader";
      await env.DB.prepare("DELETE FROM dp_clan_members WHERE user_id = ?").bind(user.id).run();

      const cooldownUntil = now + CLAN_SWITCH_COOLDOWN_MS;
      await env.DB.prepare(
        `INSERT INTO dp_clan_cooldowns (user_id, cooldown_until_ms, updated_at_ms)
         VALUES (?, ?, ?)
         ON CONFLICT(user_id) DO UPDATE SET cooldown_until_ms = excluded.cooldown_until_ms, updated_at_ms = excluded.updated_at_ms`
      ).bind(user.id, cooldownUntil, now).run();

      const remaining = (await env.DB.prepare(
        "SELECT user_id FROM dp_clan_members WHERE clan_id = ? ORDER BY joined_at_ms ASC, user_id ASC LIMIT 1"
      ).bind(clanId).all()).results || [];
      if (remaining.length === 0) {
        await env.DB.prepare("DELETE FROM dp_clans WHERE id = ?").bind(clanId).run();
      } else if (wasLeader) {
        const nextLeaderId = Number(remaining[0].user_id);
        await env.DB.prepare("UPDATE dp_clans SET leader_user_id = ? WHERE id = ?").bind(nextLeaderId, clanId).run();
        await env.DB.prepare("UPDATE dp_clan_members SET role = 'leader' WHERE clan_id = ? AND user_id = ?").bind(clanId, nextLeaderId).run();
      }
      return json({ ok: true, cooldownUntilMs: cooldownUntil, message: "Saliste del clan. Enfriamiento de 24h activado antes de unirte a otro." });
    }

    if (request.method === "POST" && url.pathname === "/blitz/claim") {
      if (!(await reserveAuthAttempt(request, env, "blitz_claim", 25))) return json({ error: "Demasiados intentos." }, 429);
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const now = Date.now();
      const b = await request.json().catch(() => ({}));
      const chId = Number(b.challengeId || 0);
      if (!chId) return json({ error: "Reto inválido." }, 400);

      const ch = await env.DB.prepare("SELECT * FROM dp_blitz_challenges WHERE id = ? AND active = 1").bind(chId).first();
      if (!ch) return json({ error: "Reto no encontrado o pausado." }, 404);
      if (now < Number(ch.starts_at_ms || 0)) return json({ error: "Este reto aún no comienza." }, 400);
      if (now > Number(ch.ends_at_ms || 0) + 86400000) return json({ error: "El periodo para reclamar ya cerró." }, 400);

      const mem = await env.DB.prepare("SELECT clan_id FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
      const myClanId = mem ? Number(mem.clan_id || 0) : 0;
      if (ch.scope === "clan" && !myClanId) return json({ error: "Debes pertenecer a un clan para reclamar este reto." }, 403);

      await ensureBlitzProgressRows(env.DB, [ch], user, myClanId, now);
      const progress = await computeBlitzProgress(env.DB, ch, user, myClanId);
      const target = Math.max(1, Number(ch.target_value || 1));
      if (progress < target) return json({ error: `Aún no completas la meta (${Math.round(progress)}/${target}).` }, 400);

      const claimIns = await env.DB.prepare(
        "INSERT OR IGNORE INTO dp_blitz_claims (challenge_id, user_id, claimed_at_ms) VALUES (?, ?, ?)"
      ).bind(chId, user.id, now).run();
      if (claimIns.meta?.changes !== 1) return json({ error: "Ya reclamaste la recompensa de este reto." }, 409);

      try {
        const fresh = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(user.id).first();
        const xpAdd = Math.max(0, Number(ch.reward_xp || 0));
        const diaAdd = Math.max(0, Number(ch.reward_diamonds || 0));
        const hrsAdd = Math.max(0, Number(ch.reward_hours || 0));
        if (xpAdd > 0 || diaAdd > 0) {
          const nextXp = Number(fresh.xp_points || 0) + xpAdd;
          const nextDias = Number(fresh.diamonds || 0) + diaAdd;
          const prog = computeProgressionFromXp(nextXp);
          await env.DB.prepare("UPDATE users SET xp_points=?, user_level=?, diamonds=?, rank_tier=? WHERE id=?")
            .bind(nextXp, prog.level, nextDias, prog.rankTier, fresh.id).run();
        }
        if (hrsAdd > 0) {
          const newExp = Math.max(now, Number(fresh.expires_at_ms || 0)) + hrsAdd * 3600000;
          const tier = fresh.tier && fresh.tier !== "none" ? fresh.tier : "pro";
          await syncKvAndDb(env, { deviceId: fresh.device_id || "", email: fresh.email, tier, expiresAtMs: newExp, trialUsed: !!fresh.trial_used, isTrial: false, isBlocked: !!fresh.is_blocked });
        }
        const parts = [];
        if (xpAdd > 0) parts.push(`+${xpAdd} XP`);
        if (diaAdd > 0) parts.push(`+${diaAdd} diamantes`);
        if (hrsAdd > 0) parts.push(`+${hrsAdd}h PRO`);
        sendOpsAlert(env, ctx, `blitz_claim:${chId}:${user.id}`, "Reto Weekend Blitz reclamado", [
          `Reto: ${ch.title} (${ch.scope})`,
          `Usuario: ${user.username || ("DP-" + user.id)} (${maskEmailForAlert(user.email)})`,
          `Premio: ${parts.join(" · ") || "Completado"}`
        ], 60000);
        return json({ ok: true, message: `¡Recompensa reclamada! ${parts.join(" · ") || "Completado"}` });
      } catch (err) {
        await env.DB.prepare("DELETE FROM dp_blitz_claims WHERE challenge_id = ? AND user_id = ?").bind(chId, user.id).run();
        return json({ error: "No se pudo acreditar la recompensa; intenta de nuevo." }, 500);
      }
    }

    if (request.method === "GET" && url.pathname === "/clans/messages") {
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const mem = await env.DB.prepare("SELECT clan_id, role FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
      if (!mem) return json({ ok: true, clanId: 0, isLeader: false, messages: [] });
      const rows = (await env.DB.prepare(
        "SELECT id, user_id, username, role, message, is_pinned, created_at_ms FROM dp_clan_messages WHERE clan_id = ? ORDER BY is_pinned DESC, id DESC LIMIT 50"
      ).bind(mem.clan_id).all()).results || [];
      return json({
        ok: true,
        clanId: Number(mem.clan_id),
        isLeader: mem.role === "leader",
        messages: rows.map(r => ({
          id: Number(r.id),
          userId: Number(r.user_id),
          username: String(r.username || "Driver"),
          role: String(r.role || "member"),
          message: String(r.message || ""),
          isPinned: Number(r.is_pinned || 0) === 1,
          createdAtMs: Number(r.created_at_ms || 0),
          canDelete: Number(r.user_id) === Number(user.id) || mem.role === "leader"
        }))
      });
    }

    if (request.method === "POST" && url.pathname === "/clans/messages") {
      if (!(await reserveAuthAttempt(request, env, "clan_chat", 20))) return json({ error: "Espera un momento antes de enviar más mensajes." }, 429);
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const mem = await env.DB.prepare("SELECT clan_id, role FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
      if (!mem) return json({ error: "Debes pertenecer a un clan para escribir en el muro." }, 403);
      const b = await request.json().catch(() => ({}));
      const msg = String(b.message || "").trim().replace(/\s+/g, " ").slice(0, 260);
      if (msg.length < 2) return json({ error: "Mensaje demasiado corto." }, 400);
      const now = Date.now();
      const uname = (user.username && String(user.username).trim()) ? String(user.username).trim() : ("DP-" + String(user.id).padStart(4, "0"));
      const ins = await env.DB.prepare(
        "INSERT INTO dp_clan_messages (clan_id, user_id, username, role, message, is_pinned, created_at_ms) VALUES (?, ?, ?, ?, ?, 0, ?)"
      ).bind(mem.clan_id, user.id, uname, mem.role || "member", msg, now).run();
      return json({ ok: true, id: Number(ins.meta?.last_row_id || 0), message: "Mensaje publicado en el muro." });
    }

    if (request.method === "POST" && url.pathname === "/clans/messages/moderate") {
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const mem = await env.DB.prepare("SELECT clan_id, role FROM dp_clan_members WHERE user_id = ?").bind(user.id).first();
      if (!mem) return json({ error: "No perteneces a un clan." }, 403);
      const b = await request.json().catch(() => ({}));
      const msgId = Number(b.messageId || 0);
      const action = String(b.action || "");
      const row = await env.DB.prepare("SELECT * FROM dp_clan_messages WHERE id = ? AND clan_id = ?").bind(msgId, mem.clan_id).first();
      if (!row) return json({ error: "Mensaje no encontrado." }, 404);
      if (action === "pin" || action === "unpin") {
        if (mem.role !== "leader") return json({ error: "Solo el líder puede fijar anuncios." }, 403);
        await env.DB.prepare("UPDATE dp_clan_messages SET is_pinned = ? WHERE id = ?").bind(action === "pin" ? 1 : 0, msgId).run();
        return json({ ok: true, message: action === "pin" ? "Anuncio fijado." : "Anuncio desfijado." });
      }
      if (action === "delete") {
        if (mem.role !== "leader" && Number(row.user_id) !== Number(user.id)) return json({ error: "Sin permiso para eliminar este mensaje." }, 403);
        await env.DB.prepare("DELETE FROM dp_clan_messages WHERE id = ?").bind(msgId).run();
        return json({ ok: true, message: "Mensaje eliminado." });
      }
      return json({ error: "Acción inválida." }, 400);
    }

    if (request.method === "GET" && url.pathname === "/dashpass/overview") {
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const cfg = await getConfigMap(env);
      const seasonNumber = Number(cfg.season_number || 1);
      const points = Number(user.xp_points || 0) + Number(user.accepted_orders || 0) * 35;
      const proUnlocked = await hasDashPassPro220(env.DB, user, seasonNumber);
      const claims = (await env.DB.prepare(
        "SELECT level, track FROM dp_dashpass_claims WHERE user_id = ? AND season_number = ?"
      ).bind(user.id, seasonNumber).all()).results || [];
      const claimedSet = new Set(claims.map(c => `${c.level}:${c.track}`));
      let currentLevel = 0;
      const levels = DASHPASS_LEVELS_25.map(lv => {
        const unlocked = points >= lv.requiredPoints;
        if (unlocked) currentLevel = lv.level;
        return {
          level: lv.level,
          requiredPoints: lv.requiredPoints,
          unlocked,
          freeRewardLabel: lv.freeRewardLabel,
          proRewardLabel: lv.proRewardLabel,
          freeClaimed: claimedSet.has(`${lv.level}:free`),
          proClaimed: claimedSet.has(`${lv.level}:pro`)
        };
      });
      return json({ ok: true, seasonNumber, points, currentLevel, proUnlocked, levels });
    }

    if (request.method === "POST" && url.pathname === "/dashpass/claim") {
      if (!(await reserveAuthAttempt(request, env, "dashpass_claim", 30))) return json({ error: "Demasiados intentos." }, 429);
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const b = await request.json().catch(() => ({}));
      const lvNum = Number(b.level || 0);
      const track = b.track === "pro" ? "pro" : "free";
      const spec = DASHPASS_LEVELS_25.find(x => x.level === lvNum);
      if (!spec) return json({ error: "Nivel de DashPass inválido." }, 400);
      const cfg = await getConfigMap(env);
      const seasonNumber = Number(cfg.season_number || 1);
      const points = Number(user.xp_points || 0) + Number(user.accepted_orders || 0) * 35;
      if (points < spec.requiredPoints) return json({ error: `Necesitas ${spec.requiredPoints} pts para el nivel ${lvNum}.` }, 400);
      const proUnlocked = await hasDashPassPro220(env.DB, user, seasonNumber);
      if (track === "pro" && !proUnlocked) return json({ error: "Activa PRO o Élite para reclamar la ruta PRO." }, 403);
      const now = Date.now();
      const ins = await env.DB.prepare(
        "INSERT OR IGNORE INTO dp_dashpass_claims (user_id, season_number, level, track, claimed_at_ms) VALUES (?, ?, ?, ?, ?)"
      ).bind(user.id, seasonNumber, lvNum, track, now).run();
      if (ins.meta?.changes !== 1) return json({ error: "Ya reclamaste esta recompensa." }, 409);

      const xpAdd = track === "free" ? spec.freeXp : 0;
      const diaAdd = track === "free" ? spec.freeDiamonds : spec.proDiamonds;
      const hrsAdd = track === "pro" ? spec.proHours : 0;
      if (xpAdd > 0 || diaAdd > 0) {
        const nextXp = Number(user.xp_points || 0) + xpAdd;
        const nextDia = Number(user.diamonds || 0) + diaAdd;
        const prog = computeProgressionFromXp(nextXp);
        await env.DB.prepare("UPDATE users SET xp_points = ?, user_level = ?, diamonds = ?, rank_tier = ? WHERE id = ?")
          .bind(nextXp, prog.level, nextDia, prog.rankTier, user.id).run();
      }
      if (hrsAdd > 0) {
        const newExp = Math.max(now, Number(user.expires_at_ms || 0)) + hrsAdd * 3600000;
        const tier = user.tier && user.tier !== "none" ? user.tier : "pro";
        await syncKvAndDb(env, { deviceId: user.device_id || "", email: user.email, tier, expiresAtMs: newExp, trialUsed: !!user.trial_used, isTrial: false, isBlocked: !!user.is_blocked });
      }
      const rewardLabel = track === "free" ? spec.freeRewardLabel : spec.proRewardLabel;
      return json({ ok: true, message: `Nivel ${lvNum} (${track.toUpperCase()}) reclamado: ${rewardLabel}` });
    }

    if (request.method === "GET" && url.pathname === "/billing/abandoned-offer") {
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ ok: true, offer: null });
      const since = Date.now() - 48 * 3600000;
      const row = await env.DB.prepare(
        "SELECT session_id, plan_id, amount_cents, expired_at_ms FROM dp_abandoned_checkouts_218 WHERE LOWER(email) = ? AND recovered_at_ms = 0 AND expired_at_ms >= ? ORDER BY expired_at_ms DESC LIMIT 1"
      ).bind(String(user.email || "").toLowerCase(), since).first();
      if (!row) return json({ ok: true, offer: null });
      return json({
        ok: true,
        offer: {
          planId: String(row.plan_id || ""),
          amountUsd: `$${(Number(row.amount_cents || 0) / 100).toFixed(2)}`,
          expiredAtMs: Number(row.expired_at_ms || 0),
          title: "¿Quedó pendiente tu pago?",
          message: "Tu sesión anterior expiró sin cobrarse. Puedes reanudar en 1 toque o activar suscripción automática."
        }
      });
    }

    if (request.method === "POST" && url.pathname === "/billing/customer-portal") {
      await ensureSecuritySchema(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Inicia sesión para abrir el portal de pagos." }, 401);
      if (!env.STRIPE_SECRET_KEY) return json({ error: "Stripe no está configurado." }, 503);
      let custRow = await env.DB.prepare("SELECT stripe_customer_id FROM dp_stripe_customers_218 WHERE user_id = ?").bind(user.id).first();
      let customerId = String(custRow?.stripe_customer_id || "").trim();
      if (!customerId && user.email) {
        const qResp = await fetch("https://api.stripe.com/v1/customers?limit=1&email=" + encodeURIComponent(String(user.email).toLowerCase()), {
          headers: { "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}` }
        });
        const qData = await qResp.json().catch(() => ({}));
        if (qResp.ok && Array.isArray(qData.data) && qData.data[0]?.id) {
          customerId = String(qData.data[0].id);
          await env.DB.prepare(
            "INSERT INTO dp_stripe_customers_218 (user_id, email, stripe_customer_id, status, updated_at_ms) VALUES (?, ?, ?, 'active', ?) ON CONFLICT(user_id) DO UPDATE SET stripe_customer_id=excluded.stripe_customer_id, updated_at_ms=excluded.updated_at_ms"
          ).bind(user.id, String(user.email).toLowerCase(), customerId, Date.now()).run();
        }
      }
      if (!customerId) return json({ error: "Aún no tienes una suscripción o perfil de facturación registrado en Stripe." }, 404);
      const pForm = new URLSearchParams();
      pForm.append("customer", customerId);
      pForm.append("return_url", "https://dashpilotauto.com/cuenta");
      const pResp = await fetch("https://api.stripe.com/v1/billing_portal/sessions", {
        method: "POST",
        headers: { "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`, "Content-Type": "application/x-www-form-urlencoded" },
        body: pForm.toString()
      });
      const pJson = await pResp.json().catch(() => ({}));
      if (!pResp.ok || !pJson.url) return json({ error: pJson.error?.message || "No se pudo abrir el Portal de Stripe." }, 500);
      return json({ ok: true, portalUrl: pJson.url });
    }

    if (request.method === "GET" && url.pathname === "/wallet/overview") {
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const cfg = await getConfigMap(env);
      const topupPacks = await getActiveTopupPacks224(env.DB);
      const policy = {
        ...getWalletPolicy220(cfg),
        topupTiersCents: topupPacks.map(p => p.amountCents),
        topupPacks
      };
      const acct = await ensureWalletAccount220(env.DB, user.id);
      const passes = (await env.DB.prepare(
        "SELECT id, pass_code, title, tier, duration_hours, status, source, created_at_ms, activated_at_ms FROM dp_user_passes_220 WHERE user_id = ? ORDER BY CASE status WHEN 'stored' THEN 0 ELSE 1 END, id DESC LIMIT 30"
      ).bind(user.id).all()).results || [];
      const txs = (await env.DB.prepare(
        "SELECT id, tx_ref, kind, asset, amount, note, created_at_ms FROM dp_wallet_tx_220 WHERE user_id = ? ORDER BY id DESC LIMIT 40"
      ).bind(user.id).all()).results || [];
      const seasonNumber = Number(cfg.season_number || 1);
      const dashPassProUnlocked = await hasDashPassPro220(env.DB, user, seasonNumber);
      return json({
        ok: true,
        account: {
          usdCents: Number(acct.usd_cents || 0),
          promoCents: Number(acct.promo_cents || 0),
          dpTokens: Number(acct.dp_tokens || 0),
          diamonds: Number(user.diamonds || 0),
          vipLevel: Number(acct.vip_level || 0),
          totalTopupCents: Number(acct.total_topup_cents || 0),
          totalSpentCents: Number(acct.total_spent_cents || 0),
          isFrozen: Number(acct.is_frozen || 0) === 1,
          hasPin: Boolean(acct.pin_hash),
          equippedTheme: String(acct.equipped_theme || ""),
          equippedTitleFx: String(acct.equipped_title_fx || ""),
          dashPassProUnlocked
        },
        policy,
        passes,
        transactions: txs
      });
    }

    if (request.method === "POST" && url.pathname === "/wallet/set-pin") {
      if (!(await reserveAuthAttempt(request, env, "wallet_pin", 15))) return json({ error: "Demasiados intentos." }, 429);
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const b = await request.json().catch(() => ({}));
      const newPin = String(b.pin || "").trim();
      const currentPin = String(b.currentPin || "").trim();
      if (!/^\d{4,6}$/.test(newPin)) return json({ error: "El PIN debe tener entre 4 y 6 dígitos." }, 400);
      const acct = await ensureWalletAccount220(env.DB, user.id);
      if (acct.pin_hash && !(await verifyPassword(currentPin, acct.pin_hash))) {
        return json({ error: "PIN actual incorrecto." }, 401);
      }
      const hashed = await hashPassword(newPin);
      await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET pin_hash = ?, updated_at_ms = ? WHERE user_id = ?").bind(hashed, Date.now(), user.id).run();
      return json({ ok: true, message: "PIN de Wallet configurado correctamente." });
    }

    if (request.method === "POST" && url.pathname === "/wallet/topup-checkout") {
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Inicia sesión para recargar tu Wallet." }, 401);
      if (!String(env.STRIPE_WEBHOOK_SECRET || "").startsWith("whsec_") || !env.STRIPE_SECRET_KEY) {
        return json({ error: "Recargas Stripe temporalmente no disponibles." }, 503);
      }
      const acct = await ensureWalletAccount220(env.DB, user.id);
      if (Number(acct.is_frozen || 0) === 1) return json({ error: "Tu Wallet está congelada; contacta soporte." }, 403);
      const b = await request.json().catch(() => ({}));
      const amountCents = Math.round(Number(b.amountCents || 0));
      if (!Number.isSafeInteger(amountCents) || amountCents < 500 || amountCents > 25000) {
        return json({ error: "Monto de recarga permitido: entre $5.00 y $250.00 USD." }, 400);
      }
      const form = new URLSearchParams();
      form.append("mode", "payment");
      form.append("success_url", "https://dashpilotauto.com/wallet-recargada");
      form.append("cancel_url", "https://dashpilotauto.com/wallet-cancelada");
      if (user.email) form.append("customer_email", String(user.email).toLowerCase());
      form.append("line_items[0][price_data][currency]", "usd");
      form.append("line_items[0][price_data][unit_amount]", String(amountCents));
      form.append("line_items[0][price_data][product_data][name]", `Recarga Wallet DashPilotAuto ($${(amountCents / 100).toFixed(2)})`);
      form.append("line_items[0][quantity]", "1");
      form.append("metadata[kind]", "wallet_topup");
      form.append("metadata[userId]", String(user.id));
      form.append("metadata[email]", String(user.email || ""));
      form.append("metadata[deviceId]", String(user.device_id || ""));
      form.append("metadata[expectedAmountCents]", String(amountCents));
      const resp = await fetch("https://api.stripe.com/v1/checkout/sessions", {
        method: "POST",
        headers: { "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`, "Content-Type": "application/x-www-form-urlencoded" },
        body: form.toString()
      });
      const session = await resp.json().catch(() => ({}));
      if (!resp.ok || !session.url) return json({ error: session.error?.message || "Error creando recarga Stripe." }, 500);
      return json({ ok: true, checkoutUrl: session.url, amountCents });
    }

    if (request.method === "GET" && url.pathname === "/store/catalog") {
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      const items = (await env.DB.prepare("SELECT * FROM dp_store_catalog_220 WHERE active = 1 ORDER BY sort_order ASC, id ASC").all()).results || [];
      let ownedKeys = [];
      let equippedTheme = "", equippedTitleFx = "";
      if (user) {
        const inv = (await env.DB.prepare("SELECT item_key FROM dp_user_inventory_220 WHERE user_id = ?").bind(user.id).all()).results || [];
        ownedKeys = inv.map(r => String(r.item_key));
        const acct = await ensureWalletAccount220(env.DB, user.id);
        equippedTheme = String(acct.equipped_theme || "");
        equippedTitleFx = String(acct.equipped_title_fx || "");
      }
      return json({ ok: true, items, ownedKeys, equippedTheme, equippedTitleFx });
    }

    if (request.method === "POST" && url.pathname === "/store/equip") {
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const b = await request.json().catch(() => ({}));
      const kind = b.kind === "title_effect" ? "title_effect" : "theme";
      const key = String(b.itemKey || "").trim().slice(0, 64);
      await ensureWalletAccount220(env.DB, user.id);
      if (key) {
        const owned = await env.DB.prepare("SELECT item_key FROM dp_user_inventory_220 WHERE user_id = ? AND item_key = ?").bind(user.id, key).first();
        if (!owned) return json({ error: "Debes adquirir este artículo en la Tienda primero." }, 403);
      }
      const col = kind === "title_effect" ? "equipped_title_fx" : "equipped_theme";
      await env.DB.prepare(`UPDATE dp_wallet_accounts_220 SET ${col} = ?, updated_at_ms = ? WHERE user_id = ?`).bind(key, Date.now(), user.id).run();
      return json({ ok: true, message: "Estilo equipado correctamente." });
    }

    if (request.method === "POST" && url.pathname === "/store/direct-checkout") {
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Inicia sesión para comprar con tarjeta." }, 401);
      if (!String(env.STRIPE_WEBHOOK_SECRET || "").startsWith("whsec_") || !env.STRIPE_SECRET_KEY) {
        return json({ error: "Pagos con tarjeta temporalmente no disponibles." }, 503);
      }
      const acct = await ensureWalletAccount220(env.DB, user.id);
      if (Number(acct.is_frozen || 0) === 1) return json({ error: "Tu Wallet está congelada." }, 403);
      const b = await request.json().catch(() => ({}));
      const itemKey = String(b.itemKey || "").trim();
      const item = await env.DB.prepare("SELECT * FROM dp_store_catalog_220 WHERE item_key = ? AND active = 1").bind(itemKey).first();
      if (!item || Number(item.price_usd_cents || 0) <= 0) return json({ error: "Artículo no disponible para pago con tarjeta." }, 404);
      const vipDiscPct = Math.min(15, Number(acct.vip_level || 0) * 3);
      const finalPrice = Math.max(50, Math.round(Number(item.price_usd_cents) * (100 - vipDiscPct) / 100));
      const form = new URLSearchParams();
      form.append("mode", "payment");
      form.append("success_url", "https://dashpilotauto.com/compra-exitosa");
      form.append("cancel_url", "https://dashpilotauto.com/compra-cancelada");
      if (user.email) form.append("customer_email", String(user.email).toLowerCase());
      form.append("line_items[0][price_data][currency]", "usd");
      form.append("line_items[0][price_data][unit_amount]", String(finalPrice));
      form.append("line_items[0][price_data][product_data][name]", `DashPilotAuto: ${item.title}`);
      form.append("line_items[0][quantity]", "1");
      form.append("metadata[kind]", "store_direct_buy");
      form.append("metadata[userId]", String(user.id));
      form.append("metadata[itemKey]", item.item_key);
      form.append("metadata[email]", String(user.email || ""));
      form.append("metadata[deviceId]", String(user.device_id || ""));
      form.append("metadata[expectedAmountCents]", String(finalPrice));
      const resp = await fetch("https://api.stripe.com/v1/checkout/sessions", {
        method: "POST",
        headers: { "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`, "Content-Type": "application/x-www-form-urlencoded" },
        body: form.toString()
      });
      const session = await resp.json().catch(() => ({}));
      if (!resp.ok || !session.url) return json({ error: session.error?.message || "Error abriendo Stripe." }, 500);
      return json({ ok: true, checkoutUrl: session.url, amountCents: finalPrice });
    }

    if (request.method === "POST" && url.pathname === "/wallet/buy") {
      if (!(await reserveAuthAttempt(request, env, "wallet_buy", 30))) return json({ error: "Demasiados intentos." }, 429);
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const acct = await ensureWalletAccount220(env.DB, user.id);
      if (Number(acct.is_frozen || 0) === 1) return json({ error: "Tu Wallet está congelada." }, 403);
      const b = await request.json().catch(() => ({}));
      const itemKey = String(b.itemKey || "").trim();
      const payWith = ["usd", "tokens", "diamonds"].includes(b.payWith) ? b.payWith : "usd";
      const item = await env.DB.prepare("SELECT * FROM dp_store_catalog_220 WHERE item_key = ? AND active = 1").bind(itemKey).first();
      if (!item) return json({ error: "Artículo no disponible en el catálogo." }, 404);

      const now = Date.now();
      const cfg = await getConfigMap(env);
      const pol = getWalletPolicy220(cfg);
      const seasonNumber = Number(cfg.season_number || 1);
      const vipDiscPct = Math.min(15, Number(acct.vip_level || 0) * 3);
      const txRef = `buy:${user.id}:${itemKey}:${now}:${crypto.randomUUID().slice(0, 8)}`;

      let chargedAsset = "usd_cents", chargedAmount = 0, cashbackTokens = 0;
      if (payWith === "usd") {
        const basePrice = Number(item.price_usd_cents || 0);
        if (basePrice <= 0) return json({ error: "Este artículo no acepta pago con saldo USD." }, 400);
        const finalPrice = Math.max(50, Math.round(basePrice * (100 - vipDiscPct) / 100));
        const usePromo = Math.min(Number(acct.promo_cents || 0), finalPrice);
        const useUsd = finalPrice - usePromo;
        const upd = await env.DB.prepare(
          "UPDATE dp_wallet_accounts_220 SET promo_cents = promo_cents - ?, usd_cents = usd_cents - ?, total_spent_cents = total_spent_cents + ?, vip_level = ?, updated_at_ms = ? WHERE user_id = ? AND is_frozen = 0 AND promo_cents >= ? AND usd_cents >= ?"
        ).bind(usePromo, useUsd, finalPrice, computeVipLevel220(Number(acct.total_spent_cents || 0) + finalPrice + Number(acct.total_topup_cents || 0)), now, user.id, usePromo, useUsd).run();
        if (upd.meta?.changes !== 1) return json({ error: `Saldo insuficiente. Necesitas $${(finalPrice / 100).toFixed(2)} en tu Wallet.` }, 400);
        chargedAsset = "usd_cents";
        chargedAmount = -finalPrice;
        cashbackTokens = Math.max(0, Math.round((finalPrice / 100) * Number(pol.cashbackPct || 0)));
      } else if (payWith === "tokens") {
        const costTok = Number(item.price_tokens || 0);
        if (costTok <= 0) return json({ error: "Este artículo no se puede comprar con DP Tokens." }, 400);
        const upd = await env.DB.prepare(
          "UPDATE dp_wallet_accounts_220 SET dp_tokens = dp_tokens - ?, updated_at_ms = ? WHERE user_id = ? AND is_frozen = 0 AND dp_tokens >= ?"
        ).bind(costTok, now, user.id, costTok).run();
        if (upd.meta?.changes !== 1) return json({ error: `Necesitas ${costTok} DP Tokens.` }, 400);
        chargedAsset = "dp_tokens";
        chargedAmount = -costTok;
      } else {
        const costDia = Number(item.price_diamonds || 0);
        if (costDia <= 0) return json({ error: "Este artículo no acepta diamantes." }, 400);
        const upd = await env.DB.prepare("UPDATE users SET diamonds = diamonds - ? WHERE id = ? AND diamonds >= ?").bind(costDia, user.id, costDia).run();
        if (upd.meta?.changes !== 1) return json({ error: `Necesitas ${costDia} diamantes.` }, 400);
        chargedAsset = "diamonds";
        chargedAmount = -costDia;
      }

      await env.DB.prepare(
        "INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'purchase', ?, ?, ?, ?)"
      ).bind(txRef, user.id, chargedAsset, chargedAmount, `Compra: ${item.title}`, now).run();

      if (cashbackTokens > 0) {
        await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET dp_tokens = dp_tokens + ?, updated_at_ms = ? WHERE user_id = ?").bind(cashbackTokens, now, user.id).run();
        await env.DB.prepare(
          "INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'cashback', 'dp_tokens', ?, ?, ?)"
        ).bind(`${txRef}:cb`, user.id, cashbackTokens, `Cashback compra ${item.title}`, now).run();
      }

      let payload = {};
      try { payload = JSON.parse(item.payload_json || "{}"); } catch (_) {}
      const granted = [];
      if (item.category === "dashpass" || payload.dashpassPro) {
        await env.DB.prepare(
          "INSERT OR REPLACE INTO dp_user_inventory_220 (user_id, item_key, category, source, acquired_at_ms) VALUES (?, ?, 'dashpass', 'wallet', ?)"
        ).bind(user.id, `dashpass_pro_s${seasonNumber}`, now).run();
        granted.push(`DashPass PRO Temp. ${seasonNumber}`);
      }
      if (item.category === "pass" || Number(payload.passesCount || 0) > 0 || (item.category === "bundle" && Number(payload.hours || 0) > 0)) {
        const cnt = Math.max(1, Math.min(10, Number(payload.passesCount || 1)));
        const hrs = Math.max(1, Number(payload.hours || 12));
        const tier = String(payload.tier || "pro");
        for (let i = 0; i < cnt; i++) {
          await env.DB.prepare(
            "INSERT INTO dp_user_passes_220 (user_id, pass_code, title, tier, duration_hours, status, source, created_at_ms) VALUES (?, ?, ?, ?, ?, 'stored', 'store', ?)"
          ).bind(user.id, item.item_key, `${hrs}h ${tier.toUpperCase()}`, tier, hrs, now).run();
        }
        granted.push(`${cnt}x Pase ${hrs}h ${tier.toUpperCase()} en Bóveda`);
      }
      const addTok = Number(payload.tokens || 0) + Number(payload.bonusTokens || 0);
      if (addTok > 0) {
        await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET dp_tokens = dp_tokens + ?, updated_at_ms = ? WHERE user_id = ?").bind(addTok, now, user.id).run();
        granted.push(`+${addTok} DP Tokens`);
      }
      if (["theme", "title_effect", "cosmetic"].includes(item.category)) {
        await env.DB.prepare(
          "INSERT OR REPLACE INTO dp_user_inventory_220 (user_id, item_key, category, source, acquired_at_ms) VALUES (?, ?, ?, 'store', ?)"
        ).bind(user.id, item.item_key, item.category, now).run();
        granted.push(item.title);
      }
      if (Array.isArray(payload.unlockKeys)) {
        for (const uk of payload.unlockKeys) {
          await env.DB.prepare(
            "INSERT OR IGNORE INTO dp_user_inventory_220 (user_id, item_key, category, source, acquired_at_ms) VALUES (?, ?, 'cosmetic', 'bundle', ?)"
          ).bind(user.id, String(uk), now).run();
        }
      }
      return json({
        ok: true,
        message: `¡Compra exitosa! ${granted.join(" · ") || item.title}${cashbackTokens > 0 ? ` (+${cashbackTokens} DP Tokens cashback)` : ""}`
      });
    }

    if (request.method === "POST" && url.pathname === "/wallet/activate-pass") {
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const b = await request.json().catch(() => ({}));
      const passId = Number(b.passId || 0);
      const now = Date.now();
      const pass = await env.DB.prepare("SELECT * FROM dp_user_passes_220 WHERE id = ? AND user_id = ? AND status = 'stored'").bind(passId, user.id).first();
      if (!pass) return json({ error: "Pase no disponible o ya activado." }, 404);
      const upd = await env.DB.prepare("UPDATE dp_user_passes_220 SET status = 'activated', activated_at_ms = ? WHERE id = ? AND user_id = ? AND status = 'stored'").bind(now, passId, user.id).run();
      if (upd.meta?.changes !== 1) return json({ error: "Este pase ya fue activado." }, 409);

      const newExp = Math.max(now, Number(user.expires_at_ms || 0)) + Number(pass.duration_hours || 12) * 3600000;
      const tier = String(pass.tier || "pro");
      await syncKvAndDb(env, { deviceId: user.device_id || "", email: user.email, tier, expiresAtMs: newExp, trialUsed: !!user.trial_used, isTrial: false, isBlocked: !!user.is_blocked });
      await env.DB.prepare(
        "INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'pass_activate', 'pro_hours', ?, ?, ?)"
      ).bind(`pass_act:${passId}:${now}`, user.id, Number(pass.duration_hours || 12), `Activado pase: ${pass.title}`, now).run();
      return json({ ok: true, expiresAtMs: newExp, message: `¡Pase ${pass.title} activado! (+${pass.duration_hours}h ${tier.toUpperCase()})` });
    }

    if (request.method === "GET" && url.pathname === "/wallet/recipient-preview") {
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const q = String(url.searchParams.get("q") || "").trim().replace(/^@/, "");
      if (q.length < 2) return json({ error: "Ingresa un @usuario o DP-XXXX." }, 400);
      const target = await env.DB.prepare(
        "SELECT id, username, name, rank_tier, user_level, is_verified FROM users WHERE is_blocked = 0 AND (UPPER(username) = ? OR LOWER(email) = ?) LIMIT 1"
      ).bind(q.toUpperCase(), q.toLowerCase()).first();
      if (!target) return json({ error: "Conductor no encontrado." }, 404);
      if (Number(target.id) === Number(user.id)) return json({ error: "No puedes transferirte a ti mismo." }, 400);
      return json({
        ok: true,
        recipient: {
          id: Number(target.id),
          username: String(target.username || ("DP-" + target.id)),
          name: String(target.name || "Driver"),
          rankTier: String(target.rank_tier || "Bronce"),
          userLevel: Number(target.user_level || 1),
          isVerified: Boolean(target.is_verified)
        }
      });
    }

    if (request.method === "POST" && url.pathname === "/wallet/transfer") {
      if (!(await reserveAuthAttempt(request, env, "wallet_p2p", 20))) return json({ error: "Demasiados envíos; espera unos minutos." }, 429);
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const cfg = await getConfigMap(env);
      const pol = getWalletPolicy220(cfg);
      const senderAcct = await ensureWalletAccount220(env.DB, user.id);
      if (Number(senderAcct.is_frozen || 0) === 1) return json({ error: "Tu Wallet está congelada." }, 403);

      const b = await request.json().catch(() => ({}));
      const pin = String(b.pin || "").trim();
      if (!senderAcct.pin_hash) return json({ error: "Configura tu PIN de Wallet (4–6 dígitos) antes de transferir." }, 400);
      if (!(await verifyPassword(pin, senderAcct.pin_hash))) return json({ error: "PIN de Wallet incorrecto." }, 401);

      const toRaw = String(b.toUsername || "").trim().replace(/^@/, "");
      const target = await env.DB.prepare(
        "SELECT id, username, email FROM users WHERE is_blocked = 0 AND (UPPER(username) = ? OR LOWER(email) = ?) LIMIT 1"
      ).bind(toRaw.toUpperCase(), toRaw.toLowerCase()).first();
      if (!target || Number(target.id) === Number(user.id)) return json({ error: "Destinatario inválido." }, 404);
      const targetAcct = await ensureWalletAccount220(env.DB, target.id);
      if (Number(targetAcct.is_frozen || 0) === 1) return json({ error: "La Wallet del destinatario no acepta transferencias." }, 403);

      const asset = String(b.asset || "dp_tokens");
      const now = Date.now();
      const note = String(b.note || "").trim().slice(0, 100);
      const baseRef = `p2p:${user.id}:${target.id}:${now}:${crypto.randomUUID().slice(0, 8)}`;

      if (asset === "pass") {
        if (!pol.p2pTokensEnabled) return json({ error: "Envío de pases temporalmente pausado." }, 403);
        const passId = Number(b.passId || 0);
        const pRow = await env.DB.prepare("SELECT * FROM dp_user_passes_220 WHERE id = ? AND user_id = ? AND status = 'stored'").bind(passId, user.id).first();
        if (!pRow) return json({ error: "Pase no disponible para transferir." }, 404);
        const upd = await env.DB.prepare("UPDATE dp_user_passes_220 SET user_id = ?, source = ? WHERE id = ? AND user_id = ? AND status = 'stored'")
          .bind(target.id, `gift_from:${user.username || user.id}`, passId, user.id).run();
        if (upd.meta?.changes !== 1) return json({ error: "No se pudo transferir el pase." }, 409);
        await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, ?, 'transfer_out', 'pass', -1, ?, ?)")
          .bind(`${baseRef}:out`, user.id, target.id, `Gift Pass (${pRow.title}) a ${target.username}${note ? ": " + note : ""}`, now).run();
        await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, ?, 'transfer_in', 'pass', 1, ?, ?)")
          .bind(`${baseRef}:in`, target.id, user.id, `Gift Pass (${pRow.title}) de ${user.username || user.id}${note ? ": " + note : ""}`, now).run();
        return json({ ok: true, message: `¡Gift Pass ${pRow.title} enviado a ${target.username}!` });
      }

      const amount = Math.round(Number(b.amount || 0));
      if (asset === "dp_tokens") {
        if (!pol.p2pTokensEnabled) return json({ error: "Transferencias de DP Tokens pausadas." }, 403);
        if (amount < 10 || amount > Number(pol.dailyTransferLimitTokens || 2000)) return json({ error: `Monto permitido: 10 a ${pol.dailyTransferLimitTokens || 2000} DP Tokens.` }, 400);
        const upd = await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET dp_tokens = dp_tokens - ?, updated_at_ms = ? WHERE user_id = ? AND is_frozen = 0 AND dp_tokens >= ?")
          .bind(amount, now, user.id, amount).run();
        if (upd.meta?.changes !== 1) return json({ error: "DP Tokens insuficientes." }, 400);
        await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET dp_tokens = dp_tokens + ?, updated_at_ms = ? WHERE user_id = ?").bind(amount, now, target.id).run();
        await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, ?, 'transfer_out', 'dp_tokens', ?, ?, ?)")
          .bind(`${baseRef}:out`, user.id, target.id, -amount, `Envío a ${target.username}${note ? ": " + note : ""}`, now).run();
        await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, ?, 'transfer_in', 'dp_tokens', ?, ?, ?)")
          .bind(`${baseRef}:in`, target.id, user.id, amount, `Recibido de ${user.username || user.id}${note ? ": " + note : ""}`, now).run();
        return json({ ok: true, message: `Enviaste ${amount} DP Tokens a ${target.username}.` });
      }

      if (asset === "usd_cents") {
        if (!pol.p2pUsdEnabled) return json({ error: "Las transferencias P2P de saldo USD están desactivadas por política actual (puedes enviar DP Tokens o Gift Passes)." }, 403);
        if (amount < 100 || amount > Number(pol.dailyTransferLimitUsdCents || 5000)) {
          return json({ error: `Monto permitido: $1.00 a $${(Number(pol.dailyTransferLimitUsdCents || 5000) / 100).toFixed(2)}.` }, 400);
        }
        const dayRow = await env.DB.prepare(
          "SELECT COALESCE(SUM(ABS(amount)), 0) AS s FROM dp_wallet_tx_220 WHERE user_id = ? AND kind = 'transfer_out' AND asset = 'usd_cents' AND created_at_ms >= ?"
        ).bind(user.id, now - 86400000).first();
        if (Number(dayRow?.s || 0) + amount > Number(pol.dailyTransferLimitUsdCents || 5000)) {
          return json({ error: "Has alcanzado tu límite diario de envíos USD." }, 429);
        }
        const upd = await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET usd_cents = usd_cents - ?, updated_at_ms = ? WHERE user_id = ? AND is_frozen = 0 AND usd_cents >= ?")
          .bind(amount, now, user.id, amount).run();
        if (upd.meta?.changes !== 1) return json({ error: "Saldo USD insuficiente." }, 400);
        await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET usd_cents = usd_cents + ?, updated_at_ms = ? WHERE user_id = ?").bind(amount, now, target.id).run();
        await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, ?, 'transfer_out', 'usd_cents', ?, ?, ?)")
          .bind(`${baseRef}:out`, user.id, target.id, -amount, `Transferencia a ${target.username}${note ? ": " + note : ""}`, now).run();
        await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, ?, 'transfer_in', 'usd_cents', ?, ?, ?)")
          .bind(`${baseRef}:in`, target.id, user.id, amount, `Transferencia de ${user.username || user.id}${note ? ": " + note : ""}`, now).run();
        return json({ ok: true, message: `Transferiste $${(amount / 100).toFixed(2)} a ${target.username}.` });
      }
      return json({ error: "Activo de transferencia inválido." }, 400);
    }

    if (request.method === "POST" && url.pathname === "/wallet/redeem-gift") {
      if (!(await reserveAuthAttempt(request, env, "gift_redeem", 20))) return json({ error: "Demasiados intentos." }, 429);
      await ensureWalletSchema220(env.DB);
      const user = await sessionUser(request, env);
      if (!user) return json({ error: "Sesión requerida." }, 401);
      const b = await request.json().catch(() => ({}));
      const code = String(b.code || "").trim().toUpperCase();
      if (!code) return json({ error: "Ingresa un código de regalo." }, 400);
      const now = Date.now();
      const drop = await env.DB.prepare("SELECT * FROM dp_gift_drops_220 WHERE UPPER(code) = ? AND active = 1").bind(code).first();
      if (!drop) return json({ error: "Código de regalo no encontrado o inactivo." }, 404);
      if (Number(drop.expires_at_ms || 0) > 0 && Number(drop.expires_at_ms) < now) return json({ error: "Este código de regalo expiró." }, 400);
      if (Number(drop.claimed_count || 0) >= Number(drop.max_claims || 1)) return json({ error: "Este código ya alcanzó todos sus cupos." }, 409);

      const claimIns = await env.DB.prepare("INSERT OR IGNORE INTO dp_gift_claims_220 (drop_id, user_id, claimed_at_ms) VALUES (?, ?, ?)").bind(drop.id, user.id, now).run();
      if (claimIns.meta?.changes !== 1) return json({ error: "Ya canjeaste este código de regalo." }, 409);
      const slotUpd = await env.DB.prepare("UPDATE dp_gift_drops_220 SET claimed_count = claimed_count + 1 WHERE id = ? AND claimed_count < max_claims").bind(drop.id).run();
      if (slotUpd.meta?.changes !== 1) {
        await env.DB.prepare("DELETE FROM dp_gift_claims_220 WHERE drop_id = ? AND user_id = ?").bind(drop.id, user.id).run();
        return json({ error: "Cupos agotados." }, 409);
      }

      await ensureWalletAccount220(env.DB, user.id);
      const val = Number(drop.reward_value || 0);
      let label = drop.title;
      if (drop.reward_type === "dp_tokens") {
        await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET dp_tokens = dp_tokens + ?, updated_at_ms = ? WHERE user_id = ?").bind(val, now, user.id).run();
        label = `+${val} DP Tokens`;
      } else if (drop.reward_type === "promo_cents") {
        await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET promo_cents = promo_cents + ?, updated_at_ms = ? WHERE user_id = ?").bind(val, now, user.id).run();
        label = `+$${(val / 100).toFixed(2)} bono Wallet`;
      } else if (drop.reward_type === "pass_hours") {
        await env.DB.prepare(
          "INSERT INTO dp_user_passes_220 (user_id, pass_code, title, tier, duration_hours, status, source, created_at_ms) VALUES (?, ?, ?, ?, ?, 'stored', 'gift_drop', ?)"
        ).bind(user.id, `gift_${drop.code}`, `${val}h ${String(drop.reward_tier || "pro").toUpperCase()}`, String(drop.reward_tier || "pro"), val, now).run();
        label = `Pase ${val}h ${String(drop.reward_tier || "pro").toUpperCase()} guardado en tu Bóveda`;
      } else if (drop.reward_type === "diamonds") {
        await env.DB.prepare("UPDATE users SET diamonds = COALESCE(diamonds,0) + ? WHERE id = ?").bind(val, user.id).run();
        label = `+${val} 💎 Diamantes`;
      }
      await env.DB.prepare(
        "INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'gift_claim', ?, ?, ?, ?)"
      ).bind(`gift:${drop.id}:${user.id}`, user.id, drop.reward_type, val, `Canje código ${drop.code}: ${drop.title}`, now).run();
      return json({ ok: true, message: `🎁 ¡Regalo canjeado! ${label}` });
    }

    if (request.method === "POST" && url.pathname === "/security-alert") {
      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      if(!(await reserveAuthAttempt(request,env,"security-alert",60)))return json({error:"Límite temporal"},429);
      await ensureSecuritySchema(env.DB);
      const b=await request.json().catch(()=>({}));
      await env.DB.prepare("INSERT INTO security_alerts(user_id,device_id,alert_type,severity,details,resolved,created_at) VALUES(?,?,?,?,?,0,?)")
        .bind(String(user.id),String(user.device_id||""),String(b.alertType||"CLIENT_REPORT").slice(0,64),"INFO",String(b.details||"").slice(0,500),Date.now()).run();
      return json({ok:true,reviewRequired:true});
    }
    // Block 16: durable, account-scoped, idempotent operational counters (not financial rewards).
    if (request.method === "POST" && url.pathname === "/telemetry/operations") {
      const user = await sessionUser(request, env);
      if (!user) return json({error:"Sesión requerida"},401);
      const raw = await request.text();
      if (raw.length > 4096) return json({error:"Evento demasiado grande"},413);
      let body;
      try { body = JSON.parse(raw); } catch (_) { return json({error:"Evento inválido"},400); }
      const id = body?.eventId;
      const counts = ["accept","reject","nav","msg"].map(k => body?.[k]);
      if (typeof id !== "string" || !/^[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}$/i.test(id) ||
          !counts.every(v => Number.isSafeInteger(v) && v >= 0 && v <= 1000) || !counts.some(v=>v>0))
        return json({error:"Evento inválido"},400);
      const fingerprint = JSON.stringify(counts);
      await env.DB.prepare("CREATE TABLE IF NOT EXISTS dp_operation_receipts (user_id INTEGER NOT NULL,event_id TEXT NOT NULL,fingerprint TEXT NOT NULL,nonce TEXT NOT NULL,created_at_ms INTEGER NOT NULL,PRIMARY KEY(user_id,event_id))").run();
      const previous = await env.DB.prepare("SELECT fingerprint FROM dp_operation_receipts WHERE user_id=? AND event_id=?").bind(user.id,id).first();
      if (previous) return previous.fingerprint === fingerprint ? json({ok:true,eventId:id,replayed:true}) : json({error:"Identificador en conflicto"},409);
      if (!(await reserveAuthAttempt(request,env,"operation-events",120))) return json({error:"Límite temporal"},429);
      const nonce = crypto.randomUUID(), now = Date.now();
      await env.DB.batch([
        env.DB.prepare("INSERT OR IGNORE INTO dp_operation_receipts(user_id,event_id,fingerprint,nonce,created_at_ms) SELECT id,?,?,?,? FROM users WHERE id=? AND session_token=? AND is_blocked=0 AND COALESCE(blocked_until_ms,0)<=?")
          .bind(id,fingerprint,nonce,now,user.id,user.session_token,now),
        env.DB.prepare("UPDATE users SET autoclick_accept=COALESCE(autoclick_accept,0)+?,autoclick_reject=COALESCE(autoclick_reject,0)+?,autoclick_nav=COALESCE(autoclick_nav,0)+?,autoclick_msg=COALESCE(autoclick_msg,0)+? WHERE id=? AND EXISTS(SELECT 1 FROM dp_operation_receipts WHERE user_id=? AND event_id=? AND nonce=?)")
          .bind(...counts,user.id,user.id,id,nonce)
      ]);
      const receipt = await env.DB.prepare("SELECT fingerprint FROM dp_operation_receipts WHERE user_id=? AND event_id=?").bind(user.id,id).first();
      if (!receipt) return json({error:"Sesión cambió"},401);
      if (receipt.fingerprint !== fingerprint) return json({error:"Identificador en conflicto"},409);
      return json({ok:true,eventId:id});
    }

    if (request.method === "POST" && url.pathname === "/sync-stats") {
      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      const body=await request.json();
      if(!compatibleIdentity(user,body))return json({error:"Cuenta no coincide"},403);
      const {deltaEarnings=0,deltaOrders=0,deltaXp=0,deltaDiamonds=0}=body;
      if(!Number.isFinite(deltaEarnings)||deltaEarnings<0||deltaEarnings>500||
         !Number.isSafeInteger(deltaOrders)||deltaOrders<1||deltaOrders>5||
         !Number.isSafeInteger(deltaXp)||deltaXp<0||deltaXp>250*deltaOrders||
         !Number.isSafeInteger(deltaDiamonds)||deltaDiamonds<0||deltaDiamonds>5*deltaOrders)
        return json({error:"Estadísticas fuera de rango"},400);
      if(!(await reserveAuthAttempt(request,env,"sync-stats",80)))return json({error:"Límite temporal"},429);
      const earnings=Number(user.total_earnings||0)+deltaEarnings,orders=Number(user.accepted_orders||0)+deltaOrders;
      const xp=Number(user.xp_points||0)+deltaXp,diamonds=Number(user.diamonds||0)+deltaDiamonds,prog=computeProgressionFromXp(xp);
      const r=await env.DB.prepare("UPDATE users SET total_earnings=?,accepted_orders=?,xp_points=?,user_level=?,diamonds=?,rank_tier=? WHERE id=? AND session_token=? AND is_blocked=0 AND total_earnings=? AND accepted_orders=? AND xp_points=? AND diamonds=?")
        .bind(earnings,orders,xp,prog.level,diamonds,prog.rankTier,user.id,user.session_token,user.total_earnings||0,user.accepted_orders||0,user.xp_points||0,user.diamonds||0).run();
      if(r.meta?.changes!==1)return json({error:"Perfil cambió; vuelve a sincronizar."},409);
      return json({ok:true,totalEarnings:earnings,acceptedOrders:orders,xpPoints:xp,userLevel:prog.level,diamonds,rankTier:prog.rankTier,selfReported:true});
    }

    // Sincronización en tiempo real del perfil desde Admin hacia la App
    if (request.method === "GET" && url.pathname === "/sync-profile") {
      await ensureSecuritySchema(env.DB);
      const hbUser = url.searchParams.get("userId") || "";
      if (hbUser) {
        // heartbeat movido después de resolver user.id
      }
      const username = (url.searchParams.get("username") || "").trim();
      const email = (url.searchParams.get("email") || "").trim().toLowerCase();
      const deviceId = (url.searchParams.get("deviceId") || "").trim();
      const clientToken = sessionHeader(request) || (url.searchParams.get("sessionToken") || "").trim();
      const user = username
        ? await env.DB.prepare("SELECT * FROM users WHERE UPPER(username) = ?").bind(username.toUpperCase()).first()
        : email
          ? await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email).first()
          : await env.DB.prepare("SELECT * FROM users WHERE device_id = ?").bind(deviceId).first();
      if (!user) return json({ ok: false, deleted: true, error: "Cuenta no encontrada" }, 404);

      if (!user.session_token || !clientToken || user.session_token !== clientToken) {
        return json({ ok: false, sessionReplaced: true, error: "Tu cuenta se abrió en otro dispositivo." }, 401);
      }
      const tempBlocked = Number(user.blocked_until_ms || 0) > Date.now();
      const isMainAdmin = user.role === "admin";
      try {
        const nowMs = Date.now();
        const prevSeen = Number(user.last_seen_ms || 0);
        const prevStart = Number(user.session_started_ms || 0);
        const gapMs = prevSeen > 0 ? (nowMs - prevSeen) : 999999;
        const isNewSession = (prevSeen <= 0 || gapMs > 120000);
        const sessStart = isNewSession ? nowMs : (prevStart > 0 ? prevStart : prevSeen);
        const sessDur = isNewSession ? 0 : Math.max(0, nowMs - sessStart);
        const todayStr = new Date(nowMs).toISOString().slice(0, 10);
        const prevDaily = (user.daily_online_day === todayStr) ? Number(user.daily_online_ms || 0) : 0;
        const deltaOnline = isNewSession ? 0 : Math.min(gapMs, 60000);
        const nextDaily = prevDaily + deltaOnline;
        const appVer = (url.searchParams.get("appVersion") || user.app_version || "").trim().slice(0, 32);
        const devModel = (url.searchParams.get("deviceModel") || user.device_model || "").trim().slice(0, 64);
        const dAcc = Math.max(0, parseInt(url.searchParams.get("dAccept") || "0", 10) || 0);
        const dRej = Math.max(0, parseInt(url.searchParams.get("dReject") || "0", 10) || 0);
        const dNav = Math.max(0, parseInt(url.searchParams.get("dNav") || "0", 10) || 0);
        const dMsg = Math.max(0, parseInt(url.searchParams.get("dMsg") || "0", 10) || 0);
        await env.DB.prepare(
          `UPDATE users SET last_seen_ms=?, session_started_ms=?, session_duration_ms=?, daily_online_ms=?, daily_online_day=?, app_version=?, device_model=?, autoclick_accept=COALESCE(autoclick_accept,0)+?, autoclick_reject=COALESCE(autoclick_reject,0)+?, autoclick_nav=COALESCE(autoclick_nav,0)+?, autoclick_msg=COALESCE(autoclick_msg,0)+? WHERE id=?`
        ).bind(nowMs, sessStart, sessDur, nextDaily, todayStr, appVer, devModel, dAcc, dRej, dNav, dMsg, user.id).run();
      } catch (_) {}
      const active = !user.is_blocked && !tempBlocked && (isMainAdmin || Number(user.expires_at_ms || 0) > Date.now());
      const retentionOffer = await evaluateChurnRetentionOffer(env, user, Number(user.last_seen_ms || 0), active);
      return json({
        ok: true,
        username: user.username || `DP-${String(user.id).padStart(4, "0")}`,
        email: user.email,
        name: user.name || "",
        phone: user.phone || "",
        role: user.role || "user",
        referralCode: user.referral_code || "",
        referralCount: user.referral_count || 0,
        totalEarnings: Number(user.total_earnings || 0),
        acceptedOrders: Number(user.accepted_orders || 0),
        xpPoints: Number(user.xp_points || 0),
        userLevel: Number(user.user_level || 1),
        diamonds: Number(user.diamonds || 0),
        rankTier: user.rank_tier || "Bronce",
        tier: active ? (isMainAdmin ? "elite" : user.tier) : "none",
        expiresAtMs: isMainAdmin ? 0 : Number(user.expires_at_ms || 0),
        isVerified: Boolean(user.is_verified),
        isBlocked: Boolean(user.is_blocked),
        blockedUntilMs: Number(user.blocked_until_ms || 0),
        active,
        retentionOffer
      });
    }

    // Registro con ID de usuario (username)
    if (request.method === "POST" && url.pathname === "/register") {
      if(!(await reserveAuthAttempt(request,env,"register",12)))return json({error:"Demasiados intentos; inténtalo más tarde."},429);
      const { username = "", email, password, name = "", phone = "", deviceId = "", referralCode = "", versionCode = 0 } = await request.json();
      const policy=await getConfigMap(env);
      if(policy.maintenance_mode==="1")return json({error:"Mantenimiento temporal."},503);
      if(Number(policy.minimum_version_code||0)>0 && (!Number.isSafeInteger(Number(versionCode)) || Number(versionCode)<Number(policy.minimum_version_code)))return json({error:"Actualiza DashPilotAuto."},426);
      const cleanEmail = (email || "").trim().toLowerCase();
      const cleanPhone = (phone || "").replace(/[^0-9+]/g, "");
      const phoneDigits = cleanPhone.replace(/[^0-9]/g, "");
      const cleanUser = (username.trim() || generateUsername()).toUpperCase();
      const emailOk = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail);
      const passOk = password && password.length >= 8 && /[A-Z]/.test(password) && /[0-9]/.test(password);

      if (!emailOk) return json({ error: "Ingresa un correo electrónico válido." }, 400);
      if (phoneDigits.length < 10) return json({ error: "Ingresa un número de teléfono válido (mínimo 10 dígitos)." }, 400);
      if (!passOk) return json({ error: "La contraseña debe tener mínimo 8 caracteres, 1 mayúscula y 1 número." }, 400);

      const exists = await env.DB.prepare(
        "SELECT id, email, phone, username FROM users WHERE email = ? OR UPPER(username) = ? OR (phone != '' AND phone = ?)"
      ).bind(cleanEmail, cleanUser, cleanPhone).first();
      if (exists) {
        if (exists.email === cleanEmail) return json({ error: "Ese correo ya está registrado en otra cuenta." }, 409);
        if ((exists.username || "").toUpperCase() === cleanUser) return json({ error: "Ese ID de usuario ya existe." }, 409);
        return json({ error: "Ese número de teléfono ya está registrado en otra cuenta." }, 409);
      }

      const passHash = await hashPassword(password);
      const myCode = generateReferralCode(cleanUser);
      const sessionToken = generateSessionToken();
      const cleanRef = referralCode.trim().toUpperCase();
      let initialExpires = 0, initialTier = "none", usedRef = "";

      if (cleanRef) {
        const inviter = await env.DB.prepare("SELECT * FROM users WHERE referral_code = ?").bind(cleanRef).first();
        if (inviter && inviter.email !== cleanEmail) {
          usedRef = cleanRef;
          const cfg = await getConfigMap(env);
          const rewardMs = Math.max(1, Number(cfg.referral_reward_hours || 24)) * 3600000;
          const newRefCount = Number(inviter.referral_count || 0) + 1;
          let milestoneMs = 0;
          if (newRefCount === 5) milestoneMs = 168 * 3600000;      // +1 semana al llegar a 5
          else if (newRefCount === 10) milestoneMs = 720 * 3600000; // +1 mes al llegar a 10
          const invNewExp = Math.max(Date.now(), Number(inviter.expires_at_ms || 0)) + rewardMs + milestoneMs;
          const invTier = inviter.tier && inviter.tier !== "none" ? inviter.tier : "pro";
          await env.DB.prepare("UPDATE users SET referral_count = ?, xp_points = xp_points + 150, diamonds = diamonds + 50 WHERE id = ?").bind(newRefCount, inviter.id).run();
          await syncKvAndDb(env, { deviceId: inviter.device_id, email: inviter.email, tier: invTier, expiresAtMs: invNewExp, trialUsed: !!inviter.trial_used, isTrial: false, isBlocked: !!inviter.is_blocked });
          initialExpires = Date.now() + rewardMs;
          initialTier = "pro";
        }
      }

      await env.DB.prepare(
        `INSERT INTO users (username, email, password_hash, name, phone, device_id, tier, expires_at_ms, referral_code, referred_by, rank_tier, user_level, diamonds, role, created_at_ms)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Bronce', 1, 0, 'user', ?)`
      ).bind(cleanUser, cleanEmail, passHash, name.trim(), cleanPhone, deviceId.trim(), initialTier, initialExpires, myCode, usedRef, Date.now()).run();

      if (deviceId.trim()) {
        const cleanDev = deviceId.trim();
        if (initialExpires > 0) {
          await syncKvAndDb(env, { deviceId: cleanDev, email: cleanEmail, tier: initialTier, expiresAtMs: initialExpires, trialUsed: false, isTrial: false, isBlocked: false });
        } else {
          const prevKv = (await env.LICENSES_KV.get(`dev:${cleanDev}`, { type: "json" })) || {};
          await env.LICENSES_KV.put(`dev:${cleanDev}`, JSON.stringify({
            tier: "none",
            expiresAtMs: 0,
            trialUsed: !!prevKv.trialUsed,
            isTrial: false,
            blocked: false,
            blockedUntilMs: 0
          }));
        }
      }

      await env.DB.prepare("UPDATE users SET session_token = ? WHERE email = ?").bind(sessionToken, cleanEmail).run();
      return json({
        ok: true, username: cleanUser, email: cleanEmail, sessionToken, isVerified: false, name: name.trim(), deviceId: deviceId.trim(),
        referralCode: myCode, referredApplied: Boolean(usedRef), expiresAtMs: initialExpires, role: "user", rankTier: "Bronce", userLevel: 1, diamonds: 0
      });
    }


    // Solicitar código OTP de recuperación de contraseña (válido 15 min)
    if (request.method === "POST" && url.pathname === "/request-reset") {
      if(!(await reserveAuthAttempt(request,env,"request-reset",8)))return json({error:"Demasiados intentos; inténtalo más tarde."},429);
      const { identifier = "" } = (await request.json().catch(() => null)) ?? {};
      if (typeof identifier !== "string" || identifier.length > 320) return json({error:"Identificador inválido"},400);
      const key = identifier.trim();
      if (!key) return json({ error: "Ingresa tu ID de usuario o correo." }, 400);
      const user = await env.DB.prepare(
        "SELECT id FROM users WHERE LOWER(email) = ? OR UPPER(username) = ?"
      ).bind(key.toLowerCase(), key.toUpperCase()).first();
      if (user) {
        const now = Date.now();
        await env.DB.prepare(
          "UPDATE users SET reset_code = ?, reset_expires_ms = ? WHERE id = ? AND (COALESCE(reset_expires_ms,0)<=? OR COALESCE(reset_code,'')='')"
        ).bind(generateOtpCode(),now+900000,user.id,now).run();
      }
      return json({ok:true,message:"Si la cuenta existe, solicita el código vigente por WhatsApp a soporte tras verificar tu identidad. Repetir la solicitud no extiende su vigencia."});
    }

    // Confirmar código OTP y cambiar contraseña
    if (request.method === "POST" && url.pathname === "/confirm-reset") {
      if(!(await reserveAuthAttempt(request,env,"confirm-reset",12)))return json({error:"Demasiados intentos; inténtalo más tarde."},429);
      const { identifier = "", code = "", newPassword = "" } = (await request.json().catch(() => null)) ?? {};
      if (![identifier,code,newPassword].every(v=>typeof v==="string") || identifier.length>320)
        return json({error:"Datos inválidos"},400);
      const key = identifier.trim();
      const cleanCode = code.trim();
      const passOk = newPassword && newPassword.length >= 8 && /[A-Z]/.test(newPassword) && /[0-9]/.test(newPassword);
      if (!key || !/^[0-9]{6}$/.test(cleanCode)) return json({ error: "Ingresa tu ID/correo y el código de 6 dígitos." }, 400);
      if (!passOk) return json({ error: "Nueva contraseña: mínimo 8 caracteres, 1 mayúscula y 1 número." }, 400);

      const user = await env.DB.prepare(
        "SELECT * FROM users WHERE LOWER(email) = ? OR UPPER(username) = ?"
      ).bind(key.toLowerCase(), key.toUpperCase()).first();
      if (!user || !user.reset_code || user.reset_code !== cleanCode || Number(user.reset_expires_ms || 0) <= Date.now()) {
        return json({ error: "Código inválido o expirado. Solicita uno nuevo." }, 400);
      }

      const newHash = await hashPassword(newPassword);
      const newToken = generateSessionToken();
      const reset=await env.DB.prepare(
        "UPDATE users SET password_hash = ?, reset_code = '', reset_expires_ms = 0, session_token = ? WHERE id = ? AND reset_code=? AND reset_expires_ms>?"
      ).bind(newHash, newToken, user.id,cleanCode,Date.now()).run();
      if(reset.meta?.changes!==1)return json({error:"Código vencido o ya utilizado."},409);
      await accountEvent(env,user.id,"Contraseña recuperada");
      return json({ ok: true, message: "Contraseña actualizada. Ya puedes iniciar sesión." });
    }


    // Fase 5: Editar perfil del usuario (nombre, teléfono único y contraseña)
    if (request.method === "POST" && url.pathname === "/update-profile") {
      if(!(await reserveAuthAttempt(request,env,"update-profile",20)))return json({error:"Demasiados intentos; inténtalo más tarde."},429);
      const { username = "", email = "", name = "", phone = "", currentPassword = "", newPassword = "" } = await request.json();
      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      if(!compatibleIdentity(user,{email,username}))return json({error:"Cuenta no coincide"},403);

      if (!currentPassword || !(await verifyPassword(currentPassword,user.password_hash))) return json({ error: "La contraseña actual es incorrecta o falta." }, 401);
      if (user.is_blocked || Number(user.blocked_until_ms || 0) > Date.now()) return json({ error: "Cuenta suspendida." }, 403);
      const cleanName = name.trim();
      const cleanPhone = phone.replace(/[^0-9+]/g, "");
      const phoneDigits = cleanPhone.replace(/[^0-9]/g, "");
      if (cleanPhone && phoneDigits.length < 10) {
        return json({ error: "El teléfono debe tener al menos 10 dígitos." }, 400);
      }
      if (cleanPhone && cleanPhone !== (user.phone || "")) {
        const dup = await env.DB.prepare("SELECT id FROM users WHERE phone = ? AND id != ?").bind(cleanPhone, user.id).first();
        if (dup) return json({ error: "Ese número de teléfono ya pertenece a otra cuenta." }, 409);
      }

      let passHash = user.password_hash;
      if (newPassword) {
        const passOk = newPassword.length >= 8 && /[A-Z]/.test(newPassword) && /[0-9]/.test(newPassword);
        if (!passOk) return json({ error: "Nueva contraseña: mínimo 8 caracteres, 1 mayúscula y 1 número." }, 400);
        passHash = await hashPassword(newPassword);
      }

      const change=await env.DB.prepare(
        "UPDATE users SET name = ?, phone = ?, password_hash = ? WHERE id = ? AND password_hash=? AND is_blocked=0"
      ).bind(cleanName || user.name || "", cleanPhone || user.phone || "", passHash, user.id,user.password_hash).run();
      if(change.meta?.changes!==1)return json({error:"Cuenta modificada; vuelve a intentarlo."},409);

      await accountEvent(env,user.id,"Perfil actualizado");
      return json({ ok: true, name: cleanName || user.name || "", phone: cleanPhone || user.phone || "", message: "Perfil actualizado correctamente." });
    }

    // Login por ID de Usuario O Correo
    if (request.method === "POST" && url.pathname === "/login") {
      if(!(await reserveAuthAttempt(request,env,"login",30)))return json({error:"Demasiados intentos; inténtalo más tarde."},429);
      const { identifier = "", email = "", password, deviceId = "", versionCode = 0, secondFactor = "" } = await request.json();
      const policy = await getConfigMap(env);
      if (policy.maintenance_mode === "1") return json({error:"Mantenimiento temporal. Intenta más tarde."},503);
      if (Number(policy.minimum_version_code || 0) > 0 && (!Number.isSafeInteger(Number(versionCode)) || Number(versionCode) < Number(policy.minimum_version_code))) return json({error:"Actualiza DashPilotAuto antes de iniciar sesión."},426);
      const loginKey = (identifier || email || "").trim();
      if (!loginKey || !password || typeof password!=="string" || password.length>1024 || typeof deviceId!=="string" || deviceId.length>256) return json({ error: "Credenciales inválidas." }, 400);

      const user = await env.DB.prepare(
        "SELECT * FROM users WHERE LOWER(email) = ? OR UPPER(username) = ?"
      ).bind(loginKey.toLowerCase(), loginKey.toUpperCase()).first();

      if (!user) return json({ error: "Usuario no encontrado." }, 401);
      if (user.is_blocked) return json({ error: "Tu cuenta está suspendida permanentemente. Contacta soporte." }, 403);
      if (Number(user.blocked_until_ms || 0) > Date.now()) {
        const mins = Math.ceil((Number(user.blocked_until_ms) - Date.now()) / 60000);
        return json({ error: `Tu cuenta está bloqueada temporalmente (${mins} min restantes).` }, 403);
      }

      if (!(await verifyPassword(password,user.password_hash))) return json({ error: "Contraseña incorrecta." }, 401);
      await ensureTotp(env.DB);
      const factor = await env.DB.prepare("SELECT * FROM dp_totp WHERE user_id=? AND active=1").bind(user.id).first();
      if (factor) {
        if (!secondFactor) return json({error:"Introduce el código de autenticación o recuperación.",requiresSecondFactor:true},401);
        const check=await checkTotp(env,factor,user.id,secondFactor,true);
        if(!check.ok) return json({error:"Código inválido, repetido o límite temporal alcanzado.",requiresSecondFactor:true},401);
        if(check.recovery) await accountEvent(env,user.id,"Recuperación de segundo factor utilizada; protección desactivada");
      }

      let myCode = user.referral_code;
      let myUsername = user.username;
      if (!myUsername) {
        myUsername = `DP-${String(user.id).padStart(4, "0")}`;
        await env.DB.prepare("UPDATE users SET username = ? WHERE id = ?").bind(myUsername, user.id).run();
      }
      if (!myCode) {
        myCode = generateReferralCode(myUsername);
        await env.DB.prepare("UPDATE users SET referral_code = ? WHERE id = ?").bind(myCode, user.id).run();
      }
      const loginToken = generateSessionToken();
      // Compare-and-swap: never restore a password changed concurrently.
      const migrated=/^[a-f0-9]{64}$/.test(user.password_hash) ? await hashPassword(password) : user.password_hash;
      const sessionWrite=await env.DB.prepare("UPDATE users SET session_token = ?, password_hash=?,device_id=? WHERE id=? AND password_hash=? AND is_blocked=0 AND COALESCE(blocked_until_ms,0)<=?").bind(loginToken,migrated,deviceId||user.device_id,user.id,user.password_hash,Date.now()).run();
      if(sessionWrite.meta?.changes!==1)return json({error:"Cuenta modificada; vuelve a iniciar sesión."},409);
      try { await rememberDevice(env,user,deviceId||user.device_id); } catch (_) {}
      await accountEvent(env,user.id,deviceId && deviceId !== user.device_id ? "Inicio en otro dispositivo" : "Inicio de sesión");
      if (deviceId && user.device_id && deviceId !== user.device_id) {
        try {
          await ensureSecuritySchema(env.DB);
          await env.DB.prepare("INSERT INTO security_alerts(user_id,device_id,alert_type,severity,details,created_at) VALUES(?,?,?,?,?,?)").bind(String(user.id),String(deviceId),"DEVICE_CHANGED","INFO","Inicio en un dispositivo diferente",Date.now()).run();
        } catch (_) {}
      }
      const isMainAdmin = user.role === "admin";
      const active = isMainAdmin || Number(user.expires_at_ms || 0) > Date.now();
      const cleanDev = String(deviceId || user.device_id || "").trim();
      if (cleanDev) {
        const prevKv = (await env.LICENSES_KV.get(`dev:${cleanDev}`, { type: "json" })) || {};
        await env.LICENSES_KV.put(`dev:${cleanDev}`, JSON.stringify({
          tier: active ? (isMainAdmin ? "elite" : (user.tier || "pro")) : "none",
          expiresAtMs: isMainAdmin ? (Date.now() + 3650 * 86400000) : (active ? Number(user.expires_at_ms || 0) : 0),
          trialUsed: Boolean(prevKv.trialUsed || user.trial_used),
          isTrial: false,
          blocked: false,
          blockedUntilMs: 0
        }));
      }
      return json({
        ok: true, username: myUsername, email: user.email, name: user.name, role: user.role || "user", sessionToken: loginToken, isVerified: Boolean(user.is_verified),
        referralCode: myCode, referralCount: user.referral_count || 0,
        totalEarnings: user.total_earnings || 0, acceptedOrders: user.accepted_orders || 0,
        xpPoints: user.xp_points || 0, userLevel: user.user_level || 1, diamonds: user.diamonds || 0,
        rankTier: user.rank_tier || "Bronce", tier: active ? (isMainAdmin ? "elite" : user.tier) : "none",
        expiresAtMs: isMainAdmin ? 0 : user.expires_at_ms, active
      });
    }

    if (request.method === "GET" && url.pathname === "/license-status") {
      const deviceId = url.searchParams.get("deviceId");
      if (!deviceId) return json({ error: "Falta deviceId" }, 400);
      if(sessionHeader(request)){
        const user=await sessionUser(request,env);
        if(!user||String(user.device_id||"")!==deviceId)return json({error:"Sesión o dispositivo no coinciden"},401);
        let record=null;try{record=await env.LICENSES_KV.get(`dev:${deviceId}`,{type:"json"});}catch(_){}
        return json(await accountTrialInfo(env,user,deviceId,record));
      }
      const record = await env.LICENSES_KV.get(`dev:${deviceId}`, { type: "json" });
      if (!record || record.blocked || Number(record.blockedUntilMs || 0) > Date.now()) {
        return json({ active: false, tier: "none", expiresAtMs: 0, trialUsed: !!record?.trialUsed, isTrial: false });
      }
      const active = record.expiresAtMs > Date.now();
      return json({
        active, tier: active ? record.tier : "none", expiresAtMs: record.expiresAtMs,
        trialUsed: !!record.trialUsed, isTrial: !!record.isTrial
      });
    }

    if (request.method === "POST" && url.pathname === "/start-trial") {
      const { deviceId } = await request.json().catch(()=>({}));
      if (typeof deviceId!=="string" || !deviceId || deviceId==="unknown-device" || deviceId.length>256) return json({error:"Dispositivo no identificado"},400);
      const linked=(await env.DB.prepare("SELECT id FROM users WHERE device_id=? LIMIT 1").bind(deviceId).first());
      const existing=await env.LICENSES_KV.get(`dev:${deviceId}`,{type:"json"});
      const token=sessionHeader(request);
      if(!token){
        // Compatibility with older guest clients; no guest mutation of registered accounts.
        if(linked)return json({error:"Inicia sesión para activar la prueba."},401);
        if(existing?.blocked||Number(existing?.blockedUntilMs||0)>Date.now())return json({error:"Dispositivo suspendido"},403);
        if(existing?.trialUsed||Number(existing?.expiresAtMs||0)>Date.now())return json({error:"Prueba ya utilizada o plan vigente.",trialUsed:!!existing?.trialUsed},403);
        const expiresAtMs=Date.now()+72*3600000;
        await env.LICENSES_KV.put(`dev:${deviceId}`,JSON.stringify({tier:"pro",expiresAtMs,trialUsed:true,isTrial:true,blocked:false,blockedUntilMs:0}));
        return json({active:true,tier:"pro",expiresAtMs,trialUsed:true,isTrial:true});
      }
      const user=await sessionUser(request,env);
      if(!user||String(user.device_id||"")!==deviceId)return json({error:"La sesión no corresponde a este dispositivo. Vuelve a iniciar sesión."},401);
      await ensureTrialClaims(env.DB);
      const now=Date.now();
      // Existing active membership (including a retry) returns the real expiration, never extends it.
      if(Number(user.expires_at_ms||0)>now||user.role==="admin"){
        const current=await accountTrialInfo(env,user,deviceId,existing);
        if(current.isTrial){
          try{await env.LICENSES_KV.put(`dev:${deviceId}`,JSON.stringify({...current,blocked:false,blockedUntilMs:0}));}catch(_){}
        }
        return json(current);
      }
      if(user.trial_used||existing?.trialUsed)return json({error:"Los 3 días gratis ya fueron utilizados.",trialUsed:true},403);
      if(existing?.blocked||Number(existing?.blockedUntilMs||0)>now)return json({error:"Dispositivo suspendido"},403);
      if(Number(existing?.expiresAtMs||0)>now)return json({error:"El dispositivo tiene otro plan vigente. Consulta soporte."},409);
      const expiresAtMs=now+72*3600000,claim=crypto.randomUUID();
      // D1 batch is transactional. Unique account and device claims prevent concurrent/repeated grants.
      await env.DB.batch([
        env.DB.prepare(`INSERT OR IGNORE INTO dp_trial_claims(device_id,user_id,claim,expires_at_ms)
          SELECT ?,id,?,? FROM users WHERE id=? AND session_token=? AND device_id=? AND COALESCE(trial_used,0)=0
          AND COALESCE(expires_at_ms,0)<=? AND is_blocked=0 AND COALESCE(blocked_until_ms,0)<=?
          AND NOT EXISTS(SELECT 1 FROM users AS other WHERE other.device_id=? AND other.id<>? AND
            (COALESCE(other.trial_used,0)<>0 OR COALESCE(other.expires_at_ms,0)>? OR other.is_blocked=1 OR COALESCE(other.blocked_until_ms,0)>?))`)
          .bind(deviceId,claim,expiresAtMs,user.id,token,deviceId,now,now,deviceId,user.id,now,now),
        env.DB.prepare(`UPDATE users SET tier='pro',expires_at_ms=?,trial_used=1 WHERE id=? AND session_token=? AND device_id=?
          AND EXISTS(SELECT 1 FROM dp_trial_claims WHERE device_id=? AND user_id=? AND claim=?)`)
          .bind(expiresAtMs,user.id,token,deviceId,deviceId,user.id,claim)
      ]);
      const fresh=await sessionUser(request,env);
      if(!fresh||fresh.device_id!==deviceId)return json({error:"La sesión cambió."},401);
      const result=await accountTrialInfo(env,fresh,deviceId,existing);
      if(!result.active)return json({error:"Prueba no disponible para esta cuenta o dispositivo. Contacta soporte si es un error.",trialUsed:result.trialUsed},403);
      // Do not report failure after a committed D1 grant. Authenticated status works even during KV propagation.
      if(result.isTrial){
        try { await env.LICENSES_KV.put(`dev:${deviceId}`,JSON.stringify({...result,blocked:false,blockedUntilMs:0})); } catch (_) {}
      }
      return json(result);
    }


    // Validar cupón de descuento

    // Tienda de Diamantes + Misiones Diarias + Temporada actual
    if (request.method === "GET" && url.pathname === "/shop-and-missions") {
      const username = (url.searchParams.get("username") || "").trim();
      const email = (url.searchParams.get("email") || "").trim().toLowerCase();
      const cfg = await getConfigMap(env);
      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      if(!compatibleIdentity(user,{email,username}))return json({error:"Cuenta no coincide"},403);

      const today = new Date().toISOString().slice(0, 10);
      const missions = (await env.DB.prepare("SELECT * FROM daily_missions WHERE active = 1 ORDER BY id ASC").all()).results || [];
      let claimedIds = new Set();
      if (user) {
        const claims = (await env.DB.prepare("SELECT mission_id FROM mission_claims WHERE user_id = ? AND claim_day = ?").bind(user.id, today).all()).results || [];
        claimedIds = new Set(claims.map(c => c.mission_id));
      }

      return json({
        seasonNumber: Number(cfg.season_number || 1),
        userDiamonds: Number(user?.diamonds || 0),
        userOrders: Number(user?.accepted_orders || 0),
        seasonWins: Number(user?.season_wins || 0),
        shopItems: [
          { id: "pro_6h",  title: "+6 Horas PRO",  hours: 6,  costDiamonds: Number(cfg.shop_6h_diamonds || 200) },
          { id: "pro_24h", title: "+24 Horas PRO", hours: 24, costDiamonds: Number(cfg.shop_24h_diamonds || 500) },
          { id: "pro_72h", title: "+72 Horas PRO", hours: 72, costDiamonds: Number(cfg.shop_72h_diamonds || 1200) }
        ],
        missions: missions.map(m => ({
          id: m.id, title: m.title, description: m.description,
          targetOrders: m.target_orders, rewardXp: m.reward_xp, rewardDiamonds: m.reward_diamonds,
          claimed: claimedIds.has(m.id)
        }))
      });
    }

    // Canjear diamantes por horas PRO
    if (request.method === "POST" && url.pathname === "/redeem-diamonds") {
      const { username = "", email = "", itemId = "" } = await request.json();
      const cfg = await getConfigMap(env);
      const catalog = {
        pro_6h:  { hours: 6,  cost: Number(cfg.shop_6h_diamonds || 200) },
        pro_24h: { hours: 24, cost: Number(cfg.shop_24h_diamonds || 500) },
        pro_72h: { hours: 72, cost: Number(cfg.shop_72h_diamonds || 1200) }
      };
      const item = catalog[itemId];
      if (!item) return json({ error: "Artículo inválido." }, 400);

      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      if(!compatibleIdentity(user,{email,username}))return json({error:"Cuenta no coincide"},403);
      if (!user) return json({ error: "Usuario no encontrado." }, 404);
      if (Number(user.diamonds || 0) < item.cost) return json({ error: `Necesitas ${item.cost} diamantes.` }, 400);

      const newDiamonds = Number(user.diamonds) - item.cost;
      const newExp = Math.max(Date.now(), Number(user.expires_at_ms || 0)) + item.hours * 3600000;
      const tier = user.tier && user.tier !== "none" ? user.tier : "pro";

      await env.DB.prepare("UPDATE users SET diamonds = ? WHERE id = ?").bind(newDiamonds, user.id).run();
      await syncKvAndDb(env, { deviceId: user.device_id, email: user.email, tier, expiresAtMs: newExp, trialUsed: !!user.trial_used, isTrial: false, isBlocked: !!user.is_blocked });
      return json({ ok: true, newDiamonds, addedHours: item.hours, expiresAtMs: newExp, message: `¡Canje exitoso! +${item.hours}h PRO agregadas.` });
    }

    // Reclamar recompensa de misión diaria
    if (request.method === "POST" && url.pathname === "/claim-mission") {
      const { username = "", email = "", missionId = 0 } = await request.json();
      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      if(!compatibleIdentity(user,{email,username}))return json({error:"Cuenta no coincide"},403);
      if (!user) return json({ error: "Usuario no encontrado." }, 404);

      const mission = await env.DB.prepare("SELECT * FROM daily_missions WHERE id = ? AND active = 1").bind(missionId).first();
      if (!mission) return json({ error: "Misión no disponible." }, 404);
      if (Number(user.accepted_orders || 0) < Number(mission.target_orders || 1)) {
        return json({ error: `Aún te faltan órdenes (${user.accepted_orders || 0}/${mission.target_orders}).` }, 400);
      }

      const today = new Date().toISOString().slice(0, 10);
      const already = await env.DB.prepare("SELECT id FROM mission_claims WHERE user_id = ? AND mission_id = ? AND claim_day = ?").bind(user.id, mission.id, today).first();
      if (already) return json({ error: "Ya reclamaste esta misión hoy." }, 409);

      await env.DB.prepare("INSERT INTO mission_claims (user_id, mission_id, claim_day, claimed_at_ms) VALUES (?, ?, ?, ?)").bind(user.id, mission.id, today, Date.now()).run();
      const newXp = Number(user.xp_points || 0) + Number(mission.reward_xp || 0);
      const newDia = Number(user.diamonds || 0) + Number(mission.reward_diamonds || 0);
      const prog = computeProgressionFromXp(newXp);
      await env.DB.prepare("UPDATE users SET xp_points = ?, diamonds = ?, user_level = ?, rank_tier = ? WHERE id = ?").bind(newXp, newDia, prog.level, prog.rankTier, user.id).run();
      return json({ ok: true, newXp, newDiamonds: newDia, message: `¡Misión reclamada! +${mission.reward_xp} XP y +${mission.reward_diamonds} 💎` });
    }

    if (request.method === "GET" && url.pathname === "/validate-coupon") {
      await ensureSecuritySchema(env.DB);
      const code = (url.searchParams.get("code") || "").trim().toUpperCase();
      if (!code) return json({ valid: false, error: "Ingresa un código." }, 400);
      const cp = await env.DB.prepare("SELECT * FROM coupons WHERE code = ? AND active = 1").bind(code).first();
      if (!cp) return json({ valid: false, error: "Cupón no encontrado o inactivo." }, 404);
      if (cp.expires_at_ms > 0 && cp.expires_at_ms < Date.now()) return json({ valid: false, error: "Este cupón ya expiró." }, 400);
      if (cp.used_count >= cp.max_uses) return json({ valid: false, error: "Este cupón alcanzó su límite de usos." }, 400);
      return json({
        valid: true, code: cp.code,
        discountPercent: cp.discount_percent || 0,
        rewardType: cp.reward_type || "percent",
        rewardValue: Number(cp.reward_value || cp.discount_percent || 0),
        timeUnit: cp.time_unit || "hours",
        rewardTier: cp.reward_tier || "pro"
      });
    }

    if (request.method === "POST" && url.pathname === "/redeem-coupon") {
      await ensureSecuritySchema(env.DB);
      const { code = "", email = "", username = "", deviceId = "" } = await request.json().catch(() => ({}));
      const cleanCode = String(code || "").trim().toUpperCase();
      if (!cleanCode) return json({ error: "Ingresa un código de cupón." }, 400);
      const cp = await env.DB.prepare("SELECT * FROM coupons WHERE code = ? AND active = 1").bind(cleanCode).first();
      if (!cp) return json({ error: "Cupón no encontrado o inactivo." }, 404);
      if (cp.expires_at_ms > 0 && cp.expires_at_ms < Date.now()) return json({ error: "Este cupón ya expiró." }, 400);
      if (cp.used_count >= cp.max_uses) return json({ error: "Este cupón alcanzó su límite de usos." }, 400);

      const rType = cp.reward_type || "percent";
      if (rType === "percent" || rType === "fixed_usd") {
        return json({ error: "Este cupón es de descuento para pago en Stripe. Aplícalo al elegir tu plan." }, 400);
      }

      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      if(!compatibleIdentity(user,{email,username,deviceId}))return json({error:"Cuenta no coincide"},403);
      if (!user) return json({ error: "Usuario no encontrado." }, 404);

      const val = Number(cp.reward_value || 0);
      let msg = "Cupón canjeado.";
      if (rType === "time") {
        const mult = { minutes: 60000, hours: 3600000, days: 86400000, weeks: 604800000, months: 2592000000 };
        const addMs = Math.max(60000, Math.round(val * (mult[cp.time_unit] || 3600000)));
        const newExp = Math.max(Date.now(), Number(user.expires_at_ms || 0)) + addMs;
        const tier = cp.reward_tier || "pro";
        await syncKvAndDb(env, { deviceId: user.device_id || deviceId, email: user.email, tier, expiresAtMs: newExp, trialUsed: !!user.trial_used, isTrial: false, isBlocked: !!user.is_blocked });
        msg = "¡Canjeado! +" + val + " " + (cp.time_unit || "hours") + " de plan " + tier.toUpperCase();
      } else if (rType === "diamonds") {
        await env.DB.prepare("UPDATE users SET diamonds = COALESCE(diamonds,0) + ? WHERE id = ?").bind(Math.round(val), user.id).run();
        msg = "¡Canjeado! +" + Math.round(val) + " 💎 Diamantes";
      } else if (rType === "xp") {
        const newXp = Number(user.xp_points || 0) + Math.round(val);
        const prog = computeProgressionFromXp(newXp);
        await env.DB.prepare("UPDATE users SET xp_points = ?, user_level = ?, rank_tier = ? WHERE id = ?").bind(newXp, prog.level, prog.rankTier, user.id).run();
        msg = "¡Canjeado! +" + Math.round(val) + " XP";
      } else if (rType === "boost_xp") {
        msg = "¡Canjeado! Boost XP x2 por " + Math.round(val) + " minutos";
      }
      await env.DB.prepare("UPDATE coupons SET used_count = used_count + 1 WHERE id = ?").bind(cp.id).run();
      return json({ ok: true, rewardType: rType, rewardValue: val, timeUnit: cp.time_unit || "hours", message: msg });
    }

    // Historial de facturas / pagos del usuario
    if (request.method === "GET" && url.pathname === "/my-referrals") {
      const code = String(url.searchParams.get("code") || "").trim().toUpperCase();
      const user=await sessionUser(request,env);
      if(!user)return json({error:"Sesión requerida"},401);
      if(!code || code!==String(user.referral_code||"").toUpperCase())return json({error:"Código no pertenece a tu cuenta"},403);
      const rows = (await env.DB.prepare(
        "SELECT id, username, created_at_ms FROM users WHERE UPPER(referred_by) = ? ORDER BY id DESC LIMIT 50"
      ).bind(code).all()).results || [];
      const referrals = rows.map(r => ({
        username: (r.username && r.username.trim()) ? r.username.trim() : ("DP-" + String(r.id).padStart(4, "0")),
        createdAtMs: Number(r.created_at_ms || 0)
      }));
      return json({ ok: true, referrals });
    }

    if (request.method === "POST" && url.pathname === "/support/ticket") {
      await ensureSecuritySchema(env.DB);
      const b = await request.json().catch(() => ({}));
      const email = String(b.email || "").trim().toLowerCase();
      const username = String(b.username || "").trim();
      const deviceId = String(b.deviceId || "").trim();
      const appVersion = String(b.appVersion || "").trim().slice(0, 32);
      const subject = String(b.subject || "").trim().slice(0, 120);
      const message = String(b.message || "").trim().slice(0, 1000);
      if (!(await authorizedAccount(email))) return json({error:"Sesión requerida"},401);
      if (!email || !subject || !message) return json({ error: "Completa asunto y mensaje." }, 400);
      const now = Date.now();
      await env.DB.prepare(
        "INSERT INTO support_tickets (username, email, device_id, app_version, subject, message, status, admin_reply, created_at_ms, updated_at_ms) VALUES (?, ?, ?, ?, ?, ?, 'open', '', ?, ?)"
      ).bind(username, email, deviceId, appVersion, subject, message, now, now).run();
      sendOpsAlert(env, ctx, `ticket:${email}`, "Nuevo ticket de soporte", [
        `Usuario: ${username || "N/A"} (${maskEmailForAlert(email)})`,
        `Versión: ${appVersion || "?"}`,
        `Asunto: ${subject}`
      ], 15000);
      return json({ ok: true, message: "Ticket enviado a soporte." });
    }

    if (request.method === "GET" && url.pathname === "/support/my-tickets") {
      await ensureSecuritySchema(env.DB);
      const email = String(url.searchParams.get("email") || "").trim().toLowerCase();
      if (!(await authorizedAccount(email))) return json({error:"Sesión requerida"},401);
      const rows = (await env.DB.prepare(
        "SELECT id, subject, message, status, admin_reply, created_at_ms, updated_at_ms FROM support_tickets WHERE LOWER(email) = ? ORDER BY id DESC LIMIT 30"
      ).bind(email).all()).results || [];
      return json({ ok: true, tickets: rows });
    }

    async function authorizedAccount(email) {
      const header = request.headers.get("Authorization") || "";
      const token = header.startsWith("Bearer ") ? header.slice(7).trim() : "";
      if (!email || !token || token.length > 512) return false;
      const user = await env.DB.prepare("SELECT session_token FROM users WHERE LOWER(email) = ?").bind(email).first();
      return !!user && !!user.session_token && user.session_token === token;
    }

    if (url.pathname === "/user/account-pro" && request.method === "GET") {
      const email = String(url.searchParams.get("email") || "").trim().toLowerCase();
      if (!(await authorizedAccount(email))) return json({error:"Sesión requerida"},401);
      await ensureAccountPro(env.DB);
      await ensureSecuritySchema(env.DB);
      const user = await env.DB.prepare("SELECT id,username,device_id,tier,expires_at_ms,last_seen_ms,device_model,app_version,is_blocked,role FROM users WHERE LOWER(email)=?").bind(email).first();
      if (!user) return json({error:"Cuenta no encontrada"},404);
      const activity = (await env.DB.prepare("SELECT event,created_at_ms FROM dp_account_activity WHERE user_id=? ORDER BY id DESC LIMIT 50").bind(user.id).all()).results || [];
      let devices=[];
      try {
        await rememberDevice(env,user,user.device_id);
        devices=(await env.DB.prepare("SELECT suffix,first_seen_ms,last_seen_ms FROM dp_device_history WHERE user_id=? ORDER BY last_seen_ms DESC LIMIT 20").bind(user.id).all()).results||[];
      } catch (_) {}
      const payments = (await env.DB.prepare("SELECT plan_id,tier,amount_cents,duration_hours,created_at_ms FROM payments WHERE LOWER(user_email)=? ORDER BY id DESC LIMIT 50").bind(email).all()).results || [];
      const backup = await env.DB.prepare("SELECT updated_at_ms FROM user_settings_backups WHERE email=?").bind(email).first();
      const tickets = (await env.DB.prepare("SELECT id,subject,status,updated_at_ms FROM support_tickets WHERE LOWER(email)=? ORDER BY id DESC LIMIT 30").bind(email).all()).results || [];
      const config = await getConfigMap(env);
      await ensureTotp(env.DB);
      const factor=await env.DB.prepare("SELECT active FROM dp_totp WHERE user_id=?").bind(user.id).first();
      const audience=user.role==="admin"?"admins":(["pro","elite"].includes(user.tier)&&Number(user.expires_at_ms)>Date.now()?"pro":"free");
      const ann = await env.DB.prepare("SELECT id,title,message,created_at_ms FROM announcements WHERE active=1 AND target IN ('global',?) AND COALESCE(starts_at_ms,0)<=? AND (expires_at_ms=0 OR expires_at_ms>?) ORDER BY id DESC LIMIT 10").bind(audience,Date.now(),Date.now()).all();
      return json({ok:true,accountProVersion:1,member:{tier:user.tier,expiresAtMs:user.expires_at_ms,blocked:!!user.is_blocked},
        device:{id:String(user.device_id||"").slice(-8),model:user.device_model||"",version:user.app_version||"",lastSeenMs:user.last_seen_ms||0},
        activity,payments,devices,backupAtMs:Number(backup?.updated_at_ms||0),tickets,announcements:ann.results||[],
        maintenance:config.maintenance_mode==="1",minimumVersionCode:Number(config.minimum_version_code||0),
        releaseNotes: config.release_notes || "",totpActive:Number(factor?.active||0)===1,totpAvailable:/^[a-fA-F0-9]{64}$/.test(String(env.ACCOUNT_TOTP_KEY||""))});
    }
    if (url.pathname === "/user/totp" && request.method === "POST") {
      const b=await request.json().catch(()=>({})), email=String(b.email||"").trim().toLowerCase();
      if(!(await authorizedAccount(email)))return json({error:"Sesión requerida"},401);
      const user=await env.DB.prepare("SELECT id,password_hash,is_blocked FROM users WHERE LOWER(email)=?").bind(email).first();
      if(!user||user.is_blocked||typeof b.password!=="string"||!(await verifyPassword(b.password,user.password_hash)))return json({error:"Contraseña incorrecta"},401);
      if(!/^[a-fA-F0-9]{64}$/.test(String(env.ACCOUNT_TOTP_KEY||"")))return json({error:"Segundo factor no configurado por el servidor"},503);
      await ensureTotp(env.DB);
      const row=await env.DB.prepare("SELECT * FROM dp_totp WHERE user_id=?").bind(user.id).first();
      if(b.action==="start"){
        if(row?.active===1)return json({error:"Ya está activado"},409);
        const secret=crypto.getRandomValues(new Uint8Array(20)),sealed=await sealTotp(env,user.id,secret);
        const r=await env.DB.prepare("INSERT INTO dp_totp(user_id,sealed,active,pending_until) VALUES(?,?,0,?) ON CONFLICT(user_id) DO UPDATE SET sealed=excluded.sealed,pending_until=excluded.pending_until,last_step=-1,attempts=0,attempt_window=0 WHERE dp_totp.active=0").bind(user.id,sealed,Date.now()+600000).run();
        if(r.meta?.changes!==1)return json({error:"Configuración cambió"},409);
        return json({ok:true,totpAction:"start",secret:base32Bytes(secret)});
      }
      if(b.action==="confirm"){
        if(!row||row.active!==0||row.pending_until<Date.now())return json({error:"Configuración vencida"},409);
        const check=await checkTotp(env,row,user.id,b.code,false,0);
        if(!check.ok)return json({error:"Código inválido o límite temporal"},401);
        const recovery=hexBytes(crypto.getRandomValues(new Uint8Array(16))).toUpperCase(), hash=await totpHash(recovery);
        const r=await env.DB.prepare("UPDATE dp_totp SET active=1,recovery_hash=? WHERE user_id=? AND active=0 AND sealed=? AND pending_until>=?").bind(hash,user.id,row.sealed,Date.now()).run();
        if(r.meta?.changes!==1)return json({error:"Configuración cambió"},409);
        await accountEvent(env,user.id,"Segundo factor activado");
        return json({ok:true,totpAction:"confirm",recoveryCode:recovery});
      }
      if(b.action==="disable"){
        if(!row||row.active!==1)return json({error:"Segundo factor no activo"},409);
        const check=await checkTotp(env,row,user.id,b.code,true);
        if(!check.ok)return json({error:"Código inválido o límite temporal"},401);
        if(!check.recovery){
          const r=await env.DB.prepare("DELETE FROM dp_totp WHERE user_id=? AND sealed=? AND active=1").bind(user.id,row.sealed).run();
          if(r.meta?.changes!==1)return json({error:"Configuración cambió"},409);
        }
        await accountEvent(env,user.id,"Segundo factor desactivado");
        return json({ok:true,totpAction:"disable"});
      }
      return json({error:"Acción inválida"},400);
    }
    if (url.pathname === "/user/revoke-session" && request.method === "POST") {
      const b = await request.json().catch(()=>({}));
      const email = String(b.email||"").trim().toLowerCase();
      if (!(await authorizedAccount(email))) return json({error:"Sesión requerida"},401);
      const token = (request.headers.get("Authorization")||"").slice(7).trim();
      const user = await env.DB.prepare("SELECT id FROM users WHERE LOWER(email)=? AND session_token=?").bind(email,token).first();
      if (!user) return json({error:"Sesión cambió"},409);
      const result = await env.DB.prepare("UPDATE users SET session_token='' WHERE id=? AND session_token=?").bind(user.id,token).run();
      if (result.meta?.changes !== 1) return json({error:"Sesión cambió"},409);
      await accountEvent(env,user.id,"Sesión cerrada");
      return json({ok:true,revoked:true});
    }

    if (request.method === "POST" && url.pathname === "/user/backup-settings") {
      await ensureSecuritySchema(env.DB);
      const b = await request.json().catch(() => ({}));
      const email = String(b.email || "").trim().toLowerCase();
      const payload = typeof b.payload === "string" ? b.payload : JSON.stringify(b.payload || {});
      if (!(await authorizedAccount(email))) return json({ error: "Sesión requerida" }, 401);
      if (payload.length > 262144) return json({ error: "Respaldo demasiado grande" }, 413);
      const now = Date.now();
      await env.DB.prepare(
        "INSERT INTO user_settings_backups (email, payload, updated_at_ms) VALUES (?, ?, ?) ON CONFLICT(email) DO UPDATE SET payload = excluded.payload, updated_at_ms = excluded.updated_at_ms"
      ).bind(email, payload, now).run();
      return json({ ok: true, updatedAtMs: now });
    }

    if (request.method === "GET" && url.pathname === "/user/backup-settings") {
      await ensureSecuritySchema(env.DB);
      const email = String(url.searchParams.get("email") || "").trim().toLowerCase();
      if (!(await authorizedAccount(email))) return json({ error: "Sesión requerida" }, 401);
      const row = await env.DB.prepare("SELECT payload, updated_at_ms FROM user_settings_backups WHERE email = ?").bind(email).first();
      if (!row) return json({ ok: true, found: false, payload: null, updatedAtMs: 0 });
      return json({ ok: true, found: true, payload: row.payload, updatedAtMs: Number(row.updated_at_ms || 0) });
    }

    if (request.method === "GET" && url.pathname === "/my-payments") {
      const email = (url.searchParams.get("email") || "").trim().toLowerCase();
      if (!(await authorizedAccount(email))) return json({ error: "Sesión requerida" }, 401);
      const rows = email
        ? (await env.DB.prepare("SELECT plan_id, tier, amount_cents, duration_hours, created_at_ms FROM payments WHERE LOWER(user_email) = ? ORDER BY id DESC LIMIT 30").bind(email).all()).results || []
        : [];
      return json({ payments: rows });
    }

    if (request.method === "POST" && url.pathname === "/create-checkout") {
      const { deviceId, planId, tier, durationHours, email = "", couponCode = "", billingMode = "payment" } = await request.json();
      if (!String(env.STRIPE_WEBHOOK_SECRET||"").startsWith("whsec_")) return json({error:"Pagos temporalmente no disponibles"},503);
      const item = await resolveBillingPlan224(env.DB, planId, false);
      if (typeof deviceId!=="string" || !deviceId || deviceId.length>256 || !item) return json({ error: "Plan o deviceId inválido" }, 400);
      const cleanEmail = String(email || "").trim().toLowerCase();
      const linked = cleanEmail
        ? ((await env.DB.prepare("SELECT id,email,device_id FROM users WHERE LOWER(email)=? LIMIT 1").bind(cleanEmail).all()).results || [])
        : [];
      if (cleanEmail || linked.length) {
        const u = await sessionUser(request, env);
        if (!u || (cleanEmail && String(u.email || "").toLowerCase() !== cleanEmail)) {
          return json({ error: "Inicia sesión en tu cuenta para pagar." }, 401);
        }
      }
      const wantSub = billingMode === "subscription" && (item.duration === "weekly" || item.duration === "monthly");
      const form = new URLSearchParams();
      form.append("mode", wantSub ? "subscription" : "payment");
      if (cleanEmail) form.append("customer_email", cleanEmail);
      form.append("success_url", "https://dashpilotauto.com/pago-exitoso");
      form.append("cancel_url", "https://dashpilotauto.com/pago-cancelado");
      form.append("line_items[0][price_data][currency]", "usd");
      let finalAmount = item.amountCents;
      let finalName = item.name;
      const cleanCp = (couponCode || "").trim().toUpperCase();
      if (cleanCp && env.DB) {
        const cp = await env.DB.prepare("SELECT * FROM coupons WHERE code = ? AND active = 1").bind(cleanCp).first();
        if (cp && cp.used_count < cp.max_uses && (cp.expires_at_ms === 0 || cp.expires_at_ms > Date.now())) {
          const rType = cp.reward_type || "percent";
          if (rType === "fixed_usd") {
            const offCents = Math.round(Number(cp.reward_value || 0) * 100);
            finalAmount = Math.max(50, item.amountCents - offCents);
            finalName = `${item.name} (Cupón ${cp.code} -$${Number(cp.reward_value || 0).toFixed(2)})`;
            await env.DB.prepare("UPDATE coupons SET used_count = used_count + 1 WHERE id = ?").bind(cp.id).run();
          } else if (rType === "percent") {
            finalAmount = Math.max(50, Math.round(item.amountCents * (100 - cp.discount_percent) / 100));
            finalName = `${item.name} (Cupón ${cp.code} -${cp.discount_percent}%)`;
            await env.DB.prepare("UPDATE coupons SET used_count = used_count + 1 WHERE id = ?").bind(cp.id).run();
          }
        }
      }
      // Flash Event (toma el mejor descuento sin acumular doble con cupón)
      if (env.DB) {
        const fl = await getActiveFlashEvent218(env.DB);
        if (fl && fl.discountPercent > 0) {
          const flashAmount = Math.max(50, Math.round(item.amountCents * (100 - fl.discountPercent) / 100));
          if (flashAmount < finalAmount) {
            finalAmount = flashAmount;
            finalName = `${item.name} (${fl.badge} -${fl.discountPercent}%)`;
          }
        }
      }
      if (wantSub) {
        form.append("line_items[0][price_data][recurring][interval]", item.duration === "weekly" ? "week" : "month");
        form.append("subscription_data[metadata][deviceId]", deviceId);
        form.append("subscription_data[metadata][planId]", planId);
        form.append("subscription_data[metadata][email]", email);
      }
      form.append("line_items[0][price_data][unit_amount]", String(finalAmount));
      form.append("line_items[0][price_data][product_data][name]", finalName);
      form.append("line_items[0][quantity]", "1");
      form.append("metadata[deviceId]", deviceId);
      form.append("metadata[planId]", planId);
      form.append("metadata[email]", email);
      form.append("metadata[tier]", item.tier || tier || "pro");
      form.append("metadata[durationHours]", String(item.durationHours || durationHours || 24));
      form.append("metadata[expectedAmountCents]", String(finalAmount));
      const resp = await fetch("https://api.stripe.com/v1/checkout/sessions", {
        method: "POST",
        headers: { "Authorization": `Bearer ${env.STRIPE_SECRET_KEY}`, "Content-Type": "application/x-www-form-urlencoded" },
        body: form.toString()
      });
      const session = await resp.json();
      if (!resp.ok) return json({ error: session.error?.message || "Error Stripe" }, 500);
      // Telemetry is isolated from the payment path: reporting failure cannot prevent checkout.
      const observed=recordCheckout213(env.DB,session.id,planId).catch(()=>{});
      if(ctx&&typeof ctx.waitUntil==="function")ctx.waitUntil(observed);else await observed;
      return json({ checkoutUrl: session.url });
    }

    if (request.method === "POST" && url.pathname === "/stripe-webhook") {
      const verified=await verifyStripeWebhook(request,env);
      if (verified.status!==200) return json({error:"Webhook no autorizado o no configurado"},verified.status);
      const event=verified.event;
      if (!event || event.livemode!==true) return json({error:"Modo Stripe incorrecto"},400);
      if (event.type === "checkout.session.expired") {
        const expS = event.data?.object || {};
        try {
          await ensureSecuritySchema(env.DB);
          await env.DB.prepare(
            "INSERT OR IGNORE INTO dp_abandoned_checkouts_218 (session_id, email, device_id, plan_id, amount_cents, expired_at_ms, recovered_at_ms) VALUES (?, ?, ?, ?, ?, ?, 0)"
          ).bind(
            String(expS.id || ""),
            String(expS.metadata?.email || expS.customer_details?.email || "").trim().toLowerCase(),
            String(expS.metadata?.deviceId || ""),
            String(expS.metadata?.planId || ""),
            Number(expS.amount_total || expS.metadata?.expectedAmountCents || 0),
            Date.now()
          ).run();
        } catch (_) {}
        sendOpsAlert(env, ctx, `abandoned:${expS.id || ""}`, "Carrito Stripe expirado", [
          `Plan: ${String(expS.metadata?.planId || "?")}`,
          `Cuenta: ${maskEmailForAlert(expS.metadata?.email || expS.customer_details?.email || "") || "Invitado"}`
        ], 60000);
        return json({ received: true, abandoned: true });
      }
      if (!["checkout.session.completed","checkout.session.async_payment_succeeded"].includes(event.type)) return json({received:true});
      const session=event.data?.object;
      if (session?.payment_status!=="paid") return json({received:true,pending:true});
      if (session?.metadata?.kind === "store_direct_buy") {
        const buyRes = await creditDirectStoreBuy220(env, session);
        if (buyRes.status === 200 && !buyRes.duplicate) {
          sendOpsAlert(env, ctx, `sbuy:${session.id}`, "Compra directa Tienda Stripe", [
            `Usuario #${session.metadata?.userId || "?"} (${maskEmailForAlert(session.metadata?.email || "")})`,
            `Artículo: ${buyRes.itemTitle} ($${(Number(buyRes.amountCents || 0) / 100).toFixed(2)})`
          ], 0);
        }
        return buyRes.status === 200 ? json({ received: true, storeDirectBuy: true, duplicate: !!buyRes.duplicate }) : json({ error: buyRes.error }, buyRes.status);
      }
      if (session?.metadata?.kind === "wallet_topup") {
        const topRes = await creditWalletTopup220(env, session);
        if (topRes.status === 200 && !topRes.duplicate) {
          sendOpsAlert(env, ctx, `wtopup:${session.id}`, "Recarga Wallet Stripe", [
            `Usuario #${session.metadata?.userId || "?"} (${maskEmailForAlert(session.metadata?.email || "")})`,
            `Monto: $${(Number(topRes.amountCents || 0) / 100).toFixed(2)} (+${Number(topRes.tokBonus || 0)} DP Tokens)`
          ], 0);
        }
        return topRes.status === 200 ? json({ received: true, walletTopup: true, duplicate: !!topRes.duplicate }) : json({ error: topRes.error }, topRes.status);
      }
      let result;
      try { result=await fulfillStripePayment(env,session); }
      catch(error) {
        const observed=webhookObserve214(env.DB,event,503).catch(()=>{});
        if(ctx&&typeof ctx.waitUntil==="function")ctx.waitUntil(observed);else await observed;
        throw error;
      }
      const observed=webhookObserve214(env.DB,event,result.status).catch(()=>{});
      if(ctx&&typeof ctx.waitUntil==="function")ctx.waitUntil(observed);else await observed;
      if (result.status===200 && !result.duplicate) {
        try {
          const custId = String(session?.customer || "").trim();
          const subId = String(session?.subscription || "").trim();
          const paidMail = String(session?.metadata?.email || session?.customer_details?.email || "").trim().toLowerCase();
          if (paidMail) {
            await ensureSecuritySchema(env.DB);
            await env.DB.prepare("UPDATE dp_abandoned_checkouts_218 SET recovered_at_ms = ? WHERE LOWER(email) = ? AND recovered_at_ms = 0").bind(Date.now(), paidMail).run();
            if (custId) {
              const uRow = await env.DB.prepare("SELECT id FROM users WHERE LOWER(email) = ?").bind(paidMail).first();
              if (uRow) {
                await env.DB.prepare(
                  "INSERT INTO dp_stripe_customers_218 (user_id, email, stripe_customer_id, subscription_id, plan_id, status, updated_at_ms) VALUES (?, ?, ?, ?, ?, 'active', ?) ON CONFLICT(user_id) DO UPDATE SET stripe_customer_id=excluded.stripe_customer_id, subscription_id=COALESCE(NULLIF(excluded.subscription_id,''), dp_stripe_customers_218.subscription_id), plan_id=excluded.plan_id, status='active', updated_at_ms=excluded.updated_at_ms"
                ).bind(uRow.id, paidMail, custId, subId, String(session?.metadata?.planId || ""), Date.now()).run();
              }
            }
          }
        } catch (_) {}
        const amt=((Number(session?.amount_total||0))/100).toFixed(2);
        const pId=String(session?.metadata?.planId||"plan");
        const tier=String(session?.metadata?.tier||"");
        const rawEmail=String(session?.metadata?.email||session?.customer_details?.email||"").trim();
        sendOpsAlert(env, ctx, `pay:${session.id}`, "Pago Stripe confirmado", [
          `Plan: ${pId}${tier ? " (" + tier + ")" : ""}`,
          `Monto: $${amt} USD`,
          `Cuenta: ${maskEmailForAlert(rawEmail) || "Invitado"}`,
          `Sesión: ...${String(session?.id||"").slice(-8)}`
        ], 0);
      } else if (result.status===409 || result.status>=500) {
        sendOpsAlert(env, ctx, `webhook:${result.status}:${session?.id||""}`, `Alerta Stripe Webhook (${result.status})`, [
          `Motivo: ${String(result.error||"Revisar conciliación")}`,
          `Plan: ${String(session?.metadata?.planId||"?")}`,
          `Sesión: ...${String(session?.id||"").slice(-8)}`
        ], 30000);
      }
      return result.status===200 ? json({received:true,duplicate:!!result.duplicate}) : json({error:result.error},result.status);
    }

    // Endpoints Admin PRO v2
    if (url.pathname.startsWith("/admin/")) {
      const role = adminRole(request,env);
      if (!role) return json({error:"No autorizado"},401);
      if (url.pathname === "/admin/access" && request.method === "GET") return json({role,permissions:role==="owner"?"all":STAFF_ROUTES[role]});
      if (!adminRoleAllowed(role,request.method,url.pathname)) return json({error:"Permiso insuficiente"},403);

      if (url.pathname === "/admin/health-pro" && request.method === "GET") {
        const check = async fn => { try { await fn(); return true; } catch (_) { return false; } };
        const db = await check(()=>env.DB.prepare("SELECT 1 AS ok").first());
        const kv = await check(()=>env.LICENSES_KV.get("dp:health-check"));
        return json({ok:db&&kv,database:db,licenseKV:kv,checkedAtMs:Date.now()});
      }
      if (url.pathname === "/admin/overview-pro" && request.method === "GET") {
        const now=Date.now();
        const counts=await env.DB.prepare("SELECT COUNT(*) AS users,COALESCE(SUM(CASE WHEN is_blocked=0 AND expires_at_ms>? THEN 1 ELSE 0 END),0) AS memberships,COALESCE(SUM(CASE WHEN last_seen_ms>=? THEN 1 ELSE 0 END),0) AS online,COALESCE(SUM(CASE WHEN is_blocked=0 AND expires_at_ms>? AND expires_at_ms<=? THEN 1 ELSE 0 END),0) AS expiring FROM users").bind(now,now-120000,now,now+7*86400000).first();
        const days=(await env.DB.prepare("SELECT strftime('%Y-%m-%d',created_at_ms/1000,'unixepoch') AS day,COUNT(*) AS payments,SUM(amount_cents) AS cents FROM payments WHERE created_at_ms>=? GROUP BY day ORDER BY day").bind(now-30*86400000).all()).results||[];
        return json({ok:true,counts,days,periodDays:30,source:"payments, UTC"});
      }
      if (url.pathname === "/admin/finance-summary" && request.method === "GET") {
        const now = Date.now();
        const d7 = now - 7 * 86400000;
        const d30 = now - 30 * 86400000;
        const next24h = now + 86400000;
        const rows = (await env.DB.prepare("SELECT tier,COUNT(*) AS payments,COALESCE(SUM(amount_cents),0) AS amount_cents FROM payments WHERE created_at_ms>=? GROUP BY tier").bind(d30).all()).results || [];
        const win7 = (await env.DB.prepare("SELECT COUNT(*) AS payments, COALESCE(SUM(amount_cents),0) AS amount_cents FROM payments WHERE created_at_ms>=?").bind(d7).first()) || {};
        const win30 = (await env.DB.prepare("SELECT COUNT(*) AS payments, COALESCE(SUM(amount_cents),0) AS amount_cents, COUNT(DISTINCT CASE WHEN TRIM(COALESCE(user_email,''))<>'' THEN LOWER(TRIM(user_email)) ELSE 'dev:'||COALESCE(device_id,'') END) AS buyers FROM payments WHERE created_at_ms>=?").bind(d30).first()) || {};
        const allTime = (await env.DB.prepare("SELECT COUNT(*) AS payments, COALESCE(SUM(amount_cents),0) AS amount_cents, COUNT(DISTINCT CASE WHEN TRIM(COALESCE(user_email,''))<>'' THEN LOWER(TRIM(user_email)) ELSE 'dev:'||COALESCE(device_id,'') END) AS buyers FROM payments").first()) || {};
        const repeatRow = (await env.DB.prepare("SELECT COUNT(*) AS cnt FROM (SELECT CASE WHEN TRIM(COALESCE(user_email,''))<>'' THEN LOWER(TRIM(user_email)) ELSE 'dev:'||COALESCE(device_id,'') END AS b FROM payments GROUP BY b HAVING COUNT(*)>=2)").first()) || {};
        const activePays = (await env.DB.prepare("SELECT amount_cents, duration_hours FROM payments WHERE duration_hours>0 AND (created_at_ms + duration_hours*3600000) > ?").bind(now).all()).results || [];
        let planMrrCents = 0;
        let shortPassActiveCents = 0;
        for (const p of activePays) {
          const amt = Number(p.amount_cents || 0);
          const hrs = Number(p.duration_hours || 0);
          if (hrs >= 720) planMrrCents += Math.round(amt * (720 / hrs));
          else if (hrs > 0) shortPassActiveCents += amt;
        }
        const userStats = (await env.DB.prepare(`SELECT
          COUNT(*) AS total_users,
          SUM(CASE WHEN (is_blocked=1 OR COALESCE(blocked_until_ms,0)>?) THEN 1 ELSE 0 END) AS blocked_users,
          SUM(CASE WHEN is_blocked=0 AND COALESCE(blocked_until_ms,0)<=? AND tier IN ('basic','pro','elite') AND expires_at_ms>? THEN 1 ELSE 0 END) AS active_licenses,
          SUM(CASE WHEN is_blocked=0 AND COALESCE(blocked_until_ms,0)<=? AND tier IN ('basic','pro','elite') AND expires_at_ms>? AND expires_at_ms<=? THEN 1 ELSE 0 END) AS expiring_24h,
          SUM(CASE WHEN expires_at_ms>=? AND expires_at_ms<? THEN 1 ELSE 0 END) AS expired_30d
          FROM users WHERE COALESCE(role,'user')<>'admin'`).bind(now, now, now, now, now, next24h, d30, now).first()) || {};
        let activeTrials = 0;
        let trialConversion = { source: "unavailable", trialsTotal: 0, trialsConverted: 0, conversionPct: 0 };
        try {
          const atRow = await env.DB.prepare("SELECT COUNT(*) AS cnt FROM users u INNER JOIN dp_trial_claims tc ON tc.user_id=u.id AND tc.expires_at_ms=u.expires_at_ms WHERE COALESCE(u.role,'user')<>'admin' AND u.is_blocked=0 AND COALESCE(u.blocked_until_ms,0)<=? AND u.expires_at_ms>?").bind(now, now).first();
          activeTrials = Number(atRow?.cnt || 0);
          const tcRow = await env.DB.prepare(`SELECT
            COUNT(*) AS total,
            SUM(CASE WHEN EXISTS(SELECT 1 FROM payments p WHERE TRIM(COALESCE(p.user_email,''))<>'' AND LOWER(TRIM(p.user_email))=LOWER(TRIM(u.email))) THEN 1 ELSE 0 END) AS converted
            FROM dp_trial_claims tc INNER JOIN users u ON u.id=tc.user_id WHERE COALESCE(u.role,'user')<>'admin'`).first();
          const tTotal = Number(tcRow?.total || 0);
          const tConv = Number(tcRow?.converted || 0);
          trialConversion = { source: "dp_trial_claims", trialsTotal: tTotal, trialsConverted: tConv, conversionPct: tTotal > 0 ? Number(((tConv / tTotal) * 100).toFixed(1)) : 0 };
        } catch (_) {}
        const payments7d = Number(win7.payments || 0);
        const revenue7dCents = Number(win7.amount_cents || 0);
        const payments30d = Number(win30.payments || 0);
        const revenue30dCents = Number(win30.amount_cents || 0);
        const payingUsers30d = Number(win30.buyers || 0);
        const paymentsAllTime = Number(allTime.payments || 0);
        const revenueAllTimeCents = Number(allTime.amount_cents || 0);
        const uniqueBuyersAllTime = Number(allTime.buyers || 0);
        const repeatBuyers = Number(repeatRow.cnt || 0);
        const activeLicenses = Number(userStats.active_licenses || 0);
        return json({
          periodDays: 30,
          rows,
          saas: {
            revenue7dCents, payments7d,
            revenue30dCents, payments30d, payingUsers30d,
            avgTicket30dCents: payments30d > 0 ? Math.round(revenue30dCents / payments30d) : 0,
            arpu30dCents: payingUsers30d > 0 ? Math.round(revenue30dCents / payingUsers30d) : 0,
            revenueAllTimeCents, paymentsAllTime, uniqueBuyersAllTime,
            ltvAllTimeCents: uniqueBuyersAllTime > 0 ? Math.round(revenueAllTimeCents / uniqueBuyersAllTime) : 0,
            repeatBuyerRatePct: uniqueBuyersAllTime > 0 ? Number(((repeatBuyers / uniqueBuyersAllTime) * 100).toFixed(1)) : 0,
            planMrrCents,
            shortPassActiveCents,
            totalUsers: Number(userStats.total_users || 0),
            activeLicenses,
            activeTrials,
            activePaidUsers: Math.max(0, activeLicenses - activeTrials),
            expiring24h: Number(userStats.expiring_24h || 0),
            expiredLast30d: Number(userStats.expired_30d || 0),
            blockedUsers: Number(userStats.blocked_users || 0),
            trialConversion
          }
        });
      }
      if (url.pathname === "/admin/test-alert" && request.method === "POST") {
        if (adminRole(request, env) !== "owner") return json({ error: "Solo owner" }, 403);
        const res = await dispatchOpsAlert(env, "Prueba de alerta operativa", [
          "Origen: /admin/test-alert",
          `Fecha UTC: ${new Date().toISOString()}`
        ]);
        const anyConfigured = res.telegram !== "not_configured" || res.discord !== "not_configured";
        return json({ ok: res.telegram === "ok" || res.discord === "ok", configured: anyConfigured, channels: res }, anyConfigured ? 200 : 400);
      }
      if (url.pathname === "/admin/ops-center-218" && request.method === "GET") {
        await ensureSecuritySchema(env.DB);
        const now = Date.now();
        const sinceHr = Math.floor((now - 24 * 3600000) / 3600000);
        let metrics = { samples24h: 0, errors5xx24h: 0, avgMs24h: 0 };
        let dlq = [], incidents = [], moderation = [];
        try {
          const mRow = await env.DB.prepare(
            "SELECT COALESCE(SUM(samples),0) AS s, COALESCE(SUM(CASE WHEN status_group=5 THEN samples ELSE 0 END),0) AS e5, COALESCE(SUM(total_ms),0) AS tm FROM dp_metrics_hour_214 WHERE hour >= ?"
          ).bind(sinceHr).first();
          const sCnt = Number(mRow?.s || 0);
          metrics = { samples24h: sCnt, errors5xx24h: Number(mRow?.e5 || 0), avgMs24h: sCnt > 0 ? Number(mRow?.tm || 0) / sCnt : 0 };
        } catch (_) {}
        try {
          dlq = (await env.DB.prepare("SELECT * FROM dp_webhook_dlq_214 WHERE resolved_at_ms IS NULL ORDER BY last_at_ms DESC LIMIT 20").all()).results || [];
        } catch (_) {}
        try {
          incidents = (await env.DB.prepare("SELECT * FROM dp_incidents_215 ORDER BY updated_at_ms DESC LIMIT 15").all()).results || [];
        } catch (_) {}
        try {
          moderation = (await env.DB.prepare("SELECT * FROM dp_moderation_215 WHERE state <> 'dismissed' ORDER BY id DESC LIMIT 15").all()).results || [];
        } catch (_) {}
        return json({ ok: true, metrics, dlq, incidents, moderation });
      }
      if (url.pathname === "/admin/ops-dlq-resolve-218" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        const h = String(b.eventHash || "").trim();
        if (!h) return json({ error: "eventHash requerido" }, 400);
        await env.DB.prepare("UPDATE dp_webhook_dlq_214 SET resolved_at_ms = ? WHERE event_hash = ?").bind(Date.now(), h).run();
        return json({ ok: true });
      }
      if (url.pathname === "/admin/ops-kv-inspect-218" && request.method === "GET") {
        const q = String(url.searchParams.get("q") || "").trim().toLowerCase();
        const users = q
          ? ((await env.DB.prepare("SELECT id, username, email, device_id, tier, expires_at_ms, is_blocked, blocked_until_ms, role FROM users WHERE LOWER(email) LIKE ? OR UPPER(username) LIKE ? OR device_id LIKE ? ORDER BY id DESC LIMIT 25").bind(`%${q}%`, `%${q.toUpperCase()}%`, `%${q}%`).all()).results || [])
          : ((await env.DB.prepare("SELECT id, username, email, device_id, tier, expires_at_ms, is_blocked, blocked_until_ms, role FROM users WHERE COALESCE(device_id,'') <> '' ORDER BY id DESC LIMIT 25").all()).results || []);
        const items = [];
        for (const u of users) {
          const dev = String(u.device_id || "").trim();
          const kv = (dev && env.LICENSES_KV) ? await env.LICENSES_KV.get(`dev:${dev}`, { type: "json" }).catch(() => null) : null;
          const d1Blocked = Boolean(u.is_blocked) || Number(u.blocked_until_ms || 0) > Date.now();
          const d1Tier = d1Blocked ? "none" : (u.role === "admin" ? "elite" : String(u.tier || "none"));
          const d1Exp = d1Blocked ? 0 : Number(u.expires_at_ms || 0);
          const kvFound = Boolean(kv);
          const kvTier = kvFound ? String(kv.tier || "none") : "none";
          const kvExp = kvFound ? Number(kv.expiresAtMs || 0) : 0;
          const kvBlocked = kvFound ? Boolean(kv.blocked) : false;
          const mismatch = !kvFound || kvBlocked !== d1Blocked || kvTier !== d1Tier || (u.role !== "admin" && Math.abs(kvExp - d1Exp) > 60000);
          items.push({ id: Number(u.id), username: u.username || ("DP-" + u.id), email: u.email, deviceId: dev, d1Tier, d1ExpiresAtMs: d1Exp, d1Blocked, kvFound, kvTier, kvExpiresAtMs: kvExp, kvBlocked, mismatch });
        }
        return json({ ok: true, items });
      }
      if (url.pathname === "/admin/ops-kv-repair-218" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        const uid = Number(b.userId || 0);
        const u = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(uid).first();
        if (!u || !u.device_id) return json({ error: "Usuario sin device_id registrado" }, 404);
        const isAdm = u.role === "admin";
        const expMs = isAdm ? (Date.now() + 3650 * 86400000) : Number(u.expires_at_ms || 0);
        const tier = isAdm ? "elite" : String(u.tier || "none");
        await syncKvAndDb(env, { deviceId: u.device_id, email: u.email, tier, expiresAtMs: expMs, trialUsed: !!u.trial_used, isTrial: false, isBlocked: !!u.is_blocked, blockedUntilMs: Number(u.blocked_until_ms || 0) });
        return json({ ok: true, repairedUserId: uid });
      }
      if (url.pathname === "/admin/flash-events-218" && request.method === "GET") {
        await ensureSecuritySchema(env.DB);
        const events = (await env.DB.prepare("SELECT * FROM dp_flash_events_218 ORDER BY id DESC LIMIT 20").all()).results || [];
        const abandoned = (await env.DB.prepare("SELECT * FROM dp_abandoned_checkouts_218 WHERE recovered_at_ms = 0 ORDER BY expired_at_ms DESC LIMIT 20").all()).results || [];
        return json({ ok: true, events, abandoned });
      }
      if (url.pathname === "/admin/flash-events-218" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        if (Number(b.deleteId || 0) > 0) {
          await env.DB.prepare("DELETE FROM dp_flash_events_218 WHERE id = ?").bind(Number(b.deleteId)).run();
          return json({ ok: true });
        }
        if (Number(b.toggleId || 0) > 0) {
          await env.DB.prepare("UPDATE dp_flash_events_218 SET active = ? WHERE id = ?").bind(b.active ? 1 : 0, Number(b.toggleId)).run();
          return json({ ok: true });
        }
        const title = String(b.title || "").trim().slice(0, 64);
        const badge = String(b.badge || "FLASH").trim().toUpperCase().slice(0, 14) || "FLASH";
        const disc = Math.max(0, Math.min(80, Math.round(Number(b.discountPercent || 0))));
        const xpM = Math.max(1, Math.min(5, Number(b.xpMultiplier || 1)));
        const diaB = Math.max(0, Math.min(500, Math.round(Number(b.diamondsBonus || 0))));
        const durH = Math.max(1, Math.min(168, Number(b.durationHours || 6)));
        if (title.length < 3) return json({ error: "Título mínimo 3 caracteres." }, 400);
        const now = Date.now();
        const ins = await env.DB.prepare(
          "INSERT INTO dp_flash_events_218 (title, badge, discount_percent, xp_multiplier, diamonds_bonus, starts_at_ms, ends_at_ms, active, created_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?)"
        ).bind(title, badge, disc, xpM, diaB, now, now + durH * 3600000, now).run();
        sendOpsAlert(env, ctx, `flash:${ins.meta?.last_row_id || now}`, "Evento Flash activado", [
          `${title} [${badge}]`,
          `-${disc}% · XP x${xpM} · +${diaB} 💎 (${durH}h)`
        ], 5000);
        return json({ ok: true, id: Number(ins.meta?.last_row_id || 0) });
      }
      if (url.pathname === "/admin/clan-duels-218" && request.method === "GET") {
        await ensureSecuritySchema(env.DB);
        const raw = (await env.DB.prepare("SELECT * FROM dp_clan_duels ORDER BY id DESC LIMIT 20").all()).results || [];
        const duels = [];
        for (const r of raw) {
          const f = await formatDuel218(env.DB, r);
          if (f) duels.push(f);
        }
        return json({ ok: true, duels });
      }
      if (url.pathname === "/admin/clan-duels-218" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        const now = Date.now();
        const weekKey = String(b.weekKey || ("W" + Math.floor(now / (7 * 86400000))));
        const durMs = Math.max(24, Math.min(336, Number(b.durationHours || 168))) * 3600000;
        const rDia = Math.max(0, Math.min(500, Math.round(Number(b.rewardDiamonds || 75))));
        const rHrs = Math.max(0, Math.min(48, Math.round(Number(b.rewardHours || 6))));
        let created = 0;
        if (b.autoMatch) {
          const top = await fetchTopClans(env.DB, 20);
          const busyRows = (await env.DB.prepare("SELECT clan_a_id, clan_b_id FROM dp_clan_duels WHERE status = 'active' AND ends_at_ms > ?").bind(now).all()).results || [];
          const busy = new Set();
          busyRows.forEach(x => { busy.add(Number(x.clan_a_id)); busy.add(Number(x.clan_b_id)); });
          const free = top.filter(c => !busy.has(c.id));
          for (let i = 0; i + 1 < free.length; i += 2) {
            const ins = await env.DB.prepare(
              "INSERT INTO dp_clan_duels (week_key, clan_a_id, clan_b_id, starts_at_ms, ends_at_ms, status, winner_clan_id, reward_diamonds, reward_hours, created_at_ms) VALUES (?, ?, ?, ?, ?, 'active', 0, ?, ?, ?)"
            ).bind(weekKey, free[i].id, free[i + 1].id, now, now + durMs, rDia, rHrs, now).run();
            const dId = Number(ins.meta?.last_row_id || 0);
            if (dId > 0) {
              await snapshotClanDuelBaselines218(env.DB, dId, free[i].id);
              await snapshotClanDuelBaselines218(env.DB, dId, free[i + 1].id);
              created++;
            }
          }
          return json({ ok: true, created });
        }
        const aId = Number(b.clanAId || 0), bId = Number(b.clanBId || 0);
        if (!aId || !bId || aId === bId) return json({ error: "Selecciona dos clanes distintos." }, 400);
        const ins = await env.DB.prepare(
          "INSERT INTO dp_clan_duels (week_key, clan_a_id, clan_b_id, starts_at_ms, ends_at_ms, status, winner_clan_id, reward_diamonds, reward_hours, created_at_ms) VALUES (?, ?, ?, ?, ?, 'active', 0, ?, ?, ?)"
        ).bind(weekKey, aId, bId, now, now + durMs, rDia, rHrs, now).run();
        const dId = Number(ins.meta?.last_row_id || 0);
        if (dId > 0) {
          await snapshotClanDuelBaselines218(env.DB, dId, aId);
          await snapshotClanDuelBaselines218(env.DB, dId, bId);
        }
        return json({ ok: true, id: dId, created: 1 });
      }
      if (url.pathname === "/admin/wallet-overview-220" && request.method === "GET") {
        await ensureWalletSchema220(env.DB);
        const cfg = await getConfigMap(env);
        const agg = (await env.DB.prepare(
          "SELECT COALESCE(SUM(usd_cents),0) AS usd, COALESCE(SUM(promo_cents),0) AS promo, COALESCE(SUM(dp_tokens),0) AS tok, SUM(CASE WHEN is_frozen=1 THEN 1 ELSE 0 END) AS frozen FROM dp_wallet_accounts_220"
        ).first()) || {};
        const pCnt = (await env.DB.prepare("SELECT COUNT(*) AS c FROM dp_user_passes_220 WHERE status = 'stored'").first())?.c || 0;
        const giftDrops = (await env.DB.prepare("SELECT * FROM dp_gift_drops_220 ORDER BY id DESC LIMIT 30").all()).results || [];
        const transactions = (await env.DB.prepare("SELECT * FROM dp_wallet_tx_220 ORDER BY id DESC LIMIT 40").all()).results || [];
        return json({
          ok: true,
          totals: { usdCents: Number(agg.usd || 0), promoCents: Number(agg.promo || 0), dpTokens: Number(agg.tok || 0), frozenCount: Number(agg.frozen || 0), storedPasses: Number(pCnt) },
          policy: getWalletPolicy220(cfg),
          giftDrops,
          transactions
        });
      }
      if (url.pathname === "/admin/wallet-policy-220" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        const clean = {
          ...DEFAULT_WALLET_POLICY_220,
          p2pTokensEnabled: Boolean(b.p2pTokensEnabled),
          p2pUsdEnabled: Boolean(b.p2pUsdEnabled),
          dailyTransferLimitUsdCents: Math.max(100, Math.min(50000, Math.round(Number(b.dailyTransferLimitUsdCents || 5000)))),
          cashbackPct: Math.max(0, Math.min(30, Math.round(Number(b.cashbackPct || 0)))),
          topupBonusPct: Math.max(0, Math.min(50, Math.round(Number(b.topupBonusPct || 0)))),
          topupTokensPerUsd: Math.max(0, Math.min(500, Math.round(Number(b.topupTokensPerUsd || 0))))
        };
        await env.DB.prepare("INSERT INTO app_config (key, value) VALUES ('wallet_policy_json', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")
          .bind(JSON.stringify(clean)).run();
        return json({ ok: true, policy: clean });
      }
      if (url.pathname === "/admin/user-wallet-220" && request.method === "GET") {
        await ensureWalletSchema220(env.DB);
        const uid = Number(url.searchParams.get("userId") || 0);
        if (!uid) return json({ error: "userId requerido" }, 400);
        const acct = await ensureWalletAccount220(env.DB, uid);
        const passes = (await env.DB.prepare("SELECT * FROM dp_user_passes_220 WHERE user_id = ? ORDER BY id DESC LIMIT 20").bind(uid).all()).results || [];
        const transactions = (await env.DB.prepare("SELECT * FROM dp_wallet_tx_220 WHERE user_id = ? ORDER BY id DESC LIMIT 20").bind(uid).all()).results || [];
        let kvStatus = "Sin device_id vinculado";
        try {
          const u = await env.DB.prepare("SELECT device_id, tier, expires_at_ms, is_blocked, role FROM users WHERE id = ?").bind(uid).first();
          if (u && u.device_id && env.LICENSES_KV) {
            const kv = await env.LICENSES_KV.get(`dev:${u.device_id}`, { type: "json" });
            kvStatus = kv ? `KV activo: ${String(kv.tier || "none").toUpperCase()} (${kv.blocked ? "BLOQ" : "OK"})` : "DESFASE: sin clave en KV";
          }
        } catch (_) {}
        return json({
          ok: true,
          account: {
            usdCents: Number(acct.usd_cents || 0),
            promoCents: Number(acct.promo_cents || 0),
            dpTokens: Number(acct.dp_tokens || 0),
            vipLevel: Number(acct.vip_level || 0),
            isFrozen: Number(acct.is_frozen || 0) === 1
          },
          passes,
          transactions,
          kvStatus
        });
      }
      if (url.pathname === "/admin/wallet-adjust-220" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureWalletSchema220(env.DB);
        const b = await request.json().catch(() => ({}));
        const uid = Number(b.userId || 0);
        const note = String(b.note || "").trim().slice(0, 180);
        if (!uid || note.length < 3) return json({ error: "Usuario y motivo obligatorio (mín. 3 chars)." }, 400);
        const acct = await ensureWalletAccount220(env.DB, uid);
        const now = Date.now();
        if (typeof b.freeze === "boolean") {
          await env.DB.prepare("UPDATE dp_wallet_accounts_220 SET is_frozen = ?, updated_at_ms = ? WHERE user_id = ?").bind(b.freeze ? 1 : 0, now, uid).run();
          await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'admin_freeze', 'status', ?, ?, ?)")
            .bind(`adm_frz:${uid}:${now}`, uid, b.freeze ? 1 : 0, note, now).run();
          return json({ ok: true, frozen: b.freeze });
        }
        const asset = String(b.asset || "usd_cents");
        const amt = Math.round(Number(b.amount || 0));
        if (asset.startsWith("pass_")) {
          const hrsMap = { pass_12h: 12, pass_24h: 24, pass_48h: 48, pass_7d: 168 };
          const hrs = hrsMap[asset] || 24;
          await env.DB.prepare("INSERT INTO dp_user_passes_220 (user_id, pass_code, title, tier, duration_hours, status, source, created_at_ms) VALUES (?, ?, ?, 'pro', ?, 'stored', 'admin', ?)")
            .bind(uid, asset, `${hrs}h PRO (Admin)`, hrs, now).run();
          await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'admin_grant', 'pass', ?, ?, ?)")
            .bind(`adm_pass:${uid}:${now}:${crypto.randomUUID().slice(0, 6)}`, uid, hrs, note, now).run();
          return json({ ok: true });
        }
        if (!["usd_cents", "promo_cents", "dp_tokens"].includes(asset) || amt === 0) return json({ error: "Activo o monto inválido." }, 400);
        const curVal = Number(acct[asset] || 0);
        if (curVal + amt < 0) return json({ error: "El ajuste dejaría el saldo negativo." }, 400);
        await env.DB.prepare(`UPDATE dp_wallet_accounts_220 SET ${asset} = ${asset} + ?, updated_at_ms = ? WHERE user_id = ?`).bind(amt, now, uid).run();
        await env.DB.prepare("INSERT INTO dp_wallet_tx_220 (tx_ref, user_id, counterparty_id, kind, asset, amount, note, created_at_ms) VALUES (?, ?, 0, 'admin_adjust', ?, ?, ?, ?)")
          .bind(`adm_adj:${uid}:${now}:${crypto.randomUUID().slice(0, 6)}`, uid, asset, amt, note, now).run();
        return json({ ok: true });
      }
      if (url.pathname === "/admin/store-catalog-220" && request.method === "GET") {
        await ensureWalletSchema220(env.DB);
        const items = (await env.DB.prepare("SELECT * FROM dp_store_catalog_220 ORDER BY sort_order ASC, id ASC").all()).results || [];
        return json({ ok: true, items });
      }
      if (url.pathname === "/admin/store-catalog-220" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureWalletSchema220(env.DB);
        const b = await request.json().catch(() => ({}));
        if (Number(b.deleteId || 0) > 0) {
          await env.DB.prepare("DELETE FROM dp_store_catalog_220 WHERE id = ?").bind(Number(b.deleteId)).run();
          return json({ ok: true });
        }
        if (Number(b.toggleId || 0) > 0) {
          await env.DB.prepare("UPDATE dp_store_catalog_220 SET active = ?, updated_at_ms = ? WHERE id = ?").bind(b.active ? 1 : 0, Date.now(), Number(b.toggleId)).run();
          return json({ ok: true });
        }
        const key = String(b.itemKey || "").trim().replace(/[^a-zA-Z0-9_-]/g, "").slice(0, 48);
        const title = String(b.title || "").trim().slice(0, 80);
        if (!key || !title) return json({ error: "Clave y título requeridos." }, 400);
        const now = Date.now();
        if (b.id) {
          await env.DB.prepare(
            "UPDATE dp_store_catalog_220 SET item_key=?, category=?, title=?, description=?, icon=?, badge=?, price_usd_cents=?, price_tokens=?, price_diamonds=?, payload_json=?, active=1, updated_at_ms=? WHERE id=?"
          ).bind(key, String(b.category || "pass"), title, String(b.description || "").slice(0, 200), String(b.icon || "🛍️").slice(0, 8), String(b.badge || "").slice(0, 16), Math.max(0, Number(b.priceUsdCents || 0)), Math.max(0, Number(b.priceTokens || 0)), Math.max(0, Number(b.priceDiamonds || 0)), String(b.payloadJson || "{}"), now, Number(b.id)).run();
        } else {
          await env.DB.prepare(
            "INSERT INTO dp_store_catalog_220 (item_key, category, title, description, icon, badge, price_usd_cents, price_tokens, price_diamonds, payload_json, sort_order, active, updated_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 20, 1, ?) ON CONFLICT(item_key) DO UPDATE SET category=excluded.category, title=excluded.title, description=excluded.description, icon=excluded.icon, badge=excluded.badge, price_usd_cents=excluded.price_usd_cents, price_tokens=excluded.price_tokens, price_diamonds=excluded.price_diamonds, payload_json=excluded.payload_json, active=1, updated_at_ms=excluded.updated_at_ms"
          ).bind(key, String(b.category || "pass"), title, String(b.description || "").slice(0, 200), String(b.icon || "🛍️").slice(0, 8), String(b.badge || "").slice(0, 16), Math.max(0, Number(b.priceUsdCents || 0)), Math.max(0, Number(b.priceTokens || 0)), Math.max(0, Number(b.priceDiamonds || 0)), String(b.payloadJson || "{}"), now).run();
        }
        return json({ ok: true });
      }
      if (url.pathname === "/admin/gift-drop-220" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureWalletSchema220(env.DB);
        const b = await request.json().catch(() => ({}));
        if (Number(b.deleteId || 0) > 0) {
          await env.DB.prepare("DELETE FROM dp_gift_drops_220 WHERE id = ?").bind(Number(b.deleteId)).run();
          return json({ ok: true });
        }
        const rawCode = String(b.code || "").trim().toUpperCase().replace(/[^A-Z0-9-]/g, "").slice(0, 20);
        const code = rawCode || ("GIFT-" + generateClanInviteCode());
        const title = String(b.title || "Regalo DashPilot").trim().slice(0, 64);
        const rType = ["dp_tokens", "promo_cents", "pass_hours", "diamonds"].includes(b.rewardType) ? b.rewardType : "dp_tokens";
        const rVal = Math.max(1, Math.min(50000, Math.round(Number(b.rewardValue || 100))));
        const maxC = Math.max(1, Math.min(500, Math.round(Number(b.maxClaims || 10))));
        const days = Math.max(1, Math.min(90, Math.round(Number(b.days || 7))));
        const now = Date.now();
        await env.DB.prepare(
          "INSERT INTO dp_gift_drops_220 (code, creator_user_id, title, reward_type, reward_value, reward_tier, max_claims, claimed_count, message, expires_at_ms, active, created_at_ms) VALUES (?, 0, ?, ?, ?, 'pro', ?, 0, '', ?, 1, ?)"
        ).bind(code, title, rType, rVal, maxC, now + days * 86400000, now).run();
        return json({ ok: true, code });
      }
      if (url.pathname === "/admin/sales-plans-224" && request.method === "GET") {
        await ensureSalesSchema224(env.DB);
        const plans = (await env.DB.prepare("SELECT * FROM dp_billing_plans_224 ORDER BY sort_order ASC, amount_cents ASC").all()).results || [];
        return json({ ok: true, plans });
      }
      if (url.pathname === "/admin/sales-plans-224" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureSalesSchema224(env.DB);
        const b = await request.json().catch(() => ({}));
        if (b.deletePlanId) {
          await env.DB.prepare("DELETE FROM dp_billing_plans_224 WHERE plan_id = ?").bind(String(b.deletePlanId)).run();
          return json({ ok: true });
        }
        if (b.togglePlanId) {
          await env.DB.prepare("UPDATE dp_billing_plans_224 SET active = ?, updated_at_ms = ? WHERE plan_id = ?").bind(b.active ? 1 : 0, Date.now(), String(b.togglePlanId)).run();
          return json({ ok: true });
        }
        const planId = String(b.planId || "").trim().toLowerCase().replace(/[^a-z0-9_-]/g, "").slice(0, 48);
        const tier = ["basic", "pro", "elite"].includes(b.tier) ? b.tier : "pro";
        const duration = ["hourly", "daily", "weekly", "monthly", "annual"].includes(b.duration) ? b.duration : "monthly";
        const durationHours = Math.max(1, Math.min(87600, Math.round(Number(b.durationHours || 24))));
        const amountCents = Math.max(50, Math.min(100000, Math.round(Number(b.amountCents || 0))));
        const label = String(b.label || "").trim().slice(0, 48);
        const name = String(b.name || "").trim().slice(0, 96) || `DashPilotAuto ${tier.toUpperCase()} - ${label || planId}`;
        const badge = String(b.badge || "").trim().slice(0, 24);
        const icon = String(b.icon || DEFAULT_PLAN_ICONS_224[tier] || "⭐").trim().slice(0, 8) || "⭐";
        const sortOrder = Math.max(0, Math.min(999, Math.round(Number(b.sortOrder || 10))));
        if (!planId || !label) return json({ error: "ID de plan y etiqueta son obligatorios." }, 400);
        const now = Date.now();
        const origId = String(b.originalPlanId || "").trim();
        if (origId && origId !== planId) {
          await env.DB.prepare("DELETE FROM dp_billing_plans_224 WHERE plan_id = ?").bind(origId).run();
        }
        await env.DB.prepare(
          `INSERT INTO dp_billing_plans_224 (plan_id, tier, duration, duration_hours, label, name, amount_cents, badge, icon, sort_order, active, updated_at_ms)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)
           ON CONFLICT(plan_id) DO UPDATE SET tier=excluded.tier, duration=excluded.duration, duration_hours=excluded.duration_hours, label=excluded.label, name=excluded.name, amount_cents=excluded.amount_cents, badge=excluded.badge, icon=excluded.icon, sort_order=excluded.sort_order, active=1, updated_at_ms=excluded.updated_at_ms`
        ).bind(planId, tier, duration, durationHours, label, name, amountCents, badge, icon, sortOrder, now).run();
        return json({ ok: true, planId });
      }
      if (url.pathname === "/admin/sales-topups-224" && request.method === "GET") {
        await ensureSalesSchema224(env.DB);
        const packs = (await env.DB.prepare("SELECT * FROM dp_topup_packs_224 ORDER BY sort_order ASC, amount_cents ASC").all()).results || [];
        return json({ ok: true, packs });
      }
      if (url.pathname === "/admin/sales-topups-224" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureSalesSchema224(env.DB);
        const b = await request.json().catch(() => ({}));
        if (Number(b.deleteId || 0) > 0) {
          await env.DB.prepare("DELETE FROM dp_topup_packs_224 WHERE id = ?").bind(Number(b.deleteId)).run();
          return json({ ok: true });
        }
        if (Number(b.toggleId || 0) > 0) {
          await env.DB.prepare("UPDATE dp_topup_packs_224 SET active = ?, updated_at_ms = ? WHERE id = ?").bind(b.active ? 1 : 0, Date.now(), Number(b.toggleId)).run();
          return json({ ok: true });
        }
        const title = String(b.title || "").trim().slice(0, 64);
        const icon = String(b.icon || "💵").trim().slice(0, 8) || "💵";
        const badge = String(b.badge || "").trim().slice(0, 20);
        const amountCents = Math.round(Number(b.amountCents || 0));
        const sortOrder = Math.max(0, Math.min(999, Math.round(Number(b.sortOrder || 0))));
        if (!title || amountCents < 500 || amountCents > 25000) return json({ error: "Título y monto entre $5 y $250 son obligatorios." }, 400);
        const now = Date.now();
        if (b.id) {
          await env.DB.prepare("UPDATE dp_topup_packs_224 SET title=?, icon=?, badge=?, amount_cents=?, sort_order=?, active=1, updated_at_ms=? WHERE id=?")
            .bind(title, icon, badge, amountCents, sortOrder, now, Number(b.id)).run();
        } else {
          await env.DB.prepare("INSERT INTO dp_topup_packs_224 (title, icon, badge, amount_cents, sort_order, active, updated_at_ms) VALUES (?, ?, ?, ?, ?, 1, ?)")
            .bind(title, icon, badge, amountCents, sortOrder, now).run();
        }
        return json({ ok: true });
      }
      if (url.pathname === "/admin/ux-config-220" && request.method === "GET") {
        const cfg = await getConfigMap(env);
        return json({ ok: true, config: getUxConfig220(cfg) });
      }
      if (url.pathname === "/admin/ux-config-220" && request.method === "POST") {
        if (role !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        const clean = {
          ...DEFAULT_UX_CONFIG_220,
          enabled: Boolean(b.enabled),
          tourVersion: Math.max(1, Math.min(999, Math.round(Number(b.tourVersion || 1)))),
          welcomeTitleEs: String(b.welcomeTitleEs || DEFAULT_UX_CONFIG_220.welcomeTitleEs).slice(0, 120),
          welcomeTitleEn: String(b.welcomeTitleEn || DEFAULT_UX_CONFIG_220.welcomeTitleEn).slice(0, 120),
          steps: Array.isArray(b.steps) && b.steps.length ? b.steps.slice(0, 8) : DEFAULT_UX_CONFIG_220.steps,
          tabBadges: b.tabBadges && typeof b.tabBadges === "object" ? b.tabBadges : DEFAULT_UX_CONFIG_220.tabBadges
        };
        await env.DB.prepare("INSERT INTO app_config (key, value) VALUES ('onboarding_ux_json', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")
          .bind(JSON.stringify(clean)).run();
        return json({ ok: true, config: clean });
      }
      if (url.pathname === "/admin/ocr-rules" && request.method === "GET") {
        const config = await getConfigMap(env);
        return json({ ok: true, rules: getOcrRulesFromConfig(config), defaults: DEFAULT_OCR_RULES });
      }
      if (url.pathname === "/admin/ocr-rules" && request.method === "POST") {
        if (adminRole(request, env) !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        try {
          const clean = sanitizeOcrRules(b.rules || b);
          await env.DB.prepare("INSERT INTO app_config (key, value) VALUES ('ocr_rules_json', ?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")
            .bind(JSON.stringify(clean)).run();
          return json({ ok: true, rules: clean });
        } catch (err) {
          return json({ error: String(err?.message || "Reglas OCR inválidas") }, 400);
        }
      }
      if (url.pathname === "/admin/ocr-telemetry" && request.method === "GET") {
        await ensureSecuritySchema(env.DB);
        const since7d = Date.now() - 7 * 86400000;
        const summary = (await env.DB.prepare(
          "SELECT app_pkg, app_version, screen_type, reason, COUNT(*) AS hits, MAX(created_at_ms) AS last_seen_ms FROM ocr_miss_telemetry WHERE created_at_ms >= ? GROUP BY app_pkg, app_version, screen_type, reason ORDER BY hits DESC LIMIT 30"
        ).bind(since7d).all()).results || [];
        const total7d = (await env.DB.prepare("SELECT COUNT(*) AS cnt FROM ocr_miss_telemetry WHERE created_at_ms >= ?").bind(since7d).first())?.cnt || 0;
        return json({ ok: true, periodDays: 7, total7d: Number(total7d), summary });
      }
      if (url.pathname === "/admin/churn-config" && request.method === "GET") {
        const config = await getConfigMap(env);
        return json({ ok: true, config: getChurnConfig(config), defaults: DEFAULT_CHURN_CONFIG });
      }
      if (url.pathname === "/admin/churn-config" && request.method === "POST") {
        if (adminRole(request, env) !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        const clean = sanitizeChurnConfig(b.config || b);
        await env.DB.prepare("INSERT INTO app_config (key, value) VALUES ('churn_config_json', ?) ON CONFLICT(key) DO UPDATE SET value=excluded.value")
          .bind(JSON.stringify(clean)).run();
        return json({ ok: true, config: clean });
      }
      if (url.pathname === "/admin/churn-stats" && request.method === "GET") {
        await ensureSecuritySchema(env.DB);
        const since30d = Date.now() - 30 * 86400000;
        const agg = (await env.DB.prepare(
          `SELECT
             COUNT(*) AS emitted,
             SUM(CASE WHEN COALESCE(c.used_count,0) > 0 THEN 1 ELSE 0 END) AS redeemed
           FROM dp_churn_offers o
           LEFT JOIN coupons c ON c.code = o.coupon_code
           WHERE o.created_at_ms >= ?`
        ).bind(since30d).first()) || {};
        const recent = (await env.DB.prepare(
          `SELECT o.user_id, o.trigger_type, o.coupon_code, o.reward_type, o.reward_value, o.time_unit, o.expires_at_ms, o.created_at_ms,
                  COALESCE(c.used_count,0) AS used_count
           FROM dp_churn_offers o
           LEFT JOIN coupons c ON c.code = o.coupon_code
           ORDER BY o.id DESC LIMIT 15`
        ).all()).results || [];
        const emitted = Number(agg.emitted || 0);
        const redeemed = Number(agg.redeemed || 0);
        return json({
          ok: true,
          periodDays: 30,
          emitted,
          redeemed,
          conversionPct: emitted > 0 ? Number(((redeemed / emitted) * 100).toFixed(1)) : 0,
          recent
        });
      }
      if (url.pathname === "/admin/activity-pro" && request.method === "GET") {
        await ensureAccountPro(env.DB);
        return json({events:(await env.DB.prepare("SELECT actor,route,status,created_at_ms FROM dp_admin_activity ORDER BY id DESC LIMIT 200").all()).results||[]});
      }
      if (url.pathname === "/admin/revoke-session" && request.method === "POST") {
        const b = await request.json().catch(()=>({})); const id=Number(b.userId);
        if (!Number.isSafeInteger(id)||id<=0||b.confirm!==true) return json({error:"Confirma el usuario"},400);
        const r=await env.DB.prepare("UPDATE users SET session_token='' WHERE id=?").bind(id).run();
        if(r.meta?.changes!==1) return json({error:"Usuario no encontrado"},404);
        await accountEvent(env,id,"Sesión revocada por soporte");
        return json({ok:true});
      }
      if (url.pathname === "/admin/export-summary" && request.method === "GET") {
        const members=(await env.DB.prepare("SELECT id,username,tier,expires_at_ms,is_blocked FROM users ORDER BY id DESC LIMIT 500").all()).results||[];
        const payments=(await env.DB.prepare("SELECT plan_id,tier,amount_cents,duration_hours,created_at_ms FROM payments ORDER BY id DESC LIMIT 500").all()).results||[];
        const config=await getConfigMap(env);
        const policy=Object.fromEntries(["maintenance_mode","minimum_version_code","release_notes","referral_reward_hours","login_banner_title","login_banner_text"].filter(k=>k in config).map(k=>[k,config[k]]));
        return json({exportedAtMs:Date.now(),limitPerTable:500,members,payments,policy});
      }

      const logAdminAction = async (actionType, target, details) => {
        try {
          await ensureSecuritySchema(env.DB);
          await env.DB.prepare(
            "INSERT INTO admin_audit_logs (action_type, target, details, created_at_ms) VALUES (?, ?, ?, ?)"
          ).bind(String(actionType || "admin"), String(target || ""), String(details || ""), Date.now()).run();
        } catch (_) {}
      };

      if (request.method === "GET" && url.pathname === "/admin/audit-metrics") {
        await ensureSecuritySchema(env.DB);
        const now = Date.now();
        const dayMs = 24 * 3600 * 1000;
        const revTodayRow = await env.DB.prepare("SELECT COALESCE(SUM(amount_cents), 0) AS s FROM payments WHERE created_at_ms >= ?").bind(now - dayMs).first();
        const rev7dRow = await env.DB.prepare("SELECT COALESCE(SUM(amount_cents), 0) AS s FROM payments WHERE created_at_ms >= ?").bind(now - 7 * dayMs).first();
        const rev30dRow = await env.DB.prepare("SELECT COALESCE(SUM(amount_cents), 0) AS s FROM payments WHERE created_at_ms >= ?").bind(now - 30 * dayMs).first();
        const totalUsersRow = await env.DB.prepare("SELECT COUNT(*) AS c FROM users").first();
        const proUsersRow = await env.DB.prepare("SELECT COUNT(*) AS c FROM users WHERE LOWER(COALESCE(tier, 'none')) IN ('pro','elite','basic') AND (expires_at_ms = 0 OR expires_at_ms > ?)").bind(now).first();
        const totalUsers = Number(totalUsersRow?.c || 0);
        const proUsers = Number(proUsersRow?.c || 0);
        const freeUsers = Math.max(0, totalUsers - proUsers);
        const conversionPct = totalUsers > 0 ? (proUsers * 100.0 / totalUsers) : 0;
        const logs = (await env.DB.prepare("SELECT * FROM admin_audit_logs ORDER BY id DESC LIMIT 200").all()).results || [];
        return json({
          ok: true,
          metrics: {
            revToday: Number(revTodayRow?.s || 0) / 100,
            rev7d: Number(rev7dRow?.s || 0) / 100,
            rev30d: Number(rev30dRow?.s || 0) / 100,
            totalUsers,
            proUsers,
            freeUsers,
            conversionPct
          },
          logs
        });
      }

      if (request.method === "POST" && url.pathname === "/admin/reveal-reset-code") {
        const b = await request.json().catch(() => ({}));
        const id = Number(b.userId);
        if (!Number.isSafeInteger(id) || id <= 0 || b.identityVerified !== true)
          return json({error:"Verificación de identidad requerida"},400);
        if (role !== "owner") return json({error:"Solo owner"},403);
        if (!await reserveAuthAttempt(request,env,"admin2126-recovery",5)) return json({error:"Demasiados intentos"},429);
        const stepUp = await consumeOtp215(request,env,role);
        if (!stepUp.ok) return json({error:"TOTP inválido o utilizado"},403);
        const u = await env.DB.prepare("SELECT reset_code, reset_expires_ms FROM users WHERE id = ?").bind(id).first();
        if (!u || !u.reset_code || Number(u.reset_expires_ms || 0) <= Date.now())
          return json({error:"No hay código vigente"},404);
        await logAdminAction("recovery", String(id), "Consulta individual de código temporal");
        return json({code:String(u.reset_code)});
      }

      if (request.method === "GET" && (url.pathname === "/admin/dashboard" || url.pathname === "/admin/users")) {
        const rawUsers = (await env.DB.prepare("SELECT * FROM users ORDER BY id DESC LIMIT 300").all()).results || [];
        const fields = "id username email name phone device_id tier expires_at_ms trial_used is_blocked blocked_until_ms total_earnings accepted_orders xp_points user_level diamonds rank_tier referral_code referral_count role is_verified last_seen_ms session_started_ms session_duration_ms daily_online_ms app_version device_model autoclick_accept autoclick_reject autoclick_nav autoclick_msg reset_expires_ms created_at_ms".split(" ");
        const users = rawUsers.map(u => Object.fromEntries(fields.filter(k => k in u).map(k => [k, u[k]])));
        const payments = (await env.DB.prepare("SELECT * FROM payments ORDER BY id DESC LIMIT 100").all()).results || [];
        const announcements = (await env.DB.prepare("SELECT * FROM announcements ORDER BY id DESC LIMIT 30").all()).results || [];
        const coupons = (await env.DB.prepare("SELECT * FROM coupons ORDER BY id DESC LIMIT 100").all()).results || [];
        const missions = (await env.DB.prepare("SELECT * FROM daily_missions ORDER BY id DESC LIMIT 50").all()).results || [];
        const config = await getConfigMap(env);
        return json({ users, payments, announcements, coupons, missions, config });
      }

      if (request.method === "POST" && url.pathname === "/admin/create-user") {
        const { username = "", email, password, name = "", phone = "", deviceId = "", tier = "none", hours = 0 } = await request.json();
        if (typeof email !== "string" || !email.includes("@") || typeof password !== "string" || password.length < 8 || !/[A-Z]/.test(password) || !/[0-9]/.test(password)) return json({ error: "Correo y contraseña de 8 caracteres, mayúscula y número requeridos." }, 400);
        if (!["none","basic","pro","elite"].includes(tier) || !Number.isFinite(Number(hours)) || Number(hours) < 0 || Number(hours) > 8760) return json({error:"Plan u horas inválidos."},400);
        const cleanEmail = email.trim().toLowerCase();
        const cleanUser = (username.trim() || generateUsername()).toUpperCase();
        const exists = await env.DB.prepare("SELECT id FROM users WHERE email = ? OR UPPER(username) = ?").bind(cleanEmail, cleanUser).first();
        if (exists) return json({ error: "Ese correo o ID de usuario ya existe." }, 409);

        const passHash = await hashPassword(password);
        const myCode = generateReferralCode(cleanUser);
        const expiresAtMs = hours > 0 ? Date.now() + Number(hours) * 3600000 : 0;
        const activeTier = hours > 0 ? (tier === "none" ? "pro" : tier) : "none";

        await env.DB.prepare(
          `INSERT INTO users (username, email, password_hash, name, phone, device_id, tier, expires_at_ms, referral_code, rank_tier, user_level, diamonds, role, created_at_ms)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'Bronce', 1, 0, 'user', ?)`
        ).bind(cleanUser, cleanEmail, passHash, name.trim(), (phone || "").trim(), deviceId.trim(), activeTier, expiresAtMs, myCode, Date.now()).run();

        if (deviceId && expiresAtMs > 0) {
          await syncKvAndDb(env, { deviceId: deviceId.trim(), email: cleanEmail, tier: activeTier, expiresAtMs, trialUsed: false, isTrial: false, isBlocked: false });
        }
        await logAdminAction("user", cleanEmail, "Cuenta creada");
        return json({ ok: true, username: cleanUser, email: cleanEmail });
      }

      if (request.method === "POST" && url.pathname === "/admin/edit-user") {
        const b = await request.json();
        const u = await env.DB.prepare("SELECT * FROM users WHERE id = ?").bind(b.id).first();
        if (!u) return json({ error: "Usuario no encontrado" }, 404);

        if (b.password && (typeof b.password !== "string" || b.password.length < 8 || !/[A-Z]/.test(b.password) || !/[0-9]/.test(b.password))) return json({error:"Contraseña: mínimo 8 caracteres, mayúscula y número."},400);
        if (!["user","admin"].includes(b.role) || !["none","basic","pro","elite"].includes(b.tier) || typeof b.email !== "string" || !b.email.includes("@")) return json({error:"Rol, plan o correo inválido."},400);
        const newPassHash = b.password ? await hashPassword(b.password) : u.password_hash;
        const baseExp = Math.max(Date.now(), Number(u.expires_at_ms || 0));
        const newExp = Number(b.addHours || 0) !== 0 ? Math.max(0, baseExp + Number(b.addHours) * 3600000) : Number(u.expires_at_ms || 0);
        if (b.blockHours != null && (!Number.isFinite(Number(b.blockHours)) || Number(b.blockHours) < 0 || Number(b.blockHours) > 8760)) return json({ error: "Bloqueo temporal inválido." }, 400);
        if (!Number.isFinite(Number(b.addHours || 0)) || Math.abs(Number(b.addHours || 0)) > 8760) return json({ error: "Horas inválidas." }, 400);
        const blockedUntilMs = b.blockHours == null ? Number(u.blocked_until_ms || 0) : (Number(b.blockHours) > 0 ? Date.now() + Number(b.blockHours) * 3600000 : 0);

        await env.DB.prepare(
          `UPDATE users SET username=?, role=?, email=?, password_hash=?, name=?, phone=?, device_id=?, tier=?, expires_at_ms=?, is_blocked=?, blocked_until_ms=?, total_earnings=?, accepted_orders=?, xp_points=?, user_level=?, diamonds=?, rank_tier=?, referral_code=?, referral_count=?, is_verified=? WHERE id=?`
        ).bind(
          (b.username || u.username || `DP-${u.id}`).toUpperCase(), b.role || "user", b.email.toLowerCase(),
          newPassHash, b.name, b.phone, b.deviceId, b.tier, newExp, b.isBlocked ? 1 : 0, blockedUntilMs,
          Number(b.totalEarnings || 0), Number(b.acceptedOrders || 0), Number(b.xpPoints || 0),
          computeProgressionFromXp(b.xpPoints).level,
          Number(b.diamonds || 0),
          computeProgressionFromXp(b.xpPoints).rankTier,
          b.referralCode || u.referral_code || "", Number(b.referralCount || 0), b.isVerified ? 1 : 0, b.id
        ).run();

        if (b.deviceId) {
          await syncKvAndDb(env, {
            deviceId: b.deviceId, email: b.email, tier: b.tier, expiresAtMs: newExp,
            trialUsed: !!u.trial_used, isTrial: false, isBlocked: !!b.isBlocked, blockedUntilMs
          });
        }
        if (Number(u.expires_at_ms||0)!==newExp || u.tier!==b.tier) await accountEvent(env,u.id,"Membresía modificada por administración");
        if (!!u.is_blocked!==!!b.isBlocked || Number(u.blocked_until_ms||0)!==blockedUntilMs) await accountEvent(env,u.id,b.isBlocked||blockedUntilMs>Date.now()?"Membresía suspendida":"Membresía reactivada");
        await logAdminAction("user", b.email, "Cuenta editada");
        return json({ ok: true });
      }

      if (request.method === "POST" && url.pathname === "/admin/grant") {
        const { email = "", deviceId = "", tier = "pro", hours = 24 } = await request.json();
        const n = Number(hours);
        if (!Number.isFinite(n) || n <= 0 || n > 8760 || !["basic","pro","elite"].includes(tier)) return json({error:"Plan u horas inválidos."},400);
        const u = email ? await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email.toLowerCase()).first() : null;
        if (!u || (deviceId && deviceId !== u.device_id)) return json({error:"Usuario o dispositivo no coincide."},404);
        if (u.is_blocked || Number(u.blocked_until_ms || 0) > Date.now()) return json({error:"Desbloquea primero la cuenta de forma explícita."},409);
        const targetDev = u.device_id || "";
        const prev = targetDev ? ((await env.LICENSES_KV.get(`dev:${targetDev}`, { type: "json" })) || {}) : {};
        if (prev.blocked && (!prev.blockedUntilMs || prev.blockedUntilMs > Date.now())) return json({error:"Licencia bloqueada; revisa el estado."},409);
        const expiresAtMs = Math.max(Date.now(), Number(u.expires_at_ms || 0), Number(prev.expiresAtMs || 0)) + n * 3600000;
        await syncKvAndDb(env, { deviceId: targetDev, email: u.email, tier, expiresAtMs, trialUsed: true, isTrial: false, isBlocked: false });
        await accountEvent(env,u.id,"Membresía renovada: "+tier+" / "+n+" horas");
        await logAdminAction("user", email || targetDev, "Otorgó +" + Number(hours) + "h (" + tier + ")");
        return json({ ok: true, expiresAtMs });
      }

      if (request.method === "POST" && url.pathname === "/admin/delete-user") {
        const { email = "", deviceId = "" } = await request.json();
        const u = email ? await env.DB.prepare("SELECT * FROM users WHERE email = ?").bind(email.toLowerCase()).first() : null;
        if (!u || (deviceId && deviceId !== u.device_id)) return json({ error: "Usuario o dispositivo no coincide." },404);
        await communitySchema212(env.DB);
        await purgeCompanion213(env.DB,u.id);
        await env.DB.batch([
          env.DB.prepare("DELETE FROM dp_roadmap_votes_212 WHERE user_id=?").bind(u.id),
          env.DB.prepare("DELETE FROM dp_outages_212 WHERE user_id=?").bind(u.id),
          env.DB.prepare("DELETE FROM users WHERE id = ?").bind(u.id)
        ]);
        if (u.device_id) await env.LICENSES_KV.delete(`dev:${u.device_id}`);
        await logAdminAction("user", u.email, "Cuenta eliminada");
        return json({ ok: true });
      }

      if (request.method === "POST" && url.pathname === "/admin/announcement") {
        await ensureSecuritySchema(env.DB);
        const { id = 0, deleteId = 0, title = "", message = "", actionUrl = "", target = "global", style = "info", expiresHours = 0, startsAtMs = 0, clearAll = false } = await request.json();
        if (deleteId > 0) {
          await env.DB.prepare("DELETE FROM announcements WHERE id = ?").bind(deleteId).run();
          return json({ ok: true });
        }
        if (clearAll) {
          await env.DB.prepare("UPDATE announcements SET active = 0").run();
          return json({ ok: true });
        }
        const start = Number(startsAtMs || 0);
        if (!Number.isSafeInteger(start) || start < 0 || start > Date.now()+366*86400000 || !Number.isFinite(Number(expiresHours)) || Number(expiresHours)<0 || Number(expiresHours)>8760) return json({error:"Programación inválida"},400);
        const expMs = Number(expiresHours || 0) > 0 ? (Math.max(Date.now(),start) + Number(expiresHours) * 3600000) : 0;
        if (id > 0) {
          await env.DB.prepare("UPDATE announcements SET title=?, message=?, target=?, action_url=?, style=?, expires_at_ms=?, starts_at_ms=?, active=1 WHERE id=?").bind(title, message, target, actionUrl, style, expMs, start, id).run();
        } else if (title && message) {
          await env.DB.prepare("INSERT INTO announcements (title, message, target, action_url, style, expires_at_ms, starts_at_ms, active, created_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?, 1, ?)").bind(title, message, target, actionUrl, style, expMs, start, Date.now()).run();
          await logAdminAction("announcement", target + "/" + style, "Publicó anuncio: " + title);
        }
        return json({ ok: true });
      }



      if (request.method === "POST" && url.pathname === "/admin/mission") {
        const { deleteId = 0, title = "", description = "", targetOrders = 5, rewardXp = 100, rewardDiamonds = 25 } = await request.json();
        if (deleteId > 0) {
          await env.DB.prepare("DELETE FROM daily_missions WHERE id = ?").bind(deleteId).run();
          return json({ ok: true });
        }
        if (!title.trim()) return json({ error: "Título requerido." }, 400);
        await env.DB.prepare(
          `INSERT INTO daily_missions (title, description, target_orders, reward_xp, reward_diamonds, active, created_at_ms)
           VALUES (?, ?, ?, ?, ?, 1, ?)`
        ).bind(title.trim(), description.trim(), Math.max(1, Number(targetOrders)), Math.max(0, Number(rewardXp)), Math.max(0, Number(rewardDiamonds)), Date.now()).run();
        return json({ ok: true });
      }

      if (request.method === "POST" && url.pathname === "/admin/new-season") {
        const cfg = await getConfigMap(env);
        const curSeason = Number(cfg.season_number || 1);
        const top3 = (await env.DB.prepare(
          "SELECT * FROM users WHERE is_blocked = 0 AND total_earnings > 0 ORDER BY total_earnings DESC, xp_points DESC LIMIT 3"
        ).all()).results || [];
        const bonusHours = [72, 48, 24];
        for (let i = 0; i < top3.length; i++) {
          const u = top3[i];
          const addMs = bonusHours[i] * 3600000;
          const newExp = Math.max(Date.now(), Number(u.expires_at_ms || 0)) + addMs;
          const tier = u.tier && u.tier !== "none" ? u.tier : "pro";
          await env.DB.prepare("UPDATE users SET season_wins = season_wins + 1, diamonds = diamonds + 100 WHERE id = ?").bind(u.id).run();
          await syncKvAndDb(env, { deviceId: u.device_id, email: u.email, tier, expiresAtMs: newExp, trialUsed: !!u.trial_used, isTrial: false, isBlocked: !!u.is_blocked });
        }
        await env.DB.prepare("UPDATE users SET total_earnings = 0, accepted_orders = 0").run();
        const nextSeason = curSeason + 1;
        await env.DB.prepare(
          "INSERT INTO app_config (key, value) VALUES ('season_number', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value"
        ).bind(String(nextSeason)).run();
        return json({ ok: true, newSeason: nextSeason, rewarded: top3.length });
      }

      if (request.method === "POST" && url.pathname === "/admin/coupon") {
        await ensureSecuritySchema(env.DB);
        const { deleteId = 0, code = "", discountPercent = 0, rewardType = "percent", rewardValue = 0, timeUnit = "hours", rewardTier = "pro", maxUses = 50, days = 0 } = await request.json();
        if (deleteId > 0) {
          await env.DB.prepare("DELETE FROM coupons WHERE id = ?").bind(deleteId).run();
          return json({ ok: true });
        }
        const cleanCode = code.trim().toUpperCase();
        const rType = String(rewardType || "percent");
        const rVal = Math.max(0.01, Number(rewardValue || discountPercent || 10));
        const pct = rType === "percent" ? Math.min(95, Math.max(1, Math.round(rVal))) : 0;
        if (!cleanCode) return json({ error: "Código requerido." }, 400);
        const expMs = Number(days || 0) > 0 ? Date.now() + Number(days) * 86400000 : 0;
        await env.DB.prepare(
          `INSERT INTO coupons (code, discount_percent, reward_type, reward_value, time_unit, reward_tier, max_uses, used_count, expires_at_ms, active, created_at_ms)
           VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?, 1, ?)
           ON CONFLICT(code) DO UPDATE SET discount_percent=excluded.discount_percent, reward_type=excluded.reward_type, reward_value=excluded.reward_value, time_unit=excluded.time_unit, reward_tier=excluded.reward_tier, max_uses=excluded.max_uses, expires_at_ms=excluded.expires_at_ms, active=1`
        ).bind(cleanCode, pct, rType, rVal, String(timeUnit || "hours"), String(rewardTier || "pro"), Math.max(1, Number(maxUses || 50)), expMs, Date.now()).run();
        await logAdminAction("user", "Cupón " + cleanCode, "Tipo: " + rType + " | Valor: " + rVal + " " + timeUnit);
        return json({ ok: true, code: cleanCode, rewardType: rType, rewardValue: rVal });
      }

      if (request.method === "GET" && url.pathname === "/admin/alerts") {
        await ensureSecuritySchema(env.DB);
        const rows = await env.DB.prepare("SELECT * FROM security_alerts ORDER BY resolved ASC, created_at DESC LIMIT 80").all();
        return json({ ok: true, alerts: rows.results || [] });
      }
      if (request.method === "POST" && url.pathname === "/admin/resolve-alert") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        await env.DB.prepare("UPDATE security_alerts SET resolved = 1 WHERE id = ?").bind(Number(b.id || 0)).run();
        await logAdminAction("alert", "Alerta #" + Number(b.id || 0), "Alerta marcada como resuelta");
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/resolve-all-alerts") {
        await ensureSecuritySchema(env.DB);
        await env.DB.prepare("UPDATE security_alerts SET resolved = 1 WHERE resolved = 0").run();
        await logAdminAction("alert", "TODAS", "Resolvió todas las alertas pendientes");
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/quick-ban") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        const uid = String(b.userId || "").trim();
        const reason = String(b.reason || "Bloqueo por seguridad / Anti-Trampa").trim();
        if (uid) {
          await env.DB.prepare("UPDATE users SET is_blocked = 1, ban_reason = ? WHERE UPPER(username) = UPPER(?) OR CAST(id AS TEXT) = ? OR device_id = ?").bind(reason, uid, uid, uid).run();
          await logAdminAction("ban", uid, reason);
        }
        return json({ ok: true });
      }
      if (request.method === "GET" && url.pathname === "/admin/prizes") {
        await ensureSecuritySchema(env.DB);
        const rows = (await env.DB.prepare("SELECT * FROM roulette_prizes ORDER BY sort_order ASC, id ASC").all()).results || [];
        return json({ ok: true, prizes: rows });
      }
      if (request.method === "POST" && url.pathname === "/admin/prize") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json();
        const rType = String(b.reward_type || "xp");
        const rVal = Number(b.reward_value || b.bonus_xp || b.boost_minutes || 0);
        const tUnit = String(b.time_unit || "hours");
        const cCode = String(b.coupon_code || "").trim().toUpperCase();
        if (b.id) {
          await env.DB.prepare(
            "UPDATE roulette_prizes SET title=?, emoji=?, bonus_xp=?, boost_minutes=?, reward_type=?, reward_value=?, time_unit=?, coupon_code=?, sort_order=? WHERE id=?"
          ).bind(b.title, b.emoji || "🎁", Number(b.bonus_xp || 0), Number(b.boost_minutes || 0), rType, rVal, tUnit, cCode, Number(b.sort_order || 0), Number(b.id)).run();
        } else {
          await env.DB.prepare(
            "INSERT INTO roulette_prizes (title, emoji, bonus_xp, boost_minutes, reward_type, reward_value, time_unit, coupon_code, sort_order) VALUES (?,?,?,?,?,?,?,?,?)"
          ).bind(b.title, b.emoji || "🎁", Number(b.bonus_xp || 0), Number(b.boost_minutes || 0), rType, rVal, tUnit, cCode, Number(b.sort_order || 0)).run();
        }
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/delete-prize") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json();
        await env.DB.prepare("DELETE FROM roulette_prizes WHERE id = ?").bind(Number(b.id)).run();
        await logAdminAction("prize", "Premio #" + Number(b.id), "Eliminó premio de ruleta");
        return json({ ok: true });
      }
      if (request.method === "GET" && url.pathname === "/admin/seasons") {
        await ensureSecuritySchema(env.DB);
        const rows = (await env.DB.prepare("SELECT * FROM seasons ORDER BY id DESC").all()).results || [];
        return json({ ok: true, seasons: rows });
      }
      if (request.method === "POST" && url.pathname === "/admin/season") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json();
        if (b.status === "active") {
          await env.DB.prepare("UPDATE seasons SET status = 'scheduled' WHERE status = 'active' AND id != ?").bind(Number(b.id || 0)).run();
        }
        if (b.id) {
          await env.DB.prepare(
            "UPDATE seasons SET name=?, status=?, start_date=?, end_date=?, prize1_hours=?, prize2_hours=?, prize3_hours=?, prize1_diamonds=?, prize2_diamonds=?, prize3_diamonds=? WHERE id=?"
          ).bind(b.name, b.status || "active", b.start_date || "", b.end_date || "", Number(b.prize1_hours||72), Number(b.prize2_hours||48), Number(b.prize3_hours||24), Number(b.prize1_diamonds||300), Number(b.prize2_diamonds||200), Number(b.prize3_diamonds||100), Number(b.id)).run();
        } else {
          await env.DB.prepare(
            "INSERT INTO seasons (name, status, start_date, end_date, prize1_hours, prize2_hours, prize3_hours, prize1_diamonds, prize2_diamonds, prize3_diamonds, winners_json, created_at_ms) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)"
          ).bind(b.name, b.status || "active", b.start_date || "", b.end_date || "", Number(b.prize1_hours||72), Number(b.prize2_hours||48), Number(b.prize3_hours||24), Number(b.prize1_diamonds||300), Number(b.prize2_diamonds||200), Number(b.prize3_diamonds||100), "[]", Date.now()).run();
        }
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/delete-season") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json();
        await env.DB.prepare("DELETE FROM seasons WHERE id = ?").bind(Number(b.id)).run();
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/close-season") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json();
        const s = await env.DB.prepare("SELECT * FROM seasons WHERE id = ?").bind(Number(b.id)).first();
        if (!s) return json({ error: "Temporada no encontrada" }, 404);
        const top3 = (await env.DB.prepare(
          "SELECT * FROM users WHERE is_blocked = 0 AND total_earnings > 0 ORDER BY total_earnings DESC, xp_points DESC LIMIT 3"
        ).all()).results || [];
        const hrs = [Number(s.prize1_hours||72), Number(s.prize2_hours||48), Number(s.prize3_hours||24)];
        const dias = [Number(s.prize1_diamonds||300), Number(s.prize2_diamonds||200), Number(s.prize3_diamonds||100)];
        const winners = [];
        for (let i = 0; i < top3.length; i++) {
          const u = top3[i];
          const addMs = hrs[i] * 3600000;
          const newExp = Math.max(Date.now(), Number(u.expires_at_ms || 0)) + addMs;
          const tier = u.tier && u.tier !== "none" ? u.tier : "pro";
          await env.DB.prepare("UPDATE users SET season_wins = season_wins + 1, diamonds = diamonds + ? WHERE id = ?").bind(dias[i], u.id).run();
          await syncKvAndDb(env, { deviceId: u.device_id, email: u.email, tier, expiresAtMs: newExp, trialUsed: !!u.trial_used, isTrial: false, isBlocked: !!u.is_blocked });
          winners.push({ rank: i + 1, username: u.username || ("DP-" + u.id), earnings: Number(u.total_earnings || 0), hours: hrs[i], diamonds: dias[i] });
        }
        await env.DB.prepare("UPDATE seasons SET status = 'closed', winners_json = ?, closed_at_ms = ? WHERE id = ?").bind(JSON.stringify(winners), Date.now(), s.id).run();
        await env.DB.prepare("UPDATE users SET total_earnings = 0, accepted_orders = 0").run();
        const cfg = await getConfigMap(env);
        const nextNum = Number(cfg.season_number || 1) + 1;
        await env.DB.prepare("INSERT INTO app_config (key, value) VALUES ('season_number', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value").bind(String(nextNum)).run();
        return json({ ok: true, rewarded: top3.length, winners });
      }
      if (request.method === "GET" && url.pathname === "/admin/clans") {
        await ensureSecuritySchema(env.DB);
        const clans = await fetchTopClans(env.DB, 30);
        const payouts = (await env.DB.prepare(
          "SELECT reward_tag, clan_id, rank_pos, member_count, hours_each, diamonds_each, rewarded_at_ms FROM dp_clan_payouts ORDER BY rewarded_at_ms DESC LIMIT 15"
        ).all()).results || [];
        return json({ ok: true, clans, payouts });
      }
      if (request.method === "POST" && url.pathname === "/admin/reward-top-clans") {
        if (adminRole(request, env) !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        const rewardTag = String(b.rewardTag || "").trim().slice(0, 40);
        if (!rewardTag) return json({ error: "Ingresa una etiqueta única (ej. 2026-W52)." }, 400);
        const already = await env.DB.prepare("SELECT reward_tag FROM dp_clan_payouts WHERE reward_tag = ? LIMIT 1").bind(rewardTag).first();
        if (already) return json({ error: "Ya se entregaron premios para la etiqueta " + rewardTag }, 409);

        const clamp = (v, max) => Math.max(0, Math.min(max, Math.round(Number(v || 0) || 0)));
        const cfgPrizes = [
          { hours: clamp(b.p1Hours, 168), diamonds: clamp(b.p1Diamonds, 1000) },
          { hours: clamp(b.p2Hours, 168), diamonds: clamp(b.p2Diamonds, 1000) },
          { hours: clamp(b.p3Hours, 168), diamonds: clamp(b.p3Diamonds, 1000) }
        ];
        const top3 = (await fetchTopClans(env.DB, 3)).filter(c => c.totalEarnings > 0);
        if (!top3.length) return json({ error: "No hay clanes con ganancias para premiar." }, 400);
        const now = Date.now();
        const rewarded = [];
        for (let i = 0; i < top3.length; i++) {
          const clan = top3[i];
          const pr = cfgPrizes[i];
          const members = (await env.DB.prepare(
            "SELECT u.* FROM dp_clan_members m INNER JOIN users u ON u.id = m.user_id WHERE m.clan_id = ? AND u.is_blocked = 0"
          ).bind(clan.id).all()).results || [];
          for (const u of members) {
            if (pr.diamonds > 0) {
              await env.DB.prepare("UPDATE users SET diamonds = COALESCE(diamonds,0) + ? WHERE id = ?").bind(pr.diamonds, u.id).run();
            }
            if (pr.hours > 0 && u.email) {
              const newExp = Math.max(now, Number(u.expires_at_ms || 0)) + pr.hours * 3600000;
              const tier = u.tier && u.tier !== "none" ? u.tier : "pro";
              await syncKvAndDb(env, { deviceId: u.device_id || "", email: u.email, tier, expiresAtMs: newExp, trialUsed: !!u.trial_used, isTrial: false, isBlocked: !!u.is_blocked });
            }
          }
          await env.DB.prepare(
            "INSERT INTO dp_clan_payouts (reward_tag, clan_id, rank_pos, member_count, hours_each, diamonds_each, rewarded_at_ms) VALUES (?, ?, ?, ?, ?, ?, ?)"
          ).bind(rewardTag, clan.id, i + 1, members.length, pr.hours, pr.diamonds, now).run();
          rewarded.push({ rank: i + 1, tag: clan.tag, name: clan.name, members: members.length, hoursEach: pr.hours, diamondsEach: pr.diamonds });
        }
        sendOpsAlert(env, ctx, `clan_payout:${rewardTag}`, "Premios Top 3 de clanes entregados", [
          `Etiqueta: ${rewardTag}`,
          ...rewarded.map(r => `#${r.rank} [${r.tag}] ${r.name}: ${r.members} miemb. (+${r.hoursEach}h / ${r.diamondsEach} 💎)`)
        ], 5000);
        return json({ ok: true, rewardTag, rewarded });
      }
      if (request.method === "GET" && url.pathname === "/admin/blitz-challenges") {
        await ensureSecuritySchema(env.DB);
        const rows = (await env.DB.prepare(
          `SELECT ch.*, (SELECT COUNT(*) FROM dp_blitz_claims bc WHERE bc.challenge_id = ch.id) AS claim_count
           FROM dp_blitz_challenges ch ORDER BY ch.id DESC LIMIT 30`
        ).all()).results || [];
        return json({ ok: true, challenges: rows });
      }
      if (request.method === "POST" && url.pathname === "/admin/blitz-challenge") {
        if (adminRole(request, env) !== "owner") return json({ error: "Solo owner" }, 403);
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        const title = String(b.title || "").trim().slice(0, 60);
        const description = String(b.description || "").trim().slice(0, 160);
        const scope = b.scope === "clan" ? "clan" : "individual";
        const metric = ["orders", "earnings", "xp"].includes(b.metric) ? b.metric : "orders";
        const targetValue = Number(b.targetValue || 0);
        const durationHours = Math.max(1, Math.min(336, Number(b.durationHours || 48)));
        const startInHours = Math.max(0, Math.min(168, Number(b.startInHours || 0)));
        const rewardXp = Math.max(0, Math.min(10000, Math.round(Number(b.rewardXp || 0))));
        const rewardDiamonds = Math.max(0, Math.min(1000, Math.round(Number(b.rewardDiamonds || 0))));
        const rewardHours = Math.max(0, Math.min(72, Math.round(Number(b.rewardHours || 0))));
        if (title.length < 3) return json({ error: "Título mínimo 3 caracteres." }, 400);
        if (!Number.isFinite(targetValue) || targetValue < 1) return json({ error: "La meta debe ser mayor o igual a 1." }, 400);
        const now = Date.now();
        const startsAtMs = now + startInHours * 3600000;
        const endsAtMs = startsAtMs + durationHours * 3600000;
        const ins = await env.DB.prepare(
          `INSERT INTO dp_blitz_challenges (title, description, scope, metric, target_value, reward_xp, reward_diamonds, reward_hours, starts_at_ms, ends_at_ms, active, created_at_ms)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)`
        ).bind(title, description, scope, metric, targetValue, rewardXp, rewardDiamonds, rewardHours, startsAtMs, endsAtMs, now).run();
        const newBlitzId = Number(ins.meta?.last_row_id || 0);
        sendOpsAlert(env, ctx, `blitz_new:${newBlitzId}`, "Nuevo reto Weekend Blitz publicado", [
          `Título: ${title}`,
          `Modo: ${scope.toUpperCase()} · Meta: ${targetValue} ${metric}`,
          `Premio: +${rewardXp} XP / ${rewardDiamonds} 💎 / +${rewardHours}h PRO`,
          `Duración: ${durationHours}h (inicia en ${startInHours}h)`
        ], 5000);
        return json({ ok: true, id: newBlitzId });
      }
      if (request.method === "POST" && url.pathname === "/admin/toggle-blitz") {
        if (adminRole(request, env) !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        await env.DB.prepare("UPDATE dp_blitz_challenges SET active = ? WHERE id = ?").bind(b.active ? 1 : 0, Number(b.id || 0)).run();
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/delete-blitz") {
        if (adminRole(request, env) !== "owner") return json({ error: "Solo owner" }, 403);
        const b = await request.json().catch(() => ({}));
        const id = Number(b.id || 0);
        await env.DB.prepare("DELETE FROM dp_blitz_claims WHERE challenge_id = ?").bind(id).run();
        await env.DB.prepare("DELETE FROM dp_blitz_progress WHERE challenge_id = ?").bind(id).run();
        await env.DB.prepare("DELETE FROM dp_blitz_challenges WHERE id = ?").bind(id).run();
        return json({ ok: true });
      }
      if (request.method === "GET" && url.pathname === "/admin/features") {
        await ensureSecuritySchema(env.DB);
        const rows = (await env.DB.prepare("SELECT * FROM app_features ORDER BY tab_key ASC, sort_order ASC, id ASC").all()).results || [];
        return json({ ok: true, features: rows });
      }
      if (request.method === "POST" && url.pathname === "/admin/feature") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json();
        if (!["free","basic","pro","elite"].includes(b.min_tier||"free") ||
          typeof b.feature_key!=="string" || !/^[a-zA-Z0-9_.-]{1,80}$/.test(b.feature_key) ||
          typeof b.tab_key!=="string" || !/^[a-zA-Z0-9_.-]{1,80}$/.test(b.tab_key) ||
          typeof b.title!=="string" || !b.title.trim() || b.title.length>120 ||
          String(b.config_json||"{}").length>16000) return json({error:"Función o membresía inválida"},400);
        try {
          const cfg=JSON.parse(b.config_json||"{}");
          if(!cfg||Array.isArray(cfg)||typeof cfg!=="object")throw Error("config");
          if (Object.hasOwn(cfg,"audience")) {
            const a=cfg.audience;
            if (!a||Array.isArray(a)||typeof a!=="object"||Object.keys(a).some(k=>!["minVersionCode","maxVersionCode","rolloutPercent","users","cities","platforms"].includes(k))) throw Error("audience");
            for (const k of ["minVersionCode","maxVersionCode","rolloutPercent"]) if (Object.hasOwn(a,k) && (!Number.isSafeInteger(a[k])||a[k]<0||a[k]>(k==="rolloutPercent"?100:2147483647))) throw Error("range");
            if ((a.minVersionCode??0)>(a.maxVersionCode??2147483647)) throw Error("version");
            for (const k of ["users","cities","platforms"]) if (Object.hasOwn(a,k) && (!Array.isArray(a[k])||a[k].length<1||a[k].length>500||a[k].some(v=>typeof v!=="string"||!v.trim()||v.length>100||v.includes("@")||(k==="users"&&!/^DP-[A-Z0-9-]{1,40}$/i.test(v))))) throw Error("targets");
          }
        } catch(_){return json({error:"JSON de configuración o audiencia inválida"},400);}
        const now = Date.now();
        if (b.id) {
          await env.DB.prepare(
            "UPDATE app_features SET tab_key=?, feature_key=?, title=?, description=?, enabled=?, min_tier=?, badge=?, config_json=?, sort_order=?, updated_at_ms=? WHERE id=?"
          ).bind(b.tab_key, b.feature_key, b.title, b.description || "", b.enabled ? 1 : 0, b.min_tier || "free", b.badge || "", b.config_json || "{}", Number(b.sort_order || 0), now, Number(b.id)).run();
        } else {
          await env.DB.prepare(
            "INSERT INTO app_features (tab_key, feature_key, title, description, enabled, min_tier, badge, config_json, sort_order, updated_at_ms) VALUES (?,?,?,?,?,?,?,?,?,?)"
          ).bind(b.tab_key, b.feature_key, b.title, b.description || "", b.enabled ? 1 : 0, b.min_tier || "free", b.badge || "", b.config_json || "{}", Number(b.sort_order || 0), now).run();
        }
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/delete-feature") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json();
        await env.DB.prepare("DELETE FROM app_features WHERE id = ?").bind(Number(b.id)).run();
        return json({ ok: true });
      }
      if (request.method === "GET" && url.pathname === "/admin/tickets") {
        await ensureSecuritySchema(env.DB);
        const rows = (await env.DB.prepare(
          "SELECT * FROM support_tickets ORDER BY CASE status WHEN 'open' THEN 0 WHEN 'answered' THEN 1 ELSE 2 END, id DESC LIMIT 100"
        ).all()).results || [];
        return json({ ok: true, tickets: rows });
      }
      if (request.method === "POST" && url.pathname === "/admin/reply-ticket") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        const id = Number(b.id || 0);
        const status = String(b.status || "answered");
        const reply = String(b.reply || "").trim().slice(0, 1000);
        if (!Number.isSafeInteger(id) || id<=0 || !["open","answered","closed"].includes(status)) return json({error:"Ticket o estado inválido"},400);
        await env.DB.prepare(
          "UPDATE support_tickets SET admin_reply = ?, status = ?, updated_at_ms = ? WHERE id = ?"
        ).bind(reply, status, Date.now(), id).run();
        await logAdminAction("user", "Ticket #" + id, "Estado: " + status + (reply ? (" | " + reply.slice(0, 100)) : ""));
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/delete-ticket") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        await env.DB.prepare("DELETE FROM support_tickets WHERE id = ?").bind(Number(b.id || 0)).run();
        return json({ ok: true });
      }
      if (request.method === "GET" && url.pathname === "/admin/user-notes") {
        await ensureSecuritySchema(env.DB);
        const uid = Number(url.searchParams.get("userId") || 0);
        const rows = (await env.DB.prepare("SELECT * FROM user_notes WHERE user_id = ? ORDER BY id DESC LIMIT 50").bind(uid).all()).results || [];
        return json({ ok: true, notes: rows });
      }
      if (request.method === "POST" && url.pathname === "/admin/user-note") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        const uid = Number(b.userId || 0);
        const note = String(b.note || "").trim().slice(0, 500);
        if (!uid || !note) return json({ error: "Usuario y nota requeridos" }, 400);
        await env.DB.prepare("INSERT INTO user_notes (user_id, note, created_at_ms) VALUES (?, ?, ?)").bind(uid, note, Date.now()).run();
        await logAdminAction("user", "User #" + uid, "Nota soporte: " + note.slice(0, 120));
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/delete-user-note") {
        await ensureSecuritySchema(env.DB);
        const b = await request.json().catch(() => ({}));
        await env.DB.prepare("DELETE FROM user_notes WHERE id = ?").bind(Number(b.id || 0)).run();
        return json({ ok: true });
      }
      if (request.method === "POST" && url.pathname === "/admin/config") {
        const body = await request.json();
        if ("maintenance_mode" in body && !["0","1"].includes(String(body.maintenance_mode))) return json({error:"Modo inválido"},400);
        if ("minimum_version_code" in body && (!Number.isSafeInteger(Number(body.minimum_version_code)) || Number(body.minimum_version_code)<0 || Number(body.minimum_version_code)>2147483647)) return json({error:"Versión mínima inválida"},400);
        if ("release_notes" in body && String(body.release_notes).length>4000) return json({error:"Novedades demasiado largas"},400);
        for (const [k, v] of Object.entries(body)) {
          await env.DB.prepare(
            `INSERT INTO app_config (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value`
          ).bind(k, String(v)).run();
        }
        return json({ ok: true });
      }
      return json({error:"Operación administrativa desconocida."},404);
    }

    return json({ ok: true, service: "DashPilotAuto PRO v2 API" });
}

export {hashPassword,verifyPassword};
