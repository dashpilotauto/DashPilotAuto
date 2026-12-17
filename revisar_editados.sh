#!/usr/bin/env bash
set -euo pipefail

OUT_FILE="archivos_editados_contexto.txt"

python3 - <<'PY'
import subprocess
from pathlib import Path

ROOT = Path(".").resolve()
OUT_PATH = ROOT / "archivos_editados_contexto.txt"

def git_changed_files():
    if not (ROOT / ".git").exists():
        return []
    try:
        tracked = subprocess.check_output(
            ["git", "diff", "--name-only", "HEAD"],
            cwd=ROOT,
            stderr=subprocess.DEVNULL,
            text=True,
        ).splitlines()
        untracked = subprocess.check_output(
            ["git", "ls-files", "--others", "--exclude-standard"],
            cwd=ROOT,
            stderr=subprocess.DEVNULL,
            text=True,
        ).splitlines()
        combined = []
        for rel in tracked + untracked:
            rel = rel.strip()
            if not rel or rel in {"revisar_editados.sh", "archivos_editados_contexto.txt", "project_index.txt", "project_context_full.txt", "project_dump.txt"}:
                continue
            p = ROOT / rel
            if p.is_file() and rel not in combined:
                combined.append(rel)
        return sorted(combined)
    except Exception:
        return []

changed = git_changed_files()

# Respaldo si Git no reporta cambios: archivos clave de burbuja / UI / estado tocados en las últimas 2 horas
if not changed:
    import time
    cutoff = time.time() - (2 * 3600)
    fallback_candidates = [
        "app/src/main/java/com/dashpilotauto/app/MainActivity.kt",
        "app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt",
        "app/src/main/java/com/dashpilotauto/app/data/BubbleLiveOfferState.kt",
        "app/src/main/java/com/dashpilotauto/app/data/DashPilotStateHolder.kt",
        "app/src/main/java/com/dashpilotauto/app/data/DashPilotStorage.kt",
        "app/src/main/java/com/dashpilotauto/app/overlay/FloatingBubbleService.kt",
        "app/src/main/java/com/dashpilotauto/app/overlay/BubbleEnhancements.kt",
        "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt",
        "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt",
        "app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt",
        "app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt",
        "app/src/main/java/com/dashpilotauto/app/ui/ThemedControls.kt",
        "app/src/main/java/com/dashpilotauto/app/ui/ThemesTabSection.kt",
    ]
    for rel in fallback_candidates:
        p = ROOT / rel
        if p.is_file() and p.stat().st_mtime >= cutoff:
            changed.append(rel)

lines_out = [
    f"PROJECT ROOT: {ROOT}",
    f"CHANGED FILES DETECTED: {len(changed)}",
    "=" * 80,
    "",
]

if not changed:
    lines_out.append("No se detectaron archivos modificados recientes en Git ni en las últimas 2 horas.")
else:
    lines_out.append("LISTA DE ARCHIVOS:")
    for rel in changed:
        lines_out.append(f"- {rel}")
    lines_out.append("")

    for rel in changed:
        fpath = ROOT / rel
        try:
            text = fpath.read_text(encoding="utf-8", errors="replace")
        except OSError as e:
            lines_out.append("#" * 80)
            lines_out.append(f"FILE: {rel} | ERROR: {e}")
            lines_out.append("#" * 80)
            lines_out.append("")
            continue

        line_count = text.count("\n") + (1 if text else 0)
        lines_out.append("#" * 80)
        lines_out.append(f"FILE: {rel} | LINES: {line_count}")
        lines_out.append("#" * 80)
        for idx, line in enumerate(text.splitlines(), start=1):
            lines_out.append(f"{idx:4d} | {line}")
        lines_out.append("")

OUT_PATH.write_text("\n".join(lines_out) + "\n", encoding="utf-8")
print(f"Detectados {len(changed)} archivos.")
print(f"Generado: {OUT_PATH.name}")
for rel in changed:
    print(f"  * {rel}")
PY
