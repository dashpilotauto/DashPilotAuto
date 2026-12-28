#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
from pathlib import Path
import re
s=Path("app/build.gradle.kts").read_text()
assert re.search(r'versionName\s*=\s*"2\.1\.0"',s) and re.search(r'versionCode\s*=\s*32616\b',s), "Base requerida v2.1.0 (32616)."
PY
bash scripts/publicar_todo.sh --interactive --ota-only "Driver Analytics y Contabilidad PRO: simulacion historica, combustible, movimientos confirmados, metas y exportacion"
