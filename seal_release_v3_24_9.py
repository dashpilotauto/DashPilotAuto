from pathlib import Path
import json
import re
import subprocess

ROOT = Path.cwd()
VERSION_NAME = "3.24.9"
VERSION_CODE = 32490
TAG = f"v{VERSION_NAME}"

# 1. Verificar que DashPilotAccessibilityService.kt no contenga clases/composables de la burbuja
acc_path = ROOT / "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt"
if acc_path.exists():
    acc_src = acc_path.read_text(encoding="utf-8")
    forbidden = ["class FloatingOfferBubbleService", "enum class BubbleDesign", "fun BubbleThemeWrapper", "fun UnTimeCircleTenMinBubble"]
    hits = [tok for tok in forbidden if tok in acc_src]
    if hits:
        raise SystemExit(
            f"[STOP] DashPilotAccessibilityService.kt aún tiene código duplicado de burbuja ({', '.join(hits)}). "
            "Reemplázalo primero con el código limpio de DashPilotAccessibilityService.kt y vuelve a ejecutar."
        )

# 2. Actualizar versionName / versionCode en build.gradle.kts o build.gradle (si aplica)
for gradle_file in [ROOT / "app/build.gradle.kts", ROOT / "app/build.gradle"]:
    if gradle_file.exists():
        text = gradle_file.read_text(encoding="utf-8")
        new_text = re.sub(r'(versionCode\s*=?\s*)\d+', rf'\g<1>{VERSION_CODE}', text)
        new_text = re.sub(r'(versionName\s*=?\s*)"[^"]+"', rf'\g<1>"{VERSION_NAME}"', new_text)
        if new_text != text:
            gradle_file.write_text(new_text, encoding="utf-8")
            print(f"[OK] Actualizado {gradle_file.name} -> {VERSION_NAME} ({VERSION_CODE})")

# 3. Actualizar/sellar version.json con URLs planas (sin Markdown)
vjson = ROOT / "version.json"
data = {}
if vjson.exists():
    try:
        data = json.loads(vjson.read_text(encoding="utf-8"))
    except Exception:
        data = {}

for k, v in list(data.items()):
    if isinstance(v, str):
        m = re.match(r"^\[[^\]]+\]\((https?://[^)]+)\)$", v.strip())
        if m:
            data[k] = m.group(1)

data["versionName"] = VERSION_NAME
data["versionCode"] = VERSION_CODE
data["apkUrl"] = data.get("apkUrl") or f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/{TAG}/DashPilotAuto-{TAG}.apk"
data["changelog"] = (
    f"Release {TAG}: limpieza de colisiones en servicios, persistencia diaria de ganancia neta y gastos, "
    "bloqueo de autoclick durante TTS y modo No expandir (-2) estricto."
)
vjson.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print("[OK] Sellado version.json en v3.24.9")

# 4. Asegurar exclusiones en .gitignore
gitignore = ROOT / ".gitignore"
existing = gitignore.read_text(encoding="utf-8") if gitignore.exists() else ""
lines = {ln.strip() for ln in existing.splitlines()}
required = ["release_out/", "_audit_dumps/", "project_index_*.json", "project_dump_*.txt", "src_only_*.txt", "*.bak"]
missing = [r for r in required if r not in lines]
if missing:
    sep = "" if (not existing or existing.endswith("\n")) else "\n"
    gitignore.write_text(existing + sep + "\n".join(missing) + "\n", encoding="utf-8")
    print(f"[OK] .gitignore actualizado: {', '.join(missing)}")

# 5. Copiar APK de release/debug a release_out/ tras compilar
print("[INFO] Listo para compilar.")
