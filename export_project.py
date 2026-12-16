import os
from pathlib import Path

ROOT = Path(".").resolve()
OUT_FILE = ROOT / "project_dump.txt"

EXCLUDE_DIRS = {
    ".git", ".gradle", ".idea", "build", "captures",
    "node_modules", "__pycache__", ".venv", "venv", "dist", "out"
}

EXCLUDE_EXTS = {
    ".png", ".jpg", ".jpeg", ".webp", ".gif", ".ico", ".mp4", ".mp3", ".wav",
    ".apk", ".aab", ".jar", ".class", ".so", ".dex", ".jks", ".keystore",
    ".zip", ".tar", ".gz", ".7z", ".pdf", ".db", ".sqlite", ".lock"
}

EXCLUDE_FILES = {
    "local.properties", "project_dump.txt", ".DS_Store"
}

MAX_FILE_BYTES = 250_000

def should_skip_dir(dir_name: str) -> bool:
    return dir_name in EXCLUDE_DIRS

def is_text_file(path: Path) -> bool:
    if path.name in EXCLUDE_FILES:
        return False
    if path.suffix.lower() in EXCLUDE_EXTS:
        return False
    try:
        if path.stat().st_size > MAX_FILE_BYTES:
            return False
        with open(path, "rb") as f:
            chunk = f.read(1024)
            return b"\x00" not in chunk
    except OSError:
        return False

def build_tree(root: Path) -> list[str]:
    lines = [f"{root.name}/"]
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted([d for d in dirnames if not should_skip_dir(d)])
        filenames = sorted(filenames)
        rel_dir = Path(dirpath).relative_to(root)
        depth = 0 if str(rel_dir) == "." else len(rel_dir.parts)
        indent = "  " * depth
        if str(rel_dir) != ".":
            lines.append(f"{indent}  {rel_dir.name}/")
        for fname in filenames:
            lines.append(f"{indent}    {fname}")
    return lines

def main():
    files_collected = []
    for dirpath, dirnames, filenames in os.walk(ROOT):
        dirnames[:] = sorted([d for d in dirnames if not should_skip_dir(d)])
        for fname in sorted(filenames):
            full_path = Path(dirpath) / fname
            if is_text_file(full_path):
                files_collected.append(full_path)

    with open(OUT_FILE, "w", encoding="utf-8") as out:
        out.write("=== ESTRUCTURA DEL PROYECTO ===\n")
        out.write("\n".join(build_tree(ROOT)))
        out.write(f"\n\n=== TOTAL DE ARCHIVOS: {len(files_collected)} ===\n")

        for fpath in files_collected:
            rel = fpath.relative_to(ROOT).as_posix()
            out.write(f"\n\n==================== FILE: {rel} ====================\n")
            try:
                content = fpath.read_text(encoding="utf-8", errors="replace")
                out.write(content)
            except Exception as e:
                out.write(f"[ERROR LEYENDO ARCHIVO: {e}]")

    print(f"Listo: {OUT_FILE} ({len(files_collected)} archivos exportados)")

if __name__ == "__main__":
    main()
