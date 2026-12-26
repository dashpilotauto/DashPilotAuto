from pathlib import Path
import hashlib
import json
import re
from datetime import datetime, timezone

root = Path.cwd()
version_name = "1.0.0"
out_dir = root / f"release_builds/v{version_name}"
out_dir.mkdir(parents=True, exist_ok=True)

version_code = 1
for rel in ["app/build.gradle.kts", "app/build.gradle"]:
    p = root / rel
    if p.is_file():
        m = re.search(r"versionCode\s*=?\s*(\d+)", p.read_text(encoding="utf-8"))
        if m:
            version_code = int(m.group(1))
        break

apk_path = out_dir / f"DashPilotAuto-v{version_name}-release.apk"
sha256_hex = ""
apk_size_bytes = 0
if apk_path.is_file():
    h = hashlib.sha256()
    with apk_path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    sha256_hex = h.hexdigest()
    apk_size_bytes = apk_path.stat().st_size

payload = {
    "appId": "com.dashpilotauto.app",
    "versionCode": version_code,
    "versionName": version_name,
    "releaseDateUtc": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
    "apkUrl": f"https://TU-DOMINIO-O-GITHUB-RELEASES/DashPilotAuto-v{version_name}-release.apk",
    "sha256": sha256_hex,
    "apkSizeBytes": apk_size_bytes,
    "forceUpdate": False,
    "minSupportedVersionCode": 1,
    "title": f"Nueva actualización DashPilotAuto v{version_name}",
    "changelog": [
        "Motores de autoclick PRO: Anti-Pausa, Sniper Add-On, Auditor Shop & Deliver y Radar Worry-Free.",
        "Extractor inteligente real de comercio y dirección con Modo Ráfaga de 250ms.",
        "Nuevos temas Stealth OLED, Liquid Glass Pro y Hyper Racing HUD con animaciones y odómetro.",
        "Inteligencia en ruta: Neto Real, Radar de Propina Oculta y Detector de Apartamentos con portón 1-toque.",
        "Panel Salud del Bot para Samsung, Presets 1-toque, Widgets reales y Respaldo Maestro JSON."
    ]
}

out_file = out_dir / "version.json"
out_file.write_text(json.dumps(payload, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print(f"✅ Archivo generado: {out_file}")
print(out_file.read_text(encoding="utf-8"))
