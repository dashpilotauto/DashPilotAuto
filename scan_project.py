import os
import re
import json
from datetime import datetime

ROOT = os.path.abspath(".")
VERSION = "v3.24.6"

EXCLUDE_DIRS = {
    ".git", ".gradle", ".idea", "build", "captures",
    ".DS_Store", "__pycache__", "node_modules"
}

INCLUDE_EXTS = {
    ".kt", ".kts", ".xml", ".json", ".md", ".py", ".sh", ".gradle"
}

MAX_FILE_BYTES = 300_000

SYMBOL_PATTERNS = [
    ("package", re.compile(r"^\s*package\s+([\w.]+)")),
    ("composable", re.compile(r"^\s*(?:@Composable\s+)?(?:suspend\s+)?fun\s+([A-Za-z0-9_]+)")),
    ("class_or_obj", re.compile(r"^\s*(?:abstract\s+|sealed\s+|open\s+|data\s+|inner\s+)?(?:class|object|interface)\s+([A-Za-z0-9_]+)")),
]

def should_skip_dir(name: str) -> bool:
    return name in EXCLUDE_DIRS or name.startswith(".cxx")

def iter_files(root: str):
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = sorted(d for d in dirnames if not should_skip_dir(d))
        for fname in sorted(filenames):
            if fname == "scan_project.py" or fname.startswith("project_dump_") or fname.startswith("project_index_"):
                continue
            ext = os.path.splitext(fname)[1].lower()
            if ext in INCLUDE_EXTS or fname in {"AndroidManifest.xml", "proguard-rules.pro"}:
                full = os.path.join(dirpath, fname)
                rel = os.path.relpath(full, root)
                yield full, rel

def extract_symbols(text: str):
    pkg = None
    composables_or_funs = []
    types = []
    services = []

    for line in text.splitlines():
        m_pkg = SYMBOL_PATTERNS[0][1].match(line)
        if m_pkg and not pkg:
            pkg = m_pkg.group(1)

        m_type = SYMBOL_PATTERNS[2][1].match(line)
        if m_type:
            t_name = m_type.group(1)
            types.append(t_name)
            if "Service" in t_name or "Receiver" in t_name or "Activity" in t_name:
                services.append(t_name)

        m_fun = SYMBOL_PATTERNS[1][1].match(line)
        if m_fun:
            f_name = m_fun.group(1)
            if f_name not in composables_or_funs:
                composables_or_funs.append(f_name)

    return {
        "package": pkg,
        "types": types[:40],
        "services_or_activities": services[:20],
        "functions": composables_or_funs[:80],
    }

def main():
    index_data = {
        "project": "DashPilotAuto",
        "version": VERSION,
        "generated_at": datetime.now().isoformat(),
        "root": ROOT,
        "files": [],
    }

    dump_path = os.path.join(ROOT, f"project_dump_{VERSION}.txt")
    index_path = os.path.join(ROOT, f"project_index_{VERSION}.json")

    total_files = 0
    total_lines = 0

    with open(dump_path, "w", encoding="utf-8", errors="replace") as dump_f:
        dump_f.write(f"PROJECT: DashPilotAuto | VERSION: {VERSION} | GENERATED: {index_data['generated_at']}\n")
        dump_f.write("=" * 90 + "\n\n")

        for full, rel in iter_files(ROOT):
            size = os.path.getsize(full)
            if size > MAX_FILE_BYTES:
                index_data["files"].append({
                    "path": rel,
                    "bytes": size,
                    "skipped_content": True,
                })
                continue

            with open(full, "r", encoding="utf-8", errors="replace") as f:
                content = f.read()

            lines = content.splitlines()
            line_count = len(lines)
            total_files += 1
            total_lines += line_count

            symbols = extract_symbols(content)
            entry = {
                "path": rel,
                "bytes": size,
                "lines": line_count,
                **symbols,
            }
            index_data["files"].append(entry)

            dump_f.write(f"FILE: {rel} ({line_count} lines, {size} bytes)\n")
            if symbols["package"]:
                dump_f.write(f"PACKAGE: {symbols['package']}\n")
            if symbols["types"]:
                dump_f.write(f"TYPES: {', '.join(symbols['types'])}\n")
            if symbols["functions"]:
                dump_f.write(f"FUNCTIONS: {', '.join(symbols['functions'])}\n")
            dump_f.write("-" * 90 + "\n")
            dump_f.write(content)
            if not content.endswith("\n"):
                dump_f.write("\n")
            dump_f.write("\n" + "=" * 90 + "\n\n")

    index_data["summary"] = {
        "total_files": total_files,
        "total_lines": total_lines,
    }

    with open(index_path, "w", encoding="utf-8") as idx_f:
        json.dump(index_data, idx_f, indent=2, ensure_ascii=False)

    print(f"Listo: {total_files} archivos, {total_lines} líneas.")
    print(f"Índice: {index_path}")
    print(f"Volcado: {dump_path}")

if __name__ == "__main__":
    main()
