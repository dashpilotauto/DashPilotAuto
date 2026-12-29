#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
from pathlib import Path
import re,json
s=Path("app/build.gradle.kts").read_text()
assert re.search(r'versionName\s*=\s*"2\.1\.2"',s) and re.search(r'versionCode\s*=\s*32618\b',s), "Base requerida v2.1.2 (32618)."
json.loads(Path("stripe_backend/docs/openapi-213.json").read_text())
assert Path("stripe_backend/migrations/0213_commercial.sql").is_file()
PY
echo "Edición Worker y Android. El respaldo de D1 puede interrumpir consultas brevemente. Se aplicará solo la migración aditiva 0213."
bash scripts/publicar_todo.sh --interactive "Commercial PRO, Web Companion, métricas de conversión, finanzas, migración aditiva y arquitectura modular"
