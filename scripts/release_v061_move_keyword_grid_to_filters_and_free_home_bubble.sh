#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
GDIM="\033[0;32m"
R="\033[0m"

log_green() {
  printf "${G}%s${R}\n" "$1"
}

draw_green_bar() {
  local pct="$1"
  local label="$2"
  local width=30
  [ "$pct" -gt 100 ] && pct=100
  local filled=$(( pct * width / 100 ))
  local empty=$(( width - filled ))
  local done_str=""
  local todo_str=""
  local i=0
  while [ "$i" -lt "$filled" ]; do done_str="${done_str}#"; i=$((i + 1)); done
  i=0
  while [ "$i" -lt "$empty" ]; do todo_str="${todo_str}-"; i=$((i + 1)); done
  printf "\r${G}[%s${GDIM}%s${G}] %3d%% %s${R}" "$done_str" "$todo_str" "$pct" "$label"
}

trap 'printf "${G}Proceso terminado en verde.${R}\n"' EXIT

GRADLE_FILE="app/build.gradle.kts"
[ ! -f "$GRADLE_FILE" ] && GRADLE_FILE="app/build.gradle"

CURRENT_CODE=$(grep -E 'versionCode' "$GRADLE_FILE" | head -n 1 | sed -E 's/[^0-9]*([0-9]+).*/\1/')
CURRENT_CODE=${CURRENT_CODE:-64}
NEXT_CODE=$((CURRENT_CODE + 1))
[ "$NEXT_CODE" -lt 65 ] && NEXT_CODE=65

export TARGET_GRADLE_FILE="$GRADLE_FILE"
export TARGET_VER_NAME="0.6.1"
export TARGET_VER_CODE="$NEXT_CODE"
export TARGET_TAG="v0.6.1"
export TARGET_NOTES="Novedades de DashPilotAuto v0.6.1 (Build ${NEXT_CODE}):
• Mueve la rejilla de filtros con palabras clave y Varios filtros (Coincidencia O) desde Inicio hacia Filtros y AR para unificarlos con los filtros reales sin choques.
• Libera espacio en Inicio para que el boton y controles de la burbuja flotante queden visibles."

log_green "[1/4] Actualizando versionName=${TARGET_VER_NAME}, versionCode=${TARGET_VER_CODE}, version.json y CHANGELOG.md..."
python3 - <<'PYEOF'
import json, os, re
from pathlib import Path

gradle_path = Path(os.environ["TARGET_GRADLE_FILE"])
ver_name = os.environ["TARGET_VER_NAME"]
ver_code = os.environ["TARGET_VER_CODE"]

gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}{ver_code}", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}{ver_name}{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")

changelog_md = Path("CHANGELOG.md")
entry = (
    f"## v{ver_name} (Build {ver_code}) — Filtros Unificados en Filtros y AR y Burbuja Visible en Inicio\n"
    "- **Reubicación de Filtros con Palabras Clave:** Traslada la rejilla y Varios filtros (Coincidencia O) a Filtros y AR para operar con los parámetros reales sin chocar.\n"
    "- **Burbuja Visible en Inicio:** Libera la pantalla de Inicio para mantener visibles el botón y controles de la burbuja.\n\n"
)
if changelog_md.exists():
    existing = changelog_md.read_text(encoding="utf-8")
    if f"## v{ver_name} (Build {ver_code})" not in existing:
        changelog_md.write_text(entry + existing, encoding="utf-8")
else:
    changelog_md.write_text("# ChangeLog Histórico de DashPilotAuto\n\n" + entry, encoding="utf-8")

data = {
    "packageName": "com.dashpilotauto.app",
    "versionCode": int(ver_code),
    "versionName": ver_name,
    "downloadUrl": f"https://github.com/dashpilotauto/DashPilotAuto/releases/download/v{ver_name}/app-debug.apk",
    "releaseNotes": os.environ["TARGET_NOTES"]
}
with open("version.json", "w", encoding="utf-8") as f:
    json.dump(data, f, indent=2, ensure_ascii=False)
PYEOF

log_green "[2/4] Actualizando BatchHunterHomeLayoutAndTour.kt para dejar estado, permisos, tour y burbuja en Inicio y mover la rejilla de filtros a Filtros y AR..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/BatchHunterHomeLayoutAndTour.kt
package com.dashpilotauto.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dashpilotauto.app.engine.BatchHunterStyleDoorDashEngine
import com.dashpilotauto.app.engine.OfferEvaluationEngine
import com.dashpilotauto.app.theme.DesignSystemThemeEngine
import java.util.Locale

