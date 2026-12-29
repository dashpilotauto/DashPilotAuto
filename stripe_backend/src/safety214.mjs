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
export async function safetyRoute214(req,env,deps){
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
export function observe214(req,status,start,env,ctx){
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
export async function webhookObserve214(db,event,status){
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
export async function totp215(secret,step){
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
