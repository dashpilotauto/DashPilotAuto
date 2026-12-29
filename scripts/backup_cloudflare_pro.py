#!/usr/bin/env python3
"""Private read-only backup. D1 export may briefly interrupt database queries."""
import argparse,datetime,json,os,sqlite3,subprocess
from pathlib import Path
p=argparse.ArgumentParser()
p.add_argument("--confirm",action="store_true",help="Authorize D1 export, which may briefly interrupt queries")
a=p.parse_args()
if not a.confirm: p.error("Confirma la ventana de respaldo con --confirm")
os.umask(0o077)
root=Path(__file__).resolve().parents[1]
base=Path.home()/"DashPilotAuto_Backups"/("Cloudflare_"+datetime.datetime.now().strftime("%Y%m%d_%H%M%S_%f"))
base.mkdir(parents=True,mode=0o700)
cmd=["npx","--yes","wrangler@4.177.0"]
conf=["--config",str(root/"stripe_backend/wrangler.jsonc")]
def capture(args): 
    proc=subprocess.run(cmd+args+conf,cwd=root,stdout=subprocess.PIPE,stderr=subprocess.PIPE,check=False,text=True)
    if proc.returncode: raise SystemExit("Wrangler falló; revisa autenticación. Respaldo parcial privado: "+str(base))
    return proc.stdout
print("Respaldo privado de producción, no se publicará ni restaurará automáticamente.",flush=True)
capture(["d1","export","dashpilot_db","--remote","--output",str(base/"dashpilot_db.sql")])
with sqlite3.connect(":memory:") as db:
    db.executescript((base/"dashpilot_db.sql").read_text())
    if db.execute("PRAGMA integrity_check").fetchone()[0]!="ok":raise SystemExit("SQL exportado no válido")
inventory=json.loads(capture(["kv","key","list","--binding","LICENSES_KV","--remote"]))
assert isinstance(inventory,list)
records=[]
for item in inventory:
    value=capture(["kv","key","get",item["name"],"--binding","LICENSES_KV","--remote","--text"])
    json.loads(value)
    records.append({**item,"value":value})
(base/"kv_backup.json").write_text(json.dumps(records,ensure_ascii=False,indent=2))
(base/"deployment.json").write_text(capture(["deployments","status","--name","dashpilot-billing","--json"]))
(base/"worker_local.js").write_bytes((root/"stripe_backend/worker.js").read_bytes())
subprocess.run(["python3",str(root/"scripts/verify_backup_215.py"),str(base),"--create"],check=True)
print("SQL íntegro; registros KV:",len(records))
print("Respaldo:",base)