private data class TourStepSpec(
    val title: String,
    val description: String,
    val keywordTag: String
)

@Composable
fun BatchHunterHomeStructureSection(
    isRunning: Boolean,
    onToggleRunning: () -> Unit,
    onOpenPermissionsTab: () -> Unit = {}
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterStyleDoorDashEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val audit = remember(context) { auditDashPilotSystemPermissions(context) }

    var showTour by remember { mutableStateOf(false) }
    var tourStepIndex by remember { mutableIntStateOf(0) }

    val tourSteps = remember {
        listOf(
            TourStepSpec(
                title = "Iniciar y detener",
                description = "Tu interruptor principal. Una vez configurado tu filtro en Filtros y AR, pulsa Iniciar para monitorizar ofertas de DoorDash y mostrar la burbuja.",
                keywordTag = "ESTADO • INICIAR / DETENER"
            ),
            TourStepSpec(
                title = "Permisos",
                description = "DashPilotAuto necesita Accesibilidad (para leer las ofertas en pantalla) y Superposición (para la burbuja flotante).",
                keywordTag = "PERMISOS • ACCESIBILIDAD & BURBUJA"
            ),
            TourStepSpec(
                title = "Filtros y AR unificados",
                description = "Configura Pago mínimo, Distancia máx., $/milla, $/hora, paradas y zona en Filtros y AR sin duplicar reglas ni chocar con otros filtros.",
                keywordTag = "FILTROS Y AR • SIN CHOQUES"
            )
        )
    }

    val statusCardBg = if (isRunning) Color(0xFFDCEEE2) else Color(0xFFF3F4F6)
    val statusBorderColor = if (isRunning) Color(0xFF1B7F3A) else Color(0xFFD1D5DB)
    val greenAction = Color(0xFF1B7F3A)

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = statusCardBg,
        border = BorderStroke(1.2.dp, statusBorderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isRunning) greenAction.copy(alpha = 0.18f) else Color(0xFFE5E7EB),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isRunning) Icons.Default.PlayArrow else Icons.Default.Stop,
                                contentDescription = null,
                                tint = if (isRunning) greenAction else Color(0xFF4B5563)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isRunning) "DashPilotAuto activo" else "Servicio detenido",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                            color = Color(0xFF111827),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isRunning) "Burbuja y reglas listas para DoorDash" else "Pulsa Iniciar para empezar a monitorizar",
                            fontSize = 12.sp,
                            color = Color(0xFF374151),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Button(
                    onClick = onToggleRunning,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) Color(0xFFD93025) else greenAction,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isRunning) "Detener" else "Iniciar",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PermissionPillBadge(
                    label = "Accesibilidad",
                    active = audit.accessibilityEnabled,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                )
                PermissionPillBadge(
                    label = "Superposición",
                    active = audit.overlayEnabled,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                            )
                        } else {
                            onOpenPermissionsTab()
                        }
                    }
                )
            }

            OutlinedButton(
                onClick = {
                    tourStepIndex = 0
                    showTour = true
                },
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, greenAction.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Ver recorrido guiado",
                    color = greenAction,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    if (showTour) {
        val step = tourSteps[tourStepIndex.coerceIn(0, tourSteps.lastIndex)]
        Dialog(onDismissRequest = { showTour = false }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = step.keywordTag,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = greenAction
                    )
                    Text(
                        text = step.title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                    Text(
                        text = step.description,
                        fontSize = 13.sp,
                        color = Color(0xFF374151)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        tourSteps.indices.forEach { idx ->
                            val active = idx == tourStepIndex
                            Box(
                                modifier = Modifier
                                    .height(6.dp)
                                    .weight(if (active) 2f else 1f)
                                    .background(
                                        color = if (active) greenAction else Color(0xFFD1D5DB),
                                        shape = RoundedCornerShape(50)
                                    )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { showTour = false }) {
                            Text("Omitir recorrido", color = Color(0xFF4B5563), fontSize = 12.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (tourStepIndex > 0) {
                                TextButton(onClick = { tourStepIndex -= 1 }) {
                                    Text("Atrás", color = Color(0xFF111827), fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Button(
                                onClick = {
                                    if (tourStepIndex < tourSteps.lastIndex) {
                                        tourStepIndex += 1
                                    } else {
                                        showTour = false
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = greenAction)
                            ) {
                                Text(
                                    text = if (tourStepIndex < tourSteps.lastIndex) "Siguiente" else "Hecho",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// Rejilla combinada y sincronizada exclusivamente dentro de Filtros y AR para evitar choques
@Composable
fun UnifiedFiltersAndArKeywordGridSection() {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        BatchHunterStyleDoorDashEngine.init(context)
        OfferEvaluationEngine.init(context)
        DesignSystemThemeEngine.init(context)
    }

    val tokens = DesignSystemThemeEngine.rememberTokens()
    val bhCfg by BatchHunterStyleDoorDashEngine.config.collectAsState()
    val rules by OfferEvaluationEngine.rules.collectAsState()

    val effectivePay = bhCfg.minPayDollars
    val effectiveMaxMiles = if (rules.maxMiles > 0.0) rules.maxMiles else bhCfg.maxDistanceMiles
    val effectiveMinDpm = rules.minDollarsPerMile
    val effectiveMinDph = rules.minDollarsPerHour
    val effectiveMaxMins = rules.maxTotalMinutes

    Surface(
        shape = tokens.cardShape,
        color = tokens.cardBackground,
        border = tokens.cardBorder,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Varios filtros",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = tokens.titleColor
                    )
                    Text(
                        text = if (bhCfg.multiFilterMatchOr) "Coincidencia O entre los filtros activos" else "Coincidencia Y (sincronizado con Filtros y AR)",
                        fontSize = 12.sp,
                        color = tokens.bodyColor
                    )
                }
                Switch(
                    checked = bhCfg.multiFilterMatchOr,
                    onCheckedChange = { BatchHunterStyleDoorDashEngine.update(context, multiFilterMatchOr = it) }
                )
            }

            Text(
                text = "PARÁMETROS UNIFICADOS • FILTROS Y AR",
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.bodyColor
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "PAGO MÍNIMO",
                    valueText = String.format(Locale.US, "$%.2f+", effectivePay),
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "DISTANCIA MÁX.",
                    valueText = String.format(Locale.US, "%.1f mi", effectiveMaxMiles),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "MÍN. $/MILLA",
                    valueText = String.format(Locale.US, "$%.2f/mi", effectiveMinDpm),
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "MÍN. $/HORA",
                    valueText = String.format(Locale.US, "$%.0f/h", effectiveMinDph),
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                KeywordFilterCard(
                    keyword = "MÁX. PARADAS",
                    valueText = "${bhCfg.maxStopsOrCustomers} entregas",
                    modifier = Modifier.weight(1f)
                )
                KeywordFilterCard(
                    keyword = "TIEMPO MÁX.",
                    valueText = "${effectiveMaxMins} min",
                    modifier = Modifier.weight(1f)
                )
            }

            KeywordFilterCard(
                keyword = "ZONA / DIRECCIÓN TIENDA",
                valueText = bhCfg.zoneFilterText,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PermissionPillBadge(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val fg = if (active) Color(0xFF1B7F3A) else Color(0xFFD93025)
    val bg = if (active) Color(0xFFE8F5E9) else Color(0xFFFDECEC)
    Surface(
        shape = RoundedCornerShape(50),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (active) Icons.Default.CheckCircle else Icons.Default.Error,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                color = fg,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun KeywordFilterCard(
    keyword: String,
    valueText: String,
    modifier: Modifier = Modifier
) {
    val tokens = DesignSystemThemeEngine.rememberTokens()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = tokens.screenBackground.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, tokens.bodyColor.copy(alpha = 0.22f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = keyword,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = tokens.titleColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valueText,
                fontSize = 12.sp,
                color = tokens.bodyColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
KTEOF

log_green "[3/4] Conectando UnifiedFiltersAndArKeywordGridSection en FiltrosYArTab dentro de DashPilotScreen.kt..."
python3 - <<'PYEOF'
from pathlib import Path

screen = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen.exists():
    stxt = screen.read_text(encoding="utf-8")
    if "UnifiedFiltersAndArKeywordGridSection()" not in stxt and "fun FiltrosYArTab(" in stxt:
        idx = stxt.find("fun FiltrosYArTab(")
        b_open = stxt.find("{", idx)
        if b_open != -1:
            stxt = stxt[:b_open + 1] + "\n    UnifiedFiltersAndArKeywordGridSection()\n" + stxt[b_open + 1:]
    screen.write_text(stxt, encoding="utf-8")
    print("UnifiedFiltersAndArKeywordGridSection conectado en FiltrosYArTab.")
PYEOF

log_green "[4/4] Compilando APK de ${TARGET_TAG} (Build ${TARGET_VER_CODE}) en verde, subiendo a GitHub y verificando SHA-256..."
LOG_FILE="/tmp/dashpilot_v061_build.log"
rm -f "$LOG_FILE"
./gradlew :app:assembleDebug --console=plain >"$LOG_FILE" 2>&1 &
GPID=$!

pct=5
draw_green_bar "$pct" "Compilando ${TARGET_TAG}..."
while kill -0 "$GPID" 2>/dev/null; do
  if [ -f "$LOG_FILE" ]; then
    tasks=$(grep -c "^> Task " "$LOG_FILE" 2>/dev/null || true)
    tasks=${tasks:-0}
    last=$(grep "^> Task " "$LOG_FILE" 2>/dev/null | tail -n 1 | sed 's/^> Task //' || true)
    if [ "$tasks" -gt 0 ]; then
      pct=$(( 10 + (tasks * 85) / 45 ))
      [ "$pct" -gt 95 ] && pct=95
    fi
    draw_green_bar "$pct" "${last:-Compilando...}"
  fi
  sleep 0.25
done

wait "$GPID" || true
if grep -q "BUILD SUCCESSFUL" "$LOG_FILE"; then
  draw_green_bar 100 "BUILD SUCCESSFUL"
  printf "\n"
else
  draw_green_bar "$pct" "BUILD FAILED"
  printf "\n"
  grep -E "^e: |FAILURE:|> Task .* FAILED" "$LOG_FILE" | head -n 30 | awk -v g="$G" -v r="$R" '{print g $0 r}'
  exit 1
fi

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -s "$APK_PATH" ]; then
  log_green "ERROR: No se encontró app-debug.apk."
  exit 1
fi

git add -A
git commit -m "Release ${TARGET_TAG} (Build ${TARGET_VER_CODE}): move keyword filter grid and multi-filter OR toggle to Filtros y AR and free bubble area in Inicio" || true
git push origin main

if gh release view "$TARGET_TAG" >/dev/null 2>&1; then
  gh release upload "$TARGET_TAG" "$APK_PATH" --clobber
  gh release edit "$TARGET_TAG" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
else
  gh release create "$TARGET_TAG" "$APK_PATH" \
    --title "DashPilotAuto ${TARGET_TAG} (Build ${TARGET_VER_CODE})" \
    --notes "${TARGET_NOTES}"
fi

sleep 3
JSON_URL="https://raw.githubusercontent.com/dashpilotauto/DashPilotAuto/main/version.json"
APK_URL="https://github.com/dashpilotauto/DashPilotAuto/releases/download/${TARGET_TAG}/app-debug.apk"
TMP_APK="/tmp/verify_${TARGET_TAG}_app-debug.apk"
rm -f "$TMP_APK"

JSON_CODE=$(curl -s -L -o "/tmp/verify_${TARGET_TAG}_version.json" -w "%{http_code}" "${JSON_URL}?bust=$(date +%s)")
APK_CODE=$(curl -s -L -o "$TMP_APK" -w "%{http_code}" "$APK_URL")

if command -v sha256sum >/dev/null 2>&1; then
  LOCAL_HASH=$(sha256sum "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(sha256sum "$TMP_APK" | awk '{print $1}')
else
  LOCAL_HASH=$(shasum -a 256 "$APK_PATH" | awk '{print $1}')
  REMOTE_HASH=$(shasum -a 256 "$TMP_APK" | awk '{print $1}')
fi

log_green "HTTP version.json -> ${JSON_CODE} | HTTP APK -> ${APK_CODE}"
log_green "SHA-256 local:  ${LOCAL_HASH}"
log_green "SHA-256 GitHub: ${REMOTE_HASH}"

if [ "$JSON_CODE" = "200" ] && [ "$APK_CODE" = "200" ] && [ "$LOCAL_HASH" = "$REMOTE_HASH" ]; then
  log_green "EXITO TOTAL: ${TARGET_TAG} (Build ${TARGET_VER_CODE}) compilada, subida y verificada en GitHub."
else
  log_green "REVISAR: Verifica estado de red, permisos de gh o código HTTP."
  exit 1
fi
