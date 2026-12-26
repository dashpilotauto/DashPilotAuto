import os
from pathlib import Path
from datetime import datetime

root = Path.cwd()
stamp = datetime.now().strftime("%Y%m%d_%H%M")
out_dir = root / f"respaldo_dashpilot_{stamp}"
out_dir.mkdir(exist_ok=True)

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
    "local.properties", "gradlew", "gradlew.bat"
}

def collect_files(base_dir: Path):
    collected = []
    for dirpath, dirnames, filenames in os.walk(base_dir):
        dirnames[:] = sorted(
            d for d in dirnames
            if d not in IGNORED_DIRS
            and not d.startswith(".")
            and not d.startswith("respaldo_dashpilot_")
        )
        for filename in sorted(filenames):
            if filename in IGNORED_FILES or filename.startswith("."):
                continue
            if ".bak" in filename or filename.endswith(".txt") or filename.endswith(".py") or filename.endswith(".sh"):
                continue
            file_path = Path(dirpath) / filename
            if file_path.suffix.lower() in ALLOWED_EXTENSIONS:
                collected.append(file_path)
    return collected

def build_tree(files, base_dir: Path) -> str:
    lines = [f"{base_dir.name}/"]
    seen = set()
    for f in files:
        parts = f.relative_to(base_dir).parts
        for i in range(len(parts) - 1):
            t = parts[:i + 1]
            if t not in seen:
                seen.add(t)
                lines.append(f"{'  ' * i}├── {parts[i]}/")
        lines.append(f"{'  ' * (len(parts) - 1)}├── {parts[-1]}")
    return "\n".join(lines)

files = collect_files(root)
entries = []
total_lines = 0

for f in files:
    rel = f.relative_to(root).as_posix()
    content = f.read_text(encoding="utf-8", errors="replace")
    line_count = content.count("\n") + (1 if content and not content.endswith("\n") else 0)
    total_lines += line_count
    entries.append((rel, line_count, content))

# 1. Índice y estructura completa
index_path = out_dir / "00_ESTRUCTURA_E_INDICE.txt"
with open(index_path, "w", encoding="utf-8") as idx_out:
    idx_out.write(f"PROYECTO: {root.name} (RESPALDO LIMPIO)\n")
    idx_out.write(f"FECHA: {datetime.now().strftime('%Y-%m-%d %H:%M:%S')}\n")
    idx_out.write(f"TOTAL ARCHIVOS: {len(entries)} | TOTAL LÍNEAS: {total_lines}\n")
    idx_out.write("================================================================\n\n")
    idx_out.write("### ESTRUCTURA ###\n")
    idx_out.write(build_tree(files, root))
    idx_out.write("\n\n### ÍNDICE DE ARCHIVOS ###\n")
    for i, (rel, lc, _) in enumerate(entries, 1):
        idx_out.write(f"{i:03d}. {rel} ({lc} líneas)\n")

# 2. Dividir código completo en partes seguras (máx. 5500 líneas por archivo)
MAX_LINES = 5500
part_num = 1
chunk = []
chunk_lines = 0
generated_parts = []

def flush_chunk(num, items, lines_sum):
    part_file = out_dir / f"parte_{num:02d}_codigo.txt"
    with open(part_file, "w", encoding="utf-8") as out:
        out.write(f"RESPALDO PARTE {num:02d} | ARCHIVOS: {len(items)} | LÍNEAS: {lines_sum}\n")
        out.write("================================================================\n\n")
        for rel, lc, content in items:
            out.write(f"===== INICIO: {rel} ({lc} líneas) =====\n")
            out.write(content)
            if content and not content.endswith("\n"):
                out.write("\n")
            out.write(f"===== FIN: {rel} =====\n\n")
    generated_parts.append((part_file.name, len(items), lines_sum))

for entry in entries:
    _, lc, _ = entry
    if chunk and (chunk_lines + lc > MAX_LINES):
        flush_chunk(part_num, chunk, chunk_lines)
        part_num += 1
        chunk = []
        chunk_lines = 0
    chunk.append(entry)
    chunk_lines += lc

if chunk:
    flush_chunk(part_num, chunk, chunk_lines)

print(f"✅ Respaldo completo generado en: {out_dir.name}/")
print(f"📁 Total archivos: {len(entries)} | 📝 Total líneas: {total_lines}")
print(f"   • {index_path.name}")
for name, count, lsum in generated_parts:
    print(f"   • {name} ({count} archivos, {lsum} líneas)")
