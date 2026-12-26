import os
from pathlib import Path
from datetime import datetime

OUTPUT_FILE = "dashpilot_main_limpio.txt"

IGNORED_DIRS = {
    ".git", ".gradle", ".idea", "build", "out",
    "release_out", "_audit_dumps", "captures",
    "__pycache__", "node_modules", ".kotlin",
    "backups", "test", "androidTest"
}

ALLOWED_EXTENSIONS = {
    ".kt", ".java", ".xml", ".gradle", ".kts",
    ".properties", ".toml", ".pro", ".json"
}

IGNORED_FILES = {
    OUTPUT_FILE,
    "recopilar_proyecto.py",
    "scan_project.py",
    "export_project.py",
    "local.properties",
    "gradlew",
    "gradlew.bat",
    "dashpilot_full_dump.txt",
    "dashpilot_main_only.txt"
}

def collect_files(root: Path):
    collected = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(
            d for d in dirnames
            if d not in IGNORED_DIRS and not d.startswith(".")
        )
        for filename in sorted(filenames):
            if filename in IGNORED_FILES or filename.startswith("."):
                continue
            if filename.endswith(".txt"):
                continue
            file_path = Path(dirpath) / filename
            if file_path.suffix.lower() in ALLOWED_EXTENSIONS:
                collected.append(file_path)
    return collected

def main():
    root = Path.cwd()
    files = collect_files(root)
    total_lines = 0
    entries = []

    for f in files:
        rel = f.relative_to(root).as_posix()
        content = f.read_text(encoding="utf-8", errors="replace")
        lines = content.count("\n") + (1 if content and not content.endswith("\n") else 0)
        total_lines += lines
        entries.append((rel, lines, content))

    with open(OUTPUT_FILE, "w", encoding="utf-8") as out:
        out.write(f"PROYECTO: {root.name} (MAIN LIMPIO)\n")
        out.write(f"GENERADO: {datetime.now().strftime('%Y-%m-%d %H:%M:%S')}\n")
        out.write(f"TOTAL ARCHIVOS: {len(entries)} | TOTAL LÍNEAS: {total_lines}\n")
        out.write("================================================================\n\n")
        for idx, (rel, lines, _) in enumerate(entries, 1):
            out.write(f"{idx:03d}. {rel} ({lines} líneas)\n")
        out.write("\n================================================================\n\n")
        for rel, lines, content in entries:
            out.write(f"===== INICIO: {rel} ({lines} líneas) =====\n")
            out.write(content)
            if content and not content.endswith("\n"):
                out.write("\n")
            out.write(f"===== FIN: {rel} =====\n\n")

    size_kb = Path(OUTPUT_FILE).stat().st_size / 1024
    print(f"✅ Listo: {OUTPUT_FILE}")
    print(f"📁 Archivos: {len(entries)} | 📝 Líneas: {total_lines} | 💾 Tamaño: {size_kb:.1f} KB")

if __name__ == "__main__":
    main()
