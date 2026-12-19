import json
import os
import re
from pathlib import Path

ROOT = Path(".").resolve()
VERSION = "v3.24.7"

EXCLUDE_DIRS = {
    ".git",
    ".gradle",
    ".idea",
    "build",
    "release_out",
    "_audit_dumps",
    "__pycache__",
    ".kotlin",
}

EXCLUDE_FILES = {
    "scan_project.py",
    "project_index_v3.24.7.json",
    "project_dump_v3.24.7.txt",
    "src_only_v3.24.6.txt",
    "project_index_v3.24.6.json",
    "project_dump_v3.24.6.txt",
}

INCLUDE_EXTS = {
    ".kt",
    ".kts",
    ".java",
    ".xml",
    ".json",
    ".toml",
    ".md",
    ".py",
    ".properties",
}

SYMBOL_RE = re.compile(
    r"^\s*(?:@Composable\s+|private\s+|internal\s+|public\s+|data\s+|sealed\s+|enum\s+|abstract\s+|suspend\s+)*"
    r"(?:class|object|interface|fun)\s+([A-Za-z0-9_]+)"
)

def should_skip_dir(rel_parts: tuple[str, ...]) -> bool:
    return any(part in EXCLUDE_DIRS for part in rel_parts)

def should_include_file(path: Path, rel_path: Path) -> bool:
    if path.name in EXCLUDE_FILES:
        return False
    # Excluir scripts shell de release y dumps previos
    if rel_path.parts and rel_path.parts[0] == "scripts" and path.suffix == ".sh":
        return False
    if path.name.startswith("src_only_") and path.suffix == ".txt":
        return False
    if path.name.startswith("project_dump_") and path.suffix == ".txt":
        return False
    if path.name.startswith("project_index_") and path.suffix == ".json":
        return False
    return path.suffix.lower() in INCLUDE_EXTS

def main() -> None:
    files_data = []
    dump_lines = [
        f"# DASHPILOTAUTO {VERSION} FULL PROJECT DUMP",
        f"# ROOT: {ROOT}",
        "",
    ]

    for current_root, dirs, filenames in os.walk(ROOT):
        current_path = Path(current_root)
        rel_dir = current_path.relative_to(ROOT)

        dirs[:] = sorted(
            d for d in dirs if not should_skip_dir(rel_dir.parts + (d,))
        )

        for filename in sorted(filenames):
            full_path = current_path / filename
            rel_path = full_path.relative_to(ROOT)

            if should_skip_dir(rel_path.parts[:-1]):
                continue
            if not should_include_file(full_path, rel_path):
                continue

            try:
                content = full_path.read_text(encoding="utf-8")
            except UnicodeDecodeError:
                content = full_path.read_text(encoding="latin-1", errors="replace")

            lines = content.splitlines()
            symbols = []
            for idx, line in enumerate(lines, start=1):
                match = SYMBOL_RE.match(line)
                if match:
                    symbols.append({"name": match.group(1), "line": idx})

            rel_str = rel_path.as_posix()
            files_data.append(
                {
                    "path": rel_str,
                    "bytes": full_path.stat().st_size,
                    "lines": len(lines),
                    "symbols": symbols,
                }
            )

            dump_lines.append("=" * 80)
            dump_lines.append(f"FILE: {rel_str} | LINES: {len(lines)}")
            dump_lines.append("=" * 80)
            dump_lines.extend(lines)
            dump_lines.append("")

    index_path = ROOT / f"project_index_{VERSION}.json"
    dump_path = ROOT / f"project_dump_{VERSION}.txt"

    index_payload = {
        "version": VERSION,
        "file_count": len(files_data),
        "total_lines": sum(item["lines"] for item in files_data),
        "files": files_data,
    }

    index_path.write_text(json.dumps(index_payload, indent=2, ensure_ascii=False), encoding="utf-8")
    dump_path.write_text("\n".join(dump_lines), encoding="utf-8")

    print(f"Listo: {index_path.name} ({len(files_data)} archivos)")
    print(f"Listo: {dump_path.name} ({sum(item['lines'] for item in files_data)} líneas)")

if __name__ == "__main__":
    main()
