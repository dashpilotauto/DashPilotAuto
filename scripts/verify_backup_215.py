#!/usr/bin/env python3
"""Verify private, already exported backup; report aggregates only. Never restore production."""
import argparse, datetime, hashlib, json, os, sqlite3
from pathlib import Path
FILES=("dashpilot_db.sql","kv_backup.json","deployment.json","worker_local.js")
def digest(p):
    h=hashlib.sha256()
    with p.open("rb") as f:
        for part in iter(lambda:f.read(1024*1024),b""): h.update(part)
    return h.hexdigest()
def inspect(folder):
    folder=Path(folder).expanduser().resolve()
    records={}
    for name in FILES:
        p=folder/name
        if p.is_symlink() or not p.is_file() or p.stat().st_size<=0: raise ValueError("Archivo faltante o inválido: "+name)
        records[name]={"bytes":p.stat().st_size,"sha256":digest(p)}
    with sqlite3.connect(":memory:") as db:
        # Do not allow SQL to attach external files during a local restore test.
        db.set_authorizer(lambda action,*args: sqlite3.SQLITE_DENY if action in (sqlite3.SQLITE_ATTACH,sqlite3.SQLITE_DETACH) else sqlite3.SQLITE_OK)
        db.executescript((folder/FILES[0]).read_text())
        if db.execute("PRAGMA integrity_check").fetchall()!=[("ok",)]: raise ValueError("Integridad SQL fallida")
        tables=db.execute("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'").fetchall()
        count=len(tables)
        # Snapshot pairs are not atomic. Compare only unambiguous linked, non-admin active accounts.
        columns={r[1] for r in db.execute("PRAGMA table_info(users)")}
        required={"device_id","tier","expires_at_ms","is_blocked","blocked_until_ms","role"}
        linked=[]
        if required<=columns:
            linked=db.execute("SELECT device_id,tier,expires_at_ms FROM users WHERE device_id<>'' AND role<>'admin' AND is_blocked=0 AND COALESCE(blocked_until_ms,0)=0 AND expires_at_ms>0 AND tier IN ('basic','pro','elite') AND device_id IN (SELECT device_id FROM users GROUP BY device_id HAVING COUNT(*)=1)").fetchall()

    kv=json.loads((folder/FILES[1]).read_text())
    if not isinstance(kv,list): raise ValueError("Inventario KV inválido")
    names=set();kv_records={}
    for item in kv:
        if not isinstance(item,dict) or not isinstance(item.get("name"),str) or not item["name"] or item["name"] in names: raise ValueError("Registro KV inválido o duplicado")
        names.add(item["name"]); kv_records[item["name"]]=json.loads(item["value"])
    deployment=json.loads((folder/FILES[2]).read_text())
    if not isinstance(deployment,(dict,list)): raise ValueError("Despliegue inválido")
    # These are candidates only: D1/KV can legitimately differ after expiry or between snapshots.
    missing=mismatch=matched=0
    for device,tier,expiry in linked:
        record=kv_records.get("dev:"+device)
        if record is None: missing+=1
        elif not isinstance(record,dict) or record.get("tier")!=tier or record.get("expiresAtMs")!=expiry or record.get("blocked") is True: mismatch+=1
        else: matched+=1
    return {"schema":1,"integrity":"ok","tables":count,"kv_records":len(kv),"files":records,
            "license_snapshot":{"eligible":len(linked),"matched":matched,"missing":missing,"different":mismatch,"scope":"unique linked non-admin non-blocked tier/expiry; snapshots may differ"}}
def main():
    p=argparse.ArgumentParser();p.add_argument("folder",type=Path);p.add_argument("--create",action="store_true");a=p.parse_args()
    report=inspect(a.folder); target=a.folder.expanduser().resolve()/"verification_215.json"
    if a.create:
        if target.exists(): raise SystemExit("Manifest ya existe; no se sobrescribe.")
        report["checked_at"]=datetime.datetime.now(datetime.timezone.utc).isoformat()
        fd=os.open(target,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
        with os.fdopen(fd,"w") as f: json.dump(report,f,indent=2)
    else:
        if target.is_symlink() or not target.is_file(): raise SystemExit("No existe manifest de respaldo; no se puede confirmar integridad histórica.")
        prev=json.loads(target.read_text())
        if any(prev.get(k)!=v for k,v in report.items()): raise SystemExit("Respaldo distinto del manifest. No restaurar.")
    print("Integridad D1: OK; tablas:",report["tables"],"; registros KV:",report["kv_records"])
    print("Comparación orientativa D1/KV (no sincronizada):",json.dumps(report["license_snapshot"],ensure_ascii=False))
    print("Hashes y restauración SQL local verificados. No se modificó producción.")
if __name__=="__main__": main()
