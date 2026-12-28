#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PYVER'
from pathlib import Path
import re
s=Path("app/build.gradle.kts").read_text()
assert re.search(r'versionName\s*=\s*"2\.0\.98"',s) and re.search(r'versionCode\s*=\s*32614\b',s), "Se requiere base 2.0.98 (32614); no incrementar dos veces."
PYVER
bash scripts/publicar_todo.sh --interactive "Bloque 16 Core Foundation PRO: políticas remotas, cola de eventos, sesión cifrada, rendimiento y notificaciones"
