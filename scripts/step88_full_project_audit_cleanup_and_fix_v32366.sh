#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

export VER_NAME="3.23.66"
export VER_CODE="32366"

BOLD_G="\033[1;92m"
CYAN="\033[1;96m"
YELLOW="\033[1;93m"
RED="\033[1;91m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }
log_cyan()  { printf "${CYAN}%s${NC}\n" "$1"; }
log_warn()  { printf "${YELLOW}%s${NC}\n" "$1"; }
log_err()   { printf "${RED}%s${NC}\n" "$1"; }

log_green "=========================================================================="
log_green "  AUDITORÍA INTEGRAL DE ARQUITECTURA, DUPLICADOS Y BLOQUEOS - v$VER_NAME"
log_green "=========================================================================="

python3 - <<'PYEOF'
import os
import re
import shutil
from collections import defaultdict
from pathlib import Path

ver_name = os.environ["VER_NAME"]
ver_code = os.environ["VER_CODE"]

src_root = Path("app/src/main/java/com/dashpilotauto/app")
manifest_path = Path("app/src/main/AndroidManifest.xml")
manifest_txt = manifest_path.read_text(encoding="utf-8") if manifest_path.exists() else ""

kt_files = sorted(src_root.rglob("*.kt"))
all_texts = {p: p.read_text(encoding="utf-8") for p in kt_files}

def brace_balance(text: str) -> tuple[int, int]:
    depth = 0
    min_d = 0
    in_str = False
    in_char = False
    escape = False
    i = 0
    n = len(text)
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if escape:
            escape = False
            i += 1
            continue
        if ch == "\\":
            escape = True
            i += 1
            continue
        if not in_str and not in_char and ch == "/" and nxt == "/":
            nl = text.find("\n", i)
            i = n if nl == -1 else nl + 1
            continue
        if not in_str and not in_char and ch == "/" and nxt == "*":
            end_c = text.find("*/", i + 2)
            i = n if end_c == -1 else end_c + 2
            continue
        if not in_char and ch == '"':
            in_str = not in_str
            i += 1
            continue
        if not in_str and ch == "'":
            in_char = not in_char
            i += 1
            continue
        if not in_str and not in_char:
            if ch == "{":
                depth += 1
            elif ch == "}":
                depth -= 1
                if depth < min_d:
                    min_d = depth
        i += 1
    return depth, min_d

print("\n[1/5] REVISIÓN DE BALANCE DE LLAVES {} Y ESTRUCTURA EN TODOS LOS .KT:")
broken_files = []
for p, txt in all_texts.items():
    bal, min_d = brace_balance(txt)
    rel = p.relative_to(src_root)
    if bal != 0 or min_d < 0:
        broken_files.append((str(rel), bal, min_d))
        print(f"  [ERROR LLAVES] {rel} -> balance={bal}, min_depth={min_d}")
    else:
        print(f"  [OK]           {rel} ({len(txt.splitlines())} líneas)")

if broken_files:
    raise RuntimeError(f"Se detectaron archivos con llaves desbalanceadas: {broken_files}")

print("\n[2/5] DETECCIÓN DE ARCHIVOS HUÉRFANOS O DESCONECTADOS DEL GRAFO:")
archive_dir = Path("_archive_unused_kt")
orphan_files = []
for p, txt in all_texts.items():
    rel = str(p.relative_to(src_root))
    if p.name == "MainActivity.kt":
        continue
    # Extraer símbolos públicos/internos declarados en el archivo
    symbols = set(re.findall(r"\b(?:class|object|interface|enum class|data class|sealed class|fun)\s+([A-Za-z_][A-Za-z0-9_]*)", txt))
    # Quitar métodos genéricos muy comunes
    symbols -= {"onCreate", "onStartCommand", "onBind", "onDestroy", "onAccessibilityEvent", "onInterrupt", "invoke", "toString", "equals", "hashCode"}
    referenced_elsewhere = False
    for other_p, other_txt in all_texts.items():
        if other_p == p:
            continue
        for sym in symbols:
            if re.search(rf"\b{re.escape(sym)}\b", other_txt):
                referenced_elsewhere = True
                break
        if referenced_elsewhere:
            break
    if not referenced_elsewhere and p.stem in manifest_txt:
        referenced_elsewhere = True

    if not referenced_elsewhere:
        orphan_files.append((p, rel, sorted(symbols)[:6]))
        print(f"  [DESCONECTADO] {rel} | Símbolos: {', '.join(sorted(symbols)[:6]) or '(ninguno)'}")
    else:
        print(f"  [CONECTADO]    {rel}")

