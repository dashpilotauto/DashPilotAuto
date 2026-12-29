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
export async function recordCheckout213(db,sessionId,planId,now=Date.now()){
  if(typeof sessionId!=="string"||!/^cs_[A-Za-z0-9_]{8,200}$/.test(sessionId)||typeof planId!=="string"||planId.length>80)return;
  await schema(db);
  await db.prepare("INSERT OR IGNORE INTO dp_checkout_observed_213(session_id,plan_id,created_at_ms) VALUES(?,?,?)").bind(sessionId,planId,now).run();
}
export async function purgeCompanion213(db,userId){
  await schema(db);
  await db.prepare("DELETE FROM dp_web_companion_213 WHERE user_id=?").bind(userId).run();
}
export async function maintenance213(db,source="manual",now=Date.now()){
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
export async function commercialRoute213(request,env,json,deps){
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
