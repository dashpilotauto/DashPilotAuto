#!/usr/bin/env bash
# Respaldar, publicar y activar la versión que ya está escrita en app/build.gradle.kts.
#
#   bash scripts/publicar_version.sh estado      Solo mira; no cambia nada.
#   bash scripts/publicar_version.sh respaldar   Pruebas + APK + commit + copia local y en GitHub.
#   bash scripts/publicar_version.sh instalar    Instala ese mismo APK en tu teléfono (conserva los datos).
#   bash scripts/publicar_version.sh publicar    Lo sube a GitHub como versión preliminar. Nadie se actualiza aún.
#   bash scripts/publicar_version.sh activar     La marca como última: TODOS los usuarios la reciben.
#   bash scripts/publicar_version.sh todo        Todos los pasos, en orden, preguntando antes de cada uno.
#
# No sube el número de versión, no fuerza ramas ni etiquetas y nunca desinstala la app.
set -euo pipefail
cd "$(dirname "$0")/.."

REPO="dashpilotauto/DashPilotAuto"
PKG="com.dashpilotauto.app"
# Certificado de las versiones ya instaladas. Con otra firma, nadie podría actualizar.
CERT="11d6e4a838692ca42f8f6c996ae185a9b9c64354f499e63e4683eb569c0ba9fa"
CAMBIOS="${CAMBIOS:-Lectura de ofertas, aceptar y rechazar, rutas, mensajes automáticos, botones de la burbuja y temas corregidos}"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}"
STUDIO_JAVA="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
if [ -z "${JAVA_HOME:-}" ] && [ -d "$STUDIO_JAVA" ]; then export JAVA_HOME="$STUDIO_JAVA"; fi

NAME=$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([0-9]+\.[0-9]+\.[0-9]+)".*/\1/p' app/build.gradle.kts | head -n 1)
CODE=$(sed -nE 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*([0-9]+).*/\1/p' app/build.gradle.kts | head -n 1)
TAG="v$NAME"
BRANCH="release/$TAG"
OUT="release_builds/$TAG"
APK="$OUT/DashPilotAuto-$TAG.apk"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

paso()  { printf '\n\033[1m== %s ==\033[0m\n' "$1"; }
error() { printf '\nERROR: %s\n' "$1" >&2; exit 1; }
confirmar() {
  printf '\n%s\nEscribe %s para continuar: ' "$1" "$2"
  local r=""; read -r r || true
  [ "$(printf '%s' "$r" | tr '[:lower:]' '[:upper:]')" = "$2" ] || { echo "Cancelado. Este paso no se hizo."; exit 1; }
}
sha()    { shasum -a 256 "$1" | cut -d ' ' -f 1; }
campo()  { python3 -c 'import json,sys; print(json.load(open(sys.argv[1]))[sys.argv[2]])' "$1" "$2"; }
remoto() { git ls-remote origin "$1" | cut -f 1; }

comprobar_base() {
  [ -n "$NAME" ] && [ -n "$CODE" ] || error "No pude leer la versión en app/build.gradle.kts."
  for c in git gh python3 shasum curl; do command -v "$c" >/dev/null || error "Falta el programa: $c"; done
  case "$(git config remote.origin.url)" in *"$REPO"*) ;; *) error "Esta carpeta no apunta a $REPO." ;; esac
  [ "$(git symbolic-ref --short HEAD)" = "$BRANCH" ] || error "Debes estar en la rama $BRANCH."
  gh auth status >/dev/null 2>&1 || error "Inicia sesión en GitHub con: gh auth login"
}

verificar_apk() {
  local signer aapt info
  signer=$(find "$SDK/build-tools/" -type f -name apksigner | sort | tail -n 1)
  aapt=$(find "$SDK/build-tools/" -type f -name aapt2 | sort | tail -n 1)
  [ -n "$signer" ] && [ -n "$aapt" ] || error "Faltan las herramientas de Android en $SDK."
  "$aapt" dump badging "$1" >"$TMP/apk.txt" 2>/dev/null || error "El APK está dañado."
  info=$(sed -n 1p "$TMP/apk.txt")
  case "$info" in
    *"name='$PKG' versionCode='$CODE' versionName='$NAME'"*) ;;
    *) error "El APK no es $PKG $NAME ($CODE)." ;;
  esac
  "$signer" verify --print-certs "$1" >"$TMP/firma.txt" 2>/dev/null || error "La firma del APK no es válida."
  grep -q "certificate SHA-256 digest: $CERT" "$TMP/firma.txt" ||
    error "El APK no lleva tu firma oficial. No lo publiques: nadie podría actualizar."
}

