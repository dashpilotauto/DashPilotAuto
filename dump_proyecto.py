import os
from pathlib import Path

# Carpeta actual (raíz del proyecto)
ROOT = Path(".").resolve()
OUTPUT_FILE = ROOT / "dashpilot_full_dump.txt"

# Carpetas que se ignoran por completo
IGNORE_DIRS = {
    ".git", ".gradle", ".idea", "build", "captures",
    "__pycache__", "_audit_dumps", "release_out", "scripts",
    ".cxx", "gradle/wrapper"
}

# Extensiones de código y configuración que SÍ nos interesan
INCLUDE_EXTS = {
    ".kt", ".java", ".xml", ".gradle", ".kts",
    ".toml", ".properties", ".pro", ".json", ".cfg"
}

# Archivos específicos a ignorar (para no meter dumps viejos ni ruido)
IGNORE_FILES = {
    "dashpilot_full_dump.txt",
    "dump_proyecto.py",
    "local.properties",
    "gradlew",
    "gradlew.bat"
}

def should_ignore_dir(path: Path) -> bool:
    parts = set(path.relative_to(ROOT).parts)
    if parts & IGNORE_DIRS:
        return True
    rel = path.relative_to(ROOT).as_posix()
    if rel.startswith("gradle/wrapper"):
        return True
    return False

def should_include_file(path: Path) -> bool:
    name = path.name
    if name in IGNORE_FILES:
        return False
    # Ignorar dumps viejos si existen
    if name.startswith("project_dump_") or name.startswith("project_index_") or name.startswith("src_only_"):
        return False
    if path.suffix.lower() in INCLUDE_EXTS:
        return True
    return False

files_to_dump = []
for dirpath, dirnames, filenames in os.walk(ROOT):
    dp = Path(dirpath)
    # Filtrar carpetas in-place para no recorrerlas
    dirnames[:] = [
        d for d in sorted(dirnames)
        if not should_ignore_dir(dp / d)
    ]
    if should_ignore_dir(dp):
        continue
    for f in sorted(filenames):
        fp = dp / f
        if should_include_file(fp):
            files_to_dump.append(fp)

with open(OUTPUT_FILE, "w", encoding="utf-8", errors="replace") as out:
    out.write(f"PROJECT ROOT: {ROOT.name}\n")
    out.write(f"TOTAL FILES: {len(files_to_dump)}\n")
    out.write("=" * 80 + "\n")
    out.write("FILE TREE:\n")
    out.write("=" * 80 + "\n")
    for fp in files_to_dump:
        rel = fp.relative_to(ROOT).as_posix()
        size = fp.stat().st_size
        out.write(f"- {rel} ({size} bytes)\n")

    out.write("\n" + "=" * 80 + "\n")
    out.write("FULL FILE CONTENTS:\n")
    out.write("=" * 80 + "\n\n")

    for fp in files_to_dump:
        rel = fp.relative_to(ROOT).as_posix()
        try:
            content = fp.read_text(encoding="utf-8", errors="replace")
        except Exception as e:
            content = f"[ERROR LEYENDO ARCHIVO: {e}]"
        lines = content.count("\n") + (1 if content else 0)
        out.write("\n" + "#" * 80 + "\n")
        out.write(f"### FILE: {rel} | LINES: {lines}\n")
        out.write("#" * 80 + "\n")
        out.write(content)
        if not content.endswith("\n"):
            out.write("\n")

total_kb = OUTPUT_FILE.stat().st_size / 1024
print(f"Listo! Se recopilaron {len(files_to_dump)} archivos.")
print(f"Archivo generado: {OUTPUT_FILE}")
print(f"Tamaño total: {total_kb:.1f} KB")
