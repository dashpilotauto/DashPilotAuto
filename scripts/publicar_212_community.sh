#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python3 - <<'PY'
from pathlib import Path
import re
s=Path("app/build.gradle.kts").read_text()
assert re.search(r'versionName\s*=\s*"2\.1\.1"',s) and re.search(r'versionCode\s*=\s*32617\b',s), "Base requerida v2.1.1 (32617)."
PY
echo "Edición con Worker y Android. Ejecutar fuera de un turno; el respaldo D1 puede interrumpir consultas brevemente."
bash scripts/publicar_todo.sh --interactive "Comunidad PRO, avisos de clan, Roadmap, reportes agregados, entrenamiento, estado y auditoria"