# El APK guardado debe ser exactamente el que describe el commit respaldado.
comprobar_respaldo() {
  [ -f "$APK" ] || error "Falta $APK. Ejecuta primero: respaldar"
  git show HEAD:version.json > "$TMP/head.json"
  [ "$(campo "$TMP/head.json" versionName)" = "$NAME" ] || error "Esta versión no está respaldada. Ejecuta primero: respaldar"
  [ "$(campo "$TMP/head.json" sha256)" = "$(sha "$APK")" ] || error "El APK no coincide con el commit. Ejecuta otra vez: respaldar"
  [ -z "$(git status --porcelain --untracked-files=all -- app scripts stripe_backend version.json)" ] ||
    error "Hay cambios sin respaldar. Ejecuta otra vez: respaldar"
  [ "$(remoto "refs/heads/$BRANCH")" = "$(git rev-parse HEAD)" ] || error "GitHub no tiene este commit. Ejecuta otra vez: respaldar"
  verificar_apk "$APK"
}

estado() {
  paso "Estado de $TAG ($CODE)"
  echo "Carpeta:             $PWD"
  echo "Cambios sin commit:  $(git status --porcelain --untracked-files=all | wc -l | tr -d ' ')"
  if [ -f "$APK" ]; then echo "APK preparado:       sí"; else echo "APK preparado:       no"; fi
  if [ -n "$(remoto "refs/heads/backup/$TAG")" ]; then echo "Respaldo en GitHub:  sí"; else echo "Respaldo en GitHub:  no"; fi
  echo "Publicada:           $(gh release view "$TAG" -R "$REPO" --json isPrerelease --jq 'if .isPrerelease then "sí, preliminar" else "sí" end' 2>/dev/null || echo no)"
  echo "Activa para todos:   $(gh release view -R "$REPO" --json tagName --jq .tagName)"
}