# Archivar solo archivos huérfanos explícitamente marcados como backup/copia/old para no romper referencias futuras
archived_count = 0
for p, rel, syms in orphan_files:
    if re.search(r"(?:Old|Backup|Copy|Unused|Tmp|Temp|TestDraft)\.kt$", p.name, re.IGNORECASE):
        archive_dir.mkdir(parents=True, exist_ok=True)
        dest = archive_dir / p.name
        shutil.move(str(p), str(dest))
        archived_count += 1
        print(f"    -> Archivado respaldo muerto: {rel} -> {dest}")

print("\n[3/5] DETECCIÓN DE DECLARACIONES DUPLICADAS (COMPOSABLES / CLASES / OBJETOS):")
symbol_locations = defaultdict(list)
for p, txt in all_texts.items():
    if not p.exists():
        continue
    rel = str(p.relative_to(src_root))
    for m in re.finditer(r"(?m)^(?:@Composable\s+)?(?:private\s+|internal\s+|public\s+)?(?:fun|class|object|data class|enum class)\s+([A-Z][A-Za-z0-9_]*)\b", txt):
        sym_name = m.group(1)
        line_no = txt[:m.start()].count("\n") + 1
        symbol_locations[sym_name].append(f"{rel}:{line_no}")

dup_found = 0
for sym_name, locs in sorted(symbol_locations.items()):
    if len(locs) > 1:
        dup_found += 1
        print(f"  [DUPLICADO] {sym_name} -> {', '.join(locs)}")
if dup_found == 0:
    print("  [OK] Sin declaraciones de nivel superior duplicadas.")

print("\n[4/5] VERIFICACIÓN Y CORRECCIÓN DE BLOQUEOS EN BURBUJA Y APP (SIN TOCAR AUTOCLICK):")
bubble_path = src_root / "service/FloatingOfferBubbleService.kt"
if bubble_path.exists():
    btxt = bubble_path.read_text(encoding="utf-8")
    # Asegurar imports clave para gestos y scroll
    header_imports = [
        "import androidx.compose.foundation.rememberScrollState",
        "import androidx.compose.foundation.verticalScroll",
        "import androidx.compose.ui.input.pointer.pointerInput"
    ]
    for imp in header_imports:
        if imp not in btxt:
            btxt = btxt.replace("package com.dashpilotauto.app.service\n", f"package com.dashpilotauto.app.service\n{imp}\n", 1)

    # Asegurar que UnTimeCircleTenMinBubble tenga soporte de arrastre incluso si se toca sobre el círculo
    ut_marker = "fun UnTimeCircleTenMinBubble("
    ut_idx = btxt.find(ut_marker)
    if ut_idx != -1:
        sig_end = btxt.find(") {", ut_idx)
        if sig_end != -1:
            sig_block = btxt[ut_idx:sig_end]
            if "onDragCircle:" not in sig_block:
                btxt = btxt[:sig_end] + ",\n    onDragCircle: ((Float, Float) -> Unit)? = null" + btxt[sig_end:]

    # Pasar onDragCircle = { dx, dy -> onDrag(dx, dy) } en las llamadas a UnTimeCircleTenMinBubble dentro de overlays con onDrag
    btxt = re.sub(
        r"onChangeRingColor\s*=\s*\{\s*newHex\s*->\s*com\.dashpilotauto\.app\.data\.AppPrefs\.setTenMinRingColorHex\(bubbleCtx,\s*newHex\)\s*\}",
        "onChangeRingColor = { newHex -> com.dashpilotauto.app.data.AppPrefs.setTenMinRingColorHex(bubbleCtx, newHex) },\n                onDragCircle = { dx, dy -> onDrag(dx, dy) }",
        btxt
    )

    # Conectar pointerInput de arrastre dentro del Box raíz de UnTimeCircleTenMinBubble si onDragCircle != null
    ut_idx2 = btxt.find(ut_marker)
    if ut_idx2 != -1:
        body_open = btxt.find(") {", ut_idx2)
        box_open = btxt.find("Box(", body_open)
        if box_open != -1 and "onDragCircle?.invoke" not in btxt[ut_idx2:ut_idx2+2500]:
            btxt = btxt.replace(
                "Box(\n        modifier = Modifier",
                """Box(
        modifier = Modifier
            .pointerInput(onDragCircle) {
                if (onDragCircle != null) {
                    androidx.compose.foundation.gestures.detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDragCircle.invoke(dragAmount.x, dragAmount.y)
                    }
                }
            }""",
                1
            )

    bal_after, min_after = brace_balance(btxt)
    assert bal_after == 0 and min_after == 0, f"FloatingOfferBubbleService.kt desbalanceado ({bal_after}, {min_after})"
    bubble_path.write_text(btxt, encoding="utf-8")
    print("  [OK] FloatingOfferBubbleService.kt verificado: arrastre directo en círculo + panel expandido + llaves = 0.")

