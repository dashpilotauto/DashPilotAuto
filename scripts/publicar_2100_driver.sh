#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PYVER'
from pathlib import Path
import re
s=Path("app/build.gradle.kts").read_text()
assert re.search(r'versionName\s*=\s*"2\.0\.99"',s) and re.search(r'versionCode\s*=\s*32615\b',s), "Se requiere v2.0.99 (32615). No incremente manualmente."
PYVER
bash scripts/publicar_todo.sh --interactive "Intelligence & Driver PRO: lectura Multi-App, retorno, peajes, mapas y controles Android"