respaldar() {
  paso "1. Respaldar $TAG ($CODE)"
  [ -z "$(remoto "refs/tags/$TAG")" ] || error "$TAG ya está publicada. Para más cambios sube antes el número de versión."
  [ -f keystore.properties ] || error "Falta keystore.properties; sin él no se puede firmar."
  git status --short
  confirmar "Haré las pruebas, el APK firmado, un commit y una copia en GitHub." RESPALDAR

  if command -v node >/dev/null; then
    for t in stripe_backend/tests/*_test.mjs; do node "$t" >"$TMP/node.log" 2>&1 || { tail -n 20 "$TMP/node.log"; error "Falló la prueba $t"; }; done
    echo "Pruebas del servidor: bien"
  else
    echo "AVISO: sin Node.js no se ejecutan las pruebas del servidor."
  fi
  # En dos tandas: compilar debug y release a la vez agota la memoria de Gradle.
  ./gradlew :app:testDebugUnitTest --console=plain
  ./gradlew :app:assembleRelease --console=plain
  verificar_apk app/build/outputs/apk/release/app-release.apk
  mkdir -p "$OUT"
  cp app/build/outputs/apk/release/app-release.apk "$APK"

  python3 - "$NAME" "$CODE" "$(sha "$APK")" "$CAMBIOS" "$REPO" "$OUT" <<'PY'
import json, sys
from datetime import datetime, timezone
from pathlib import Path
name, code, sha, cambios, repo, out = sys.argv[1:]
tag, url = f"v{name}", f"https://github.com/{repo}"
p = Path("version.json"); d = json.loads(p.read_text())
d.update(versionName=name, versionCode=int(code), tag=tag, repo=url, sha256=sha,
         releasedAt=datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
         apkUrl=f"{url}/releases/download/{tag}/DashPilotAuto-{tag}.apk", changelog=f"{tag}: {cambios}")
for t in (p, Path("release_out/version.json"), Path(out) / "version.json"):
    t.parent.mkdir(parents=True, exist_ok=True)
    t.write_text(json.dumps(d, ensure_ascii=False, indent=2) + "\n")
PY

  git add -- app/src app/build.gradle.kts scripts stripe_backend version.json
  git add -u -- release_out/version.json
  if git diff --cached --name-only --diff-filter=AM | grep -iE '(^|/)(\.env(\..*)?|keystore\.properties|local\.properties|[^/]*\.(jks|keystore|p12|pem|sql)|secrets?[^/]*\.json)$'; then
    git reset -q
    error "Hay archivos privados o SQL en la lista de arriba. No se hizo el commit."
  fi
  if ! git diff --cached --quiet; then git commit -q -m "release: $TAG ($CODE) - $CAMBIOS"; fi
  echo "Commit: $(git log -1 --format='%h %s')"

  # Copia local completa: se restaura con  git clone <archivo>.bundle
  git bundle create "$OUT/DashPilotAuto-$TAG.bundle" HEAD "$BRANCH" 2>/dev/null
  git bundle verify "$OUT/DashPilotAuto-$TAG.bundle" >/dev/null 2>&1 || error "La copia local quedó dañada."
  git push origin "HEAD:refs/heads/$BRANCH" "HEAD:refs/heads/backup/$TAG"
  echo "Respaldado en GitHub (backup/$TAG) y en $PWD/$OUT"
}

instalar() {
  paso "2. Instalar en tu teléfono"
  comprobar_respaldo
  local adb="$SDK/platform-tools/adb" serie
  serie=$("$adb" devices | awk 'NR>1 && $2=="device" && $1 !~ /^emulator-/ {print $1}')
  [ -n "$serie" ] || error "No hay ningún teléfono conectado con depuración USB."
  [ "$(printf '%s\n' "$serie" | wc -l | tr -d ' ')" = 1 ] || error "Hay varios teléfonos conectados. Deja solo uno."
  confirmar "Actualizaré $PKG en $("$adb" -s "$serie" shell getprop ro.product.model | tr -d '\r') sin borrar datos." INSTALAR
  "$adb" -s "$serie" install -r "$APK" || error "No se instaló. No desinstales la app: perderías tus datos."
  "$adb" -s "$serie" shell dumpsys package "$PKG" | tr -d '\r' >"$TMP/telefono.txt"
  grep "versionName=$NAME" "$TMP/telefono.txt" || error "El teléfono no muestra la versión $NAME."
  echo "Instalada. Apaga y enciende DashPilotAuto en Ajustes > Accesibilidad y pruébala antes de activar."
}

publicar() {
  paso "3. Publicar $TAG como preliminar"
  comprobar_respaldo
  if gh release view "$TAG" -R "$REPO" >/dev/null 2>&1; then
    echo "$TAG ya estaba en GitHub; solo compruebo los archivos."
  else
    confirmar "Subiré $TAG a GitHub. Se podrá descargar, pero la app no la ofrecerá todavía." PUBLICAR
    if ! git rev-parse -q --verify "refs/tags/$TAG" >/dev/null; then git tag -a "$TAG" -m "Release $TAG"; fi
    [ "$(git rev-parse "$TAG^{commit}")" = "$(git rev-parse HEAD)" ] || error "La etiqueta $TAG apunta a otro commit."
    git push origin "refs/tags/$TAG"
    gh release create "$TAG" "$APK" "$OUT/version.json" -R "$REPO" --verify-tag --prerelease \
      --title "DashPilotAuto $TAG" --notes "$TAG ($CODE): $CAMBIOS"
  fi
  verificar_publicada
  echo "Publicada como preliminar: https://github.com/$REPO/releases/tag/$TAG"
}

verificar_publicada() {
  rm -rf "$TMP/remoto"; mkdir "$TMP/remoto"
  gh release download "$TAG" -R "$REPO" -p "DashPilotAuto-$TAG.apk" -p version.json --dir "$TMP/remoto"
  [ "$(sha "$TMP/remoto/DashPilotAuto-$TAG.apk")" = "$(sha "$APK")" ] || error "El APK de GitHub no coincide con el tuyo."
  [ "$(campo "$TMP/remoto/version.json" sha256)" = "$(sha "$APK")" ] || error "El version.json de GitHub no corresponde al APK."
  [ "$(campo "$TMP/remoto/version.json" versionCode)" = "$CODE" ] || error "El version.json de GitHub tiene otra versión."
  echo "Archivos de GitHub comprobados."
}

activar() {
  paso "4. Activar $TAG para todos"
  comprobar_respaldo
  gh release view "$TAG" -R "$REPO" >/dev/null 2>&1 || error "$TAG no está publicada. Ejecuta primero: publicar"
  verificar_publicada
  local antes i
  antes=$(gh release view -R "$REPO" --json tagName --jq .tagName)
  if [ "$antes" != "$TAG" ]; then
    gh release download "$antes" -R "$REPO" -p version.json --dir "$TMP/antes"
    [ "$CODE" -gt "$(campo "$TMP/antes/version.json" versionCode)" ] || error "$antes es igual o más nueva que $TAG."
    confirmar "ATENCIÓN: todos los usuarios pasarán de $antes a $TAG.
Quien se actualice no podrá volver atrás. ¿La probaste en tu teléfono?" ACTIVAR
    gh release edit "$TAG" -R "$REPO" --prerelease=false --latest
  fi
  for i in 1 2 3 4 5 6; do
    if curl -fsSL "https://github.com/$REPO/releases/latest/download/version.json" -o "$TMP/activa.json" &&
       [ "$(campo "$TMP/activa.json" versionCode)" = "$CODE" ]; then
      git push origin "HEAD:refs/heads/backup/ultimo-estable" || echo "AVISO: $TAG está activa, pero no pude actualizar backup/ultimo-estable."
      echo "ACTIVA: la app ya ofrece $TAG ($CODE) a todos."
      return
    fi
    sleep 5
  done
  error "GitHub aún no entrega $TAG. Espera unos minutos y ejecuta otra vez: activar"
}

case "${1:-}" in
  estado|respaldar|instalar|publicar|activar) comprobar_base; "$1" ;;
  todo) comprobar_base; respaldar; instalar; publicar; activar ;;
  *) sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//'; exit 1 ;;
esac
