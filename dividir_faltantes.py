from pathlib import Path

root = Path.cwd()

def write_bundle(output_name, paths):
    entries = []
    total_lines = 0
    for p in sorted(paths):
        if not p.is_file():
            continue
        rel = p.relative_to(root).as_posix()
        content = p.read_text(encoding="utf-8", errors="replace")
        lines = content.count("\n") + (1 if content and not content.endswith("\n") else 0)
        total_lines += lines
        entries.append((rel, lines, content))

    with open(output_name, "w", encoding="utf-8") as out:
        out.write(f"PAQUETE: {output_name} | ARCHIVOS: {len(entries)} | LÍNEAS: {total_lines}\n")
        out.write("================================================================\n")
        for rel, lines, content in entries:
            out.write(f"===== INICIO: {rel} ({lines} líneas) =====\n")
            out.write(content)
            if content and not content.endswith("\n"):
                out.write("\n")
            out.write(f"===== FIN: {rel} =====\n\n")
    print(f"✅ {output_name}: {len(entries)} archivos, {total_lines} líneas")

base = root / "app/src/main/java/com/dashpilotauto/app"

# Parte 2: resto de engine (desde L en adelante) + licensing + overlay + service
part2 = [
    p for p in (base / "engine").glob("*.kt") if p.name >= "LabDeliveryRecognition.kt"
] + list((base / "licensing").glob("*.kt")) \
  + list((base / "overlay").glob("*.kt")) \
  + list((base / "service").glob("*.kt"))

# Parte 3: theme + ui (incluyendo subcarpetas)
part3 = list((base / "theme").rglob("*.kt")) + list((base / "ui").rglob("*.kt"))

# Parte 4: update + util + voice + widget + res
part4 = list((base / "update").rglob("*.kt")) \
      + list((base / "util").rglob("*.kt")) \
      + list((base / "voice").rglob("*.kt")) \
      + list((base / "widget").rglob("*.kt")) \
      + list((root / "app/src/main/res").rglob("*.xml"))

write_bundle("parte2_engine_y_servicios.txt", part2)
write_bundle("parte3_ui.txt", part3)
write_bundle("parte4_voice_widget_res.txt", part4)
