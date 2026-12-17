import os
from pathlib import Path
import re

ROOT_DIR = Path(".").resolve()

EXCLUDE_DIRS = {
    ".git",
    ".gradle",
    ".idea",
    ".kotlin",
    "build",
    "captures",
    "release_out",
    "node_modules",
    "__pycache__",
    ".venv",
    "venv",
    "dist",
    "out",
}

INCLUDE_EXTS = {
    ".kt",
    ".kts",
    ".java",
    ".xml",
    ".gradle",
    ".py",
    ".js",
    ".ts",
    ".tsx",
    ".html",
    ".css",
    ".json",
    ".md",
    ".sh",
    ".pro",
}

IGNORE_NAMES = {
    "scan_project.py",
    "export_project.py",
    "project_index.txt",
    "project_context_full.txt",
    "project_dump.txt",
}

MAX_FILE_SIZE_BYTES = 512 * 1024  # 512 KB por archivo


def should_skip_dir(dir_name: str) -> bool:
    return dir_name in EXCLUDE_DIRS or dir_name.startswith(".cxx")


def extract_symbols(content: str, ext: str) -> list[str]:
    found = []
    if ext in {".kt", ".kts"}:
        patterns = [
            r"^\s*(?:@Composable\s+)?(?:suspend\s+)?fun\s+([A-Za-z0-9_]+)",
            r"^\s*(?:data\s+|sealed\s+|enum\s+|object\s+|class\s+|interface\s+)([A-Za-z0-9_]+)",
            r"^\s*(?:private\s+|internal\s+|public\s+)?(?:val|var)\s+([A-Za-z0-9_]+)",
        ]
        for pat in patterns:
            for m in re.finditer(pat, content, re.MULTILINE):
                found.append(m.group(1))
    elif ext == ".py":
        for m in re.finditer(r"^\s*(?:def|class)\s+([A-Za-z0-9_]+)", content, re.MULTILINE):
            found.append(m.group(1))
    elif ext in {".js", ".ts", ".tsx"}:
        for m in re.finditer(
            r"^\s*(?:export\s+)?(?:async\s+)?function\s+([A-Za-z0-9_]+)|^\s*(?:const|let|var)\s+([A-Za-z0-9_]+)\s*=",
            content,
            re.MULTILINE,
        ):
            name = m.group(1) or m.group(2)
            if name:
                found.append(name)

    seen = set()
    unique = []
    for item in found:
        if item not in seen:
            seen.add(item)
            unique.append(item)
        if len(unique) >= 40:
            break
    return unique


def extract_imports(content: str, ext: str) -> list[str]:
    imports = []
    if ext in {".kt", ".kts", ".java"}:
        for m in re.finditer(r"^\s*import\s+([A-Za-z0-9_.*]+)", content, re.MULTILINE):
            imp = m.group(1)
            if "dashpilotauto" in imp or "dashfilter2" in imp or "compose" in imp:
                imports.append(imp.split(".")[-1])
    seen = set()
    unique = []
    for item in imports:
        if item not in seen:
            seen.add(item)
            unique.append(item)
        if len(unique) >= 20:
            break
    return unique


def main():
    files_collected = []

    for current_root, dirs, files in os.walk(ROOT_DIR):
        dirs[:] = sorted([d for d in dirs if not should_skip_dir(d)])
        for fname in sorted(files):
            fpath = Path(current_root) / fname
            if fpath.name in IGNORE_NAMES:
                continue
            ext = fpath.suffix.lower()
            if ext not in INCLUDE_EXTS:
                continue
            try:
                size = fpath.stat().st_size
                if size > MAX_FILE_SIZE_BYTES:
                    continue
                text = fpath.read_text(encoding="utf-8", errors="replace")
            except OSError:
                continue

            rel_path = fpath.relative_to(ROOT_DIR).as_posix()
            line_count = text.count("\n") + (1 if text else 0)
            symbols = extract_symbols(text, ext)
            imports = extract_imports(text, ext)
            files_collected.append((rel_path, size, line_count, symbols, imports, text))

    index_lines = [
        f"PROJECT ROOT: {ROOT_DIR}",
        f"TOTAL FILES SCANNED: {len(files_collected)}",
        "=" * 80,
        "",
    ]
    for rel_path, size, line_count, symbols, imports, _ in files_collected:
        index_lines.append(f"- {rel_path} ({line_count} lines, {size} bytes)")
        if symbols:
            index_lines.append(f"  Symbols: {', '.join(symbols)}")
        if imports:
            index_lines.append(f"  Refs: {', '.join(imports)}")

    Path("project_index.txt").write_text("\n".join(index_lines) + "\n", encoding="utf-8")

    full_lines = [
        f"PROJECT ROOT: {ROOT_DIR}",
        f"TOTAL FILES SCANNED: {len(files_collected)}",
        "=" * 80,
        "",
    ]
    for rel_path, size, line_count, symbols, imports, text in files_collected:
        full_lines.append("#" * 80)
        full_lines.append(f"FILE: {rel_path} | LINES: {line_count} | BYTES: {size}")
        if symbols:
            full_lines.append(f"SYMBOLS: {', '.join(symbols)}")
        if imports:
            full_lines.append(f"REFS: {', '.join(imports)}")
        full_lines.append("#" * 80)
        for idx, line in enumerate(text.splitlines(), start=1):
            full_lines.append(f"{idx:4d} | {line}")
        full_lines.append("")

    Path("project_context_full.txt").write_text("\n".join(full_lines) + "\n", encoding="utf-8")
    print(f"Escaneados {len(files_collected)} archivos.")
    print("Generados: project_index.txt y project_context_full.txt")


if __name__ == "__main__":
    main()
