import json
import os
import re
import shutil
from datetime import datetime
from pathlib import Path

ROOT = Path(".").resolve()
VERSION_NAME = "3.24.5"
VERSION_CODE = 32405

ZERO_BYTE_TRASH = {
    "Pestaña", "Reconocimiento", "agregar", "botón", "detección",
    "modelo", "modelos", "modo", "orden", "pegar", "persistir",
    "rediseño", "regreso", "reintento", "respetar", "submenú",
    "toggle", "v0.2.7", "v0.2.8", "v0.3.0", "v0.3.1", "v3.24.2",
}

ROOT_LEGACY_SCRIPTS = {
    "deploy_v040.sh",
    "final_build_v040.sh",
    "fix_and_build_v040.sh",
    "fix_app_prefs.sh",
    "fix_main_and_upload.sh",
    "patch_run.sh",
    "revisar_editados.sh",
    "run_clean_v040.sh",
    "sync_and_upload_v040.sh",
    "upgrade_v040.sh",
}

GITIGNORE_ADDITIONS = [
    "# Volcados y reportes locales de escaneo",
    "project_context_full.txt",
    "project_dump.txt",
    "project_index.txt",
    "archivos_editados_contexto.txt",
    "repo_index_*.txt",
    "repo_code_full_*.txt",
    "repo_recent_diff_*.txt",
]

def backup_file(path: Path, backup_dir: Path):
    if path.exists() and path.is_file():
        dest = backup_dir / path.relative_to(ROOT)
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(path, dest)

def update_gradle_kts(backup_dir: Path):
    gradle_path = ROOT / "app" / "build.gradle.kts"
    if not gradle_path.exists():
        print("Aviso: no se encontro app/build.gradle.kts")
        return
    backup_file(gradle_path, backup_dir)
    content = gradle_path.read_text(encoding="utf-8")
    content = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {VERSION_CODE}", content)
    content = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{VERSION_NAME}"', content)
    gradle_path.write_text(content, encoding="utf-8")
    print(f"Actualizado app/build.gradle.kts -> versionCode={VERSION_CODE}, versionName={VERSION_NAME}")

def update_version_json(json_path: Path, backup_dir: Path):
    if not json_path.exists():
        return
    backup_file(json_path, backup_dir)
    try:
        data = json.loads(json_path.read_text(encoding="utf-8"))
    except Exception:
        data = {}
    data["versionName"] = VERSION_NAME
    data["versionCode"] = VERSION_CODE
    if isinstance(data.get("apkUrl"), str):
        data["apkUrl"] = re.sub(r"v\d+\.\d+\.\d+", f"v{VERSION_NAME}", data["apkUrl"])
    data["changelog"] = f"v{VERSION_NAME}: Repositorio alineado y limpio."
    json_path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"Actualizado {json_path.relative_to(ROOT)} -> {VERSION_NAME} ({VERSION_CODE})")

def update_gitignore(backup_dir: Path):
    gi_path = ROOT / ".gitignore"
    backup_file(gi_path, backup_dir)
    existing = gi_path.read_text(encoding="utf-8") if gi_path.exists() else ""
    lines = existing.splitlines()
    added = 0
    for item in GITIGNORE_ADDITIONS:
        if item not in lines:
            lines.append(item)
            added += 1
    gi_path.write_text("\n".join(lines).rstrip() + "\n", encoding="utf-8")
    print(f"Actualizado .gitignore ({added} reglas nuevas agregadas)")

def clean_zero_byte_root_files(backup_dir: Path):
    removed = 0
    for name in sorted(ZERO_BYTE_TRASH):
        p = ROOT / name
        if p.exists() and p.is_file() and p.stat().st_size == 0:
            backup_file(p, backup_dir)
            p.unlink()
            removed += 1
    print(f"Eliminados {removed} archivos vacios (0 bytes) de la raiz")

def archive_root_legacy_scripts(backup_dir: Path):
    archive_dir = ROOT / "scripts" / "legacy_archive"
    moved = 0
    for name in sorted(ROOT_LEGACY_SCRIPTS):
        p = ROOT / name
        if p.exists() and p.is_file():
            backup_file(p, backup_dir)
            archive_dir.mkdir(parents=True, exist_ok=True)
            target = archive_dir / name
            if target.exists():
                target.unlink()
            shutil.move(str(p), str(target))
            moved += 1
    print(f"Movidos {moved} scripts antiguos de la raiz a scripts/legacy_archive/")

def main():
    stamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    backup_dir = ROOT / f".backup_v3_24_5_{stamp}"
    backup_dir.mkdir(parents=True, exist_ok=True)

    update_gradle_kts(backup_dir)
    update_version_json(ROOT / "version.json", backup_dir)
    update_version_json(ROOT / "release_out" / "version.json", backup_dir)
    update_gitignore(backup_dir)
    clean_zero_byte_root_files(backup_dir)
    archive_root_legacy_scripts(backup_dir)

    print(f"Respaldo guardado en: {backup_dir.name}")
    print("Listo para compilar y verificar con ./gradlew assembleDebug")

if __name__ == "__main__":
    main()