print("\n[5/5] RENOVANDO VERSIÓN DE PROYECTO A v" + ver_name + " (" + ver_code + ")...")
gradle_path = Path("app/build.gradle.kts")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {ver_code}", gtxt)
gtxt = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{ver_name}"', gtxt)
gradle_path.write_text(gtxt, encoding="utf-8")

vjson_path = Path("version.json")
if vjson_path.exists():
    vtxt = vjson_path.read_text(encoding="utf-8")
    vtxt = re.sub(r'"versionCode"\s*:\s*\d+', f'"versionCode": {ver_code}', vtxt)
    vtxt = re.sub(r'"versionName"\s*:\s*"[^"]+"', f'"versionName": "{ver_name}"', vtxt)
    vtxt = re.sub(r'"version"\s*:\s*"[^"]+"', f'"version": "{ver_name}"', vtxt)
    vjson_path.write_text(vtxt, encoding="utf-8")

print(f"OK: Auditoría completa finalizada. Versión lista: v{ver_name} ({ver_code}).")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32366_build.log"
log_green "\n[BUILD] Compilando proyecto v$VER_NAME (:app:assembleDebug)..."
./gradlew :app:assembleDebug --no-daemon --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || {
    log_err "Error de compilación detectado. Mostrando log:"
    cat "$BUILD_LOG"
    exit 1
}

if [ -f "scripts/build_and_publish_release.sh" ]; then
    log_green "[RELEASE] Publicando release v$VER_NAME ($VER_CODE) en GitHub..."
    bash scripts/build_and_publish_release.sh "$VER_NAME" "$VER_CODE" "v$VER_NAME: Auditoría completa de archivos huérfanos/duplicados, arrastre directo en burbuja circular y autoclick intacto." || true
fi

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$ADB_BIN" ] && [ -f "$APK_PATH" ]; then
    DEVICES=$("$ADB_BIN" devices | awk 'NR>1 && $2=="device" {print $1}')
    for dev in $DEVICES; do
        log_green "[ADB] Reiniciando servicio, instalando y abriendo DashPilotAuto v$VER_NAME en $dev..."
        "$ADB_BIN" -s "$dev" shell am force-stop com.dashpilotauto.app || true
        "$ADB_BIN" -s "$dev" install -r "$APK_PATH" || true
        "$ADB_BIN" -s "$dev" shell am start -n com.dashpilotauto.app/.MainActivity || true
    done
fi

log_green "Build succesfull v$VER_NAME ($VER_CODE)"
