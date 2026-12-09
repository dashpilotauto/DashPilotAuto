#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Restaurando FloatingOfferBubbleService.kt y aplicando v3.23.31..."
git checkout -- app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt

python3 - <<'PYEOF'
from pathlib import Path

bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
btxt = bubble_path.read_text(encoding="utf-8")

# 1. Selector de variante de píldora (0..3)
old_bubble_vars = """    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto"""

new_bubble_vars = """    var pillVariantIndex by remember { mutableIntStateOf(0) } // 0 = Círculo $/mi/min, 1 = Cápsula Copiar, 2 = Doble Chip Scan, 3 = Orbe Precio
    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto"""

assert old_bubble_vars in btxt, "No se encontró old_bubble_vars"
btxt = btxt.replace(old_bubble_vars, new_bubble_vars, 1)

# 2. Subtexto condicional según variante de píldora (variante 3 muestra solo precio)
old_circle_sub = """                    if (circleSubText.isNotBlank()) {"""
new_circle_sub = """                    if (pillVariantIndex != 3 && circleSubText.isNotBlank()) {"""
assert old_circle_sub in btxt, "No se encontró old_circle_sub"
btxt = btxt.replace(old_circle_sub, new_circle_sub, 1)

# 3. Chip rápido en la píldora minimizada para variantes 1 (Copiar *) y 2 (Scan *)
old_box_close = """            Text(
                text = "*",
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 1.dp)
                    .clickable { onToggleAutoClick(!autoClickOn) }
            )
        }"""

new_box_close = """            Text(
                text = "*",
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.Black,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp, top = 1.dp)
                    .clickable { onToggleAutoClick(!autoClickOn) }
            )
            if (pillVariantIndex == 1 || pillVariantIndex == 2) {
                Surface(
                    color = if (pillVariantIndex == 1) Color(0xFF2563EB) else Color(0xFF0284C7),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clickable {
                            if (pillVariantIndex == 1) {
                                val quickCopy = "$circlePriceText | ${circleSubText.ifBlank { "sin datos" }}"
                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                cm?.setPrimaryClip(android.content.ClipData.newPlainText("DashPilotOrden", quickCopy))
                                android.widget.Toast.makeText(context, "Copiado *", android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                AppPrefs.requestImmediateScan()
                                android.widget.Toast.makeText(context, "Escaneando orden *", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                ) {
                    Text(
                        text = if (pillVariantIndex == 1) "Copiar *" else "Scan *",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 8.sp,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }"""

assert old_box_close in btxt, "No se encontró old_box_close"
btxt = btxt.replace(old_box_close, new_box_close, 1)

# 4. Bloques de lectura de orden, comandos de autoclick/manejo y post-aceptación antes del chip "Modelo"
old_modelo_chip = """                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable {
                                val entries = BubbleDesign.entries
                                val nextIdx = (design.ordinal + 1).mod(entries.size)
                                AppPrefs.bubbleThemeIndex = nextIdx
                            }
                        ) {"""

panel_sections = """                    val liveAddr = AppPrefs.bubbleState.value.address.trim()
                    val orderSummaryFull = buildString {
                        append(offerHeadline.ifBlank { "Oferta" })
                        if (dpmText.isNotBlank()) append(" • $dpmText")
                        if (showMpm && mpmText.isNotBlank()) append(" • $mpmText")
                        append(" | Tienda: $storeText | Cliente: $customerText | Tiempo: $minutesText")
                        if (liveAddr.isNotBlank()) append(" | Dir: $liveAddr")
                    }

                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Tienda: $storeText • $minutesText",
                                color = Color(0xFFE2E8F0),
                                fontWeight = FontWeight.Bold,
                                fontSize = (10f * uiScale).sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = "Cliente: $customerText${if (showMpm && mpmText.isNotBlank()) " • $mpmText" else ""}",
                                color = Color(0xFF94A3B8),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (9.5f * uiScale).sp,
                                maxLines = 1,
                                softWrap = false
                            )
                            if (layoutModeIndex == 0 && liveAddr.isNotBlank()) {
                                Text(
                                    text = "Entrega: $liveAddr",
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = (9.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            color = if (autoClickOn) Color(0xFF16A34A) else Color(0xFFDC2626),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleAutoClick(!autoClickOn) }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = if (autoClickOn) "Auto ON" else "Auto PAUSA",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = (9.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                        Surface(
                            color = Color(0xFF0284C7),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    AppPrefs.requestImmediateScan()
                                    android.widget.Toast.makeText(context, "Escaneo forzado *", android.widget.Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Scan Ya",
                                    color = Color.White,
                                    fontWeight = FontWeight.Black,
                                    fontSize = (9.5f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("DashPilotOrdenCompleta", orderSummaryFull))
                                    android.widget.Toast.makeText(context, "Orden copiada *", android.widget.Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Copiar Orden",
                                    color = Color(0xFF38BDF8),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    val navTarget = if (liveAddr.isNotBlank()) liveAddr else storeText
                                    try {
                                        val uri = android.net.Uri.parse("google.navigation:q=${android.net.Uri.encode(navTarget)}")
                                        val mapIntent = android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(mapIntent)
                                    } catch (_: Exception) {
                                        android.widget.Toast.makeText(context, "Ruta: $navTarget", android.widget.Toast.LENGTH_SHORT).show()
                                    }
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Ruta Maps",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    AppPrefs.saveCurrentBubbleSnapshot(context)
                                    android.widget.Toast.makeText(context, "Lectura guardada *", android.widget.Toast.LENGTH_SHORT).show()
                                }
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(vertical = 5.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "Guardar",
                                    color = Color(0xFFFBBF24),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 10.sp)
                            }
                        }
                    }

"""

assert old_modelo_chip in btxt, "No se encontró old_modelo_chip"
btxt = btxt.replace(old_modelo_chip, panel_sections + old_modelo_chip, 1)

# 5. Chip de selector de píldora #1..#4 en el panel desplegado
old_size_chip = """                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { sizePresetIndex = (sizePresetIndex + 1).mod(3) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Tamaño",
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }"""

new_size_chip = old_size_chip + """
                        Surface(
                            color = Color(0xFF1E293B),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.clickable { pillVariantIndex = (pillVariantIndex + 1).mod(4) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Píldora #${pillVariantIndex + 1}",
                                    color = Color(0xFFF472B6),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (9f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(
                                    text = "*",
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.Black,
                                    fontSize = (11f * uiScale).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }"""

assert old_size_chip in btxt, "No se encontró old_size_chip"
btxt = btxt.replace(old_size_chip, new_size_chip, 1)

bubble_path.write_text(btxt, encoding="utf-8")
print("OK: v3.23.31 aplicada con funciones de píldora, autoclick, lectura de orden, post-aceptación y panel desplegable.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32331_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.31 (32331)..."
bash scripts/build_and_publish_release.sh "3.23.31" "32331" "Funciones ampliadas de píldora minimizada, comandos de autoclick/manejo, lectura de orden, acciones post-aceptación y organización desplegable (*) en v3.23.31."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.31 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
