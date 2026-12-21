from pathlib import Path
import json
import re

ROOT = Path.cwd()

# 1. Limpiar URLs con formato Markdown en version.json (si existe)
vjson = ROOT / "version.json"
if vjson.exists():
    raw = vjson.read_text(encoding="utf-8")
    try:
        data = json.loads(raw)
        for k, v in list(data.items()):
            if isinstance(v, str):
                # Convierte [texto](https://...) a https://...
                m = re.match(r"^\[[^\]]+\]\((https?://[^)]+)\)$", v.strip())
                if m:
                    data[k] = m.group(1)
        vjson.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print("[OK] version.json limpio y validado.")
    except Exception as e:
        print(f"[WARN] No se pudo parsear version.json: {e}")
else:
    print("[SKIP] No existe version.json en la raíz.")

# 2. Asegurar exclusiones en .gitignore
gitignore = ROOT / ".gitignore"
existing = gitignore.read_text(encoding="utf-8") if gitignore.exists() else ""
required_ignores = [
    "release_out/",
    "_audit_dumps/",
    "project_index_*.json",
    "project_dump_*.txt",
    "src_only_*.txt",
    "*.bak",
]
added = []
lines = [ln.strip() for ln in existing.splitlines()]
for item in required_ignores:
    if item not in lines:
        added.append(item)

if added:
    prefix = "" if (not existing or existing.endswith("\n")) else "\n"
    gitignore.write_text(existing + prefix + "\n".join(added) + "\n", encoding="utf-8")
    print(f"[OK] Agregadas exclusiones en .gitignore: {', '.join(added)}")
else:
    print("[OK] .gitignore ya tiene todas las exclusiones.")
