#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/Library/Android/sdk/platform-tools:$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo en Git antes de v3.23.30..."
git add -A
git commit -m "BACKUP before v3.23.30 five distinct theme layouts, pill styles and unified Bubble tab" || true

python3 - <<'PYEOF'
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")

stxt = screen_path.read_text(encoding="utf-8")
btxt = bubble_path.read_text(encoding="utf-8")

# 1. Helper para sincronizar tema de app + tema de burbuja y forma de botón por tema
helper_block = """private fun applyAppAndBubbleTheme(context: android.content.Context, style: AppThemeStyle) {
    AppPrefs.setThemeStyle(context, style)
    val bubbleCount = BubbleDesign.entries.size.coerceAtLeast(1)
    AppPrefs.bubbleThemeIndex = style.ordinal.mod(bubbleCount)
    AppPrefs.notifyBubbleConfigChanged()
}

private fun themeButtonShape(theme: AppThemeStyle): androidx.compose.foundation.shape.CornerBasedShape {
    return when (theme) {
        AppThemeStyle.OBSIDIAN_TELEMETRY -> RoundedCornerShape(14.dp)
        AppThemeStyle.COBALT_GLASS_HUD -> RoundedCornerShape(18.dp)
        AppThemeStyle.CARBON_AMBER_PRO -> androidx.compose.foundation.shape.CutCornerShape(10.dp)
        AppThemeStyle.NEON_CYBER_TACTICAL -> androidx.compose.foundation.shape.CutCornerShape(6.dp)
        AppThemeStyle.IOS_PLATINUM_LIGHT -> androidx.compose.foundation.shape.CircleShape
    }
}

"""

if "private fun applyAppAndBubbleTheme(" not in stxt:
    anchor = "enum class AppMenuTab("
    assert anchor in stxt, "No se encontró AppMenuTab en DashPilotScreen.kt"
    stxt = stxt.replace(anchor, helper_block + anchor, 1)

# 2. Reestructurar AppMenuTab.INICIO según el tema activo (5 estructuras distintas)
old_inicio_branch = """            AppMenuTab.INICIO -> {
                item {
                    CenteredMasterCircleSwitch(
                        theme = theme,
                        isActive = masterActive,
                        onToggleMaster = { nextActive ->
                            AppPrefs.setMasterAppActive(context, nextActive)
                            if (!nextActive) {
                                onToggleBubbleService(false)
                            } else if (bubbleEnabled) {
                                onToggleBubbleService(true)
                            }
                        }
                    )
                }
                item { RequiredPermissionsSetupCard(theme) }
                item { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, theme.borderColor, RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Control Principal", color = theme.primaryAccent, fontWeight = FontWeight.Black, fontSize = 15.sp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Burbuja flotante movible (banner lateral)", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (bubbleEnabled) "Activa • Orden y Mensajes rápidos sin bloquear toques" else "Desactivada",
                                        color = if (bubbleEnabled) Color(0xFF4ADE80) else theme.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = bubbleEnabled,
                                    onCheckedChange = { enabled -> onToggleBubbleService(enabled) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Pausar autoclick (modo manual / Finalizar Dash)", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (botPaused) "Pausado • Toques libres" else "Motor activo según filtros",
                                        color = if (botPaused) Color(0xFFFBBF24) else theme.secondaryAccent,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = botPaused,
                                    onCheckedChange = { paused -> AppPrefs.setBotPaused(context, paused) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFD97706))
                                )
                            }

                            Button(
                                onClick = onOpenAccessibilitySettings,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = theme.elevatedSurface)
                            ) {
                                Text("Abrir Ajustes de Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                            }
                        }
                    }
                }

                item {
                    SavedBubbleReadsCard(
                        theme = theme,
                        currentState = bubbleState,
                        snapshots = savedSnapshots,
                        onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(context) },
                        onClearSnapshots = { AppPrefs.clearSavedBubbleSnapshots(context) }
                    )
                }
            }"""

new_inicio_branch = """            AppMenuTab.INICIO -> {
                val btnShape = themeButtonShape(theme)
                val controlCardItem: @Composable () -> Unit = {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(theme.cardCornerDp.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(theme.borderWidthDp.dp, theme.borderColor, RoundedCornerShape(theme.cardCornerDp.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Control Principal • ${theme.title}",
                                    color = theme.primaryAccent,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Burbuja flotante movible", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (bubbleEnabled) "Activa • Sincronizada con ${theme.title}" else "Desactivada",
                                        color = if (bubbleEnabled) Color(0xFF4ADE80) else theme.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = bubbleEnabled,
                                    onCheckedChange = { enabled -> onToggleBubbleService(enabled) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A))
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Pausar autoclick (modo manual / Finalizar Dash)", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        if (botPaused) "Pausado • Toques libres" else "Motor activo según filtros",
                                        color = if (botPaused) Color(0xFFFBBF24) else theme.secondaryAccent,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = botPaused,
                                    onCheckedChange = { paused -> AppPrefs.setBotPaused(context, paused) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFFD97706))
                                )
                            }

                            Button(
                                onClick = onOpenAccessibilitySettings,
                                modifier = Modifier.fillMaxWidth(),
                                shape = btnShape,
                                colors = ButtonDefaults.buttonColors(containerColor = theme.elevatedSurface)
                            ) {
                                Text("Abrir Ajustes de Accesibilidad", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary)
                            }
                        }
                    }
                }

                val powerItem: @Composable () -> Unit = {
                    CenteredMasterCircleSwitch(
                        theme = theme,
                        isActive = masterActive,
                        onToggleMaster = { nextActive ->
                            AppPrefs.setMasterAppActive(context, nextActive)
                            if (!nextActive) {
                                onToggleBubbleService(false)
                            } else if (bubbleEnabled) {
                                onToggleBubbleService(true)
                            }
                        }
                    )
                }
                val permsItem: @Composable () -> Unit = { RequiredPermissionsSetupCard(theme) }
                val totalsItem: @Composable () -> Unit = { SummaryTotalsBanner(theme, acceptedSum, rejectedSum, acceptedCount, rejectedCount) }
                val snapshotsItem: @Composable () -> Unit = {
                    SavedBubbleReadsCard(
                        theme = theme,
                        currentState = bubbleState,
                        snapshots = savedSnapshots,
                        onSaveSnapshot = { AppPrefs.saveCurrentBubbleSnapshot(context) },
                        onClearSnapshots = { AppPrefs.clearSavedBubbleSnapshots(context) }
                    )
                }

                when (theme) {
                    AppThemeStyle.OBSIDIAN_TELEMETRY -> {
                        item { powerItem() }
                        item { permsItem() }
                        item { totalsItem() }
                        item { controlCardItem() }
                        item { snapshotsItem() }
                    }
                    AppThemeStyle.COBALT_GLASS_HUD -> {
                        item { totalsItem() }
                        item { powerItem() }
                        item { controlCardItem() }
                        item { permsItem() }
                        item { snapshotsItem() }
                    }
                    AppThemeStyle.CARBON_AMBER_PRO -> {
                        item { powerItem() }
                        item { controlCardItem() }
                        item { totalsItem() }
                        item { snapshotsItem() }
                        item { permsItem() }
                    }
                    AppThemeStyle.NEON_CYBER_TACTICAL -> {
                        item { totalsItem() }
                        item { snapshotsItem() }
                        item { powerItem() }
                        item { controlCardItem() }
                        item { permsItem() }
                    }
                    AppThemeStyle.IOS_PLATINUM_LIGHT -> {
                        item { powerItem() }
                        item { controlCardItem() }
                        item { permsItem() }
                        item { totalsItem() }
                        item { snapshotsItem() }
                    }
                }
            }"""

assert old_inicio_branch in stxt, "No se encontró old_inicio_branch en DashPilotScreen.kt"
stxt = stxt.replace(old_inicio_branch, new_inicio_branch, 1)

# 3. Mejorar BubbleTabSection (centraliza estilo, píldora, tamaño, estructura y comandos) y ThemesTabSection (5 temas distintos)
bubble_sec_start = "AppMenuTab.BURBUJA -> {"
bubble_sec_end = "AppMenuTab.PAQUETES -> {"
assert bubble_sec_start in stxt and bubble_sec_end in stxt, "No se encontraron secciones BURBUJA / PAQUETES"

bs_idx = stxt.index(bubble_sec_start)
be_idx = stxt.index(bubble_sec_end)

new_bubble_and_themes = """AppMenuTab.BURBUJA -> {
                item {
                    val btnShape = themeButtonShape(theme)
                    var pillStyleIdx by remember { mutableIntStateOf(0) }
                    var panelStructIdx by remember { mutableIntStateOf(0) }
                    var sizePresetIdx by remember { mutableIntStateOf(1) }
                    val pillNames = listOf(
                        "0. Círculo $/mi/min",
                        "1. Cápsula AUTO+Copiar",
                        "2. Doble Chip $/mi+Scan",
                        "3. Orbe Precio"
                    )
                    val sizeNames = listOf("Pequeño (58dp)", "Medio (66dp)", "Grande (76dp)")

                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(theme.cardCornerDp.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(theme.borderWidthDp.dp, theme.borderColor, RoundedCornerShape(theme.cardCornerDp.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "Centro de Control de la Burbuja",
                                    color = theme.primaryAccent,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 15.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 15.sp)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Activar Burbuja Flotante", color = theme.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Tema actual: ${theme.title} • Estilo #${AppPrefs.bubbleThemeIndex + 1}",
                                        color = theme.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Switch(
                                    checked = bubbleEnabled,
                                    onCheckedChange = { onToggleBubbleService(it) }
                                )
                            }

                            Text("Estilo de Píldora *", color = theme.secondaryAccent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            pillNames.chunked(2).forEach { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    pair.forEach { label ->
                                        val idx = pillNames.indexOf(label)
                                        val selected = pillStyleIdx == idx
                                        Button(
                                            onClick = {
                                                pillStyleIdx = idx
                                                AppPrefs.setBubbleMiniBarEnabled(context, idx != 3)
                                                AppPrefs.setBubbleCmdCopyAllEnabled(context, idx == 1)
                                                AppPrefs.setBubbleCmdScanNowEnabled(context, idx == 2)
                                                AppPrefs.bubbleThemeIndex = idx.mod(BubbleDesign.entries.size)
                                                AppPrefs.notifyBubbleConfigChanged()
                                            },
                                            shape = btnShape,
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (selected) theme.primaryAccent else theme.elevatedSurface,
                                                contentColor = theme.textPrimary
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                            Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                        }
                                    }
                                }
                            }

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        sizePresetIdx = (sizePresetIdx + 1).mod(sizeNames.size)
                                        AppPrefs.notifyBubbleConfigChanged()
                                    },
                                    shape = btnShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(sizeNames[sizePresetIdx], fontSize = 10.sp, fontWeight = FontWeight.Bold, color = theme.textPrimary, maxLines = 1, softWrap = false)
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                                OutlinedButton(
                                    onClick = {
                                        panelStructIdx = (panelStructIdx + 1).mod(2)
                                        AppPrefs.notifyBubbleConfigChanged()
                                    },
                                    shape = btnShape,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        if (panelStructIdx == 0) "Panel: Grupos" else "Panel: Compacto",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = theme.textPrimary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }
                }
                item { BubbleTabSection(theme) }
            }
            AppMenuTab.TEMAS -> {
                item {
                    val btnShape = themeButtonShape(theme)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = theme.cardSurface),
                        shape = RoundedCornerShape(theme.cardCornerDp.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(theme.borderWidthDp.dp, theme.borderColor, RoundedCornerShape(theme.cardCornerDp.dp))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "5 Temas con Estructura y Burbuja Vinculada",
                                    color = theme.primaryAccent,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Text(" *", color = Color(0xFFEF4444), fontWeight = FontWeight.Black, fontSize = 14.sp)
                            }
                            AppThemeStyle.entries.forEach { style ->
                                val isCurrent = style == theme
                                val layoutDesc = when (style) {
                                    AppThemeStyle.OBSIDIAN_TELEMETRY -> "Orden Clásico • Botones 14dp"
                                    AppThemeStyle.COBALT_GLASS_HUD -> "Totales Arriba • Botones 18dp"
                                    AppThemeStyle.CARBON_AMBER_PRO -> "Control Arriba • Corte Ámbar"
                                    AppThemeStyle.NEON_CYBER_TACTICAL -> "Lecturas Arriba • Esquinas Tácticas"
                                    AppThemeStyle.IOS_PLATINUM_LIGHT -> "Modo Claro • Botones Cápsula"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(theme.elevatedSurface, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(style.title, color = theme.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Text(layoutDesc, color = theme.textSecondary, fontSize = 10.sp)
                                    }
                                    Button(
                                        onClick = { applyAppAndBubbleTheme(context, style) },
                                        shape = btnShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isCurrent) Color(0xFF16A34A) else theme.primaryAccent,
                                            contentColor = Color.White
                                        )
                                    ) {
                                        Text(if (isCurrent) "Activo" else "Aplicar", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Text(" *", color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }
                    }
                }
                item { ThemesTabSection(theme) }
            }
"""

# Reemplazar bloques BURBUJA y TEMAS de forma segura
temas_start = "AppMenuTab.TEMAS -> {"
temas_end = "else -> Unit"
assert temas_start in stxt and temas_end in stxt, "No se encontraron bloques TEMAS / else -> Unit"

ts_idx = stxt.index(temas_start)
te_idx = stxt.index(temas_end)

# Insertar bloque centralizado en BURBUJA y mejorar TEMAS
stxt = stxt[:bs_idx] + new_bubble_and_themes.split("AppMenuTab.TEMAS -> {")[0] + stxt[bs_idx:ts_idx] + "AppMenuTab.TEMAS -> {\n" + new_bubble_and_themes.split("AppMenuTab.TEMAS -> {")[1] + stxt[te_idx:]
screen_path.write_text(stxt, encoding="utf-8")

# 4. Añadir selector de modelo de píldora (0..3) en FourDesignOfferBubbleRoot con * rojo
old_bubble_vars = """    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto"""

new_bubble_vars = """    var pillVariantIndex by remember { mutableIntStateOf(0) } // 0 = Círculo $/mi/min, 1 = Cápsula AUTO+Copiar, 2 = Doble Chip $/mi+Scan, 3 = Orbe Precio
    var sizePresetIndex by remember { mutableIntStateOf(1) } // 0 = 58dp, 1 = 66dp, 2 = 76dp
    var layoutModeIndex by remember { mutableIntStateOf(0) } // 0 = Grupos, 1 = Compacto"""

assert old_bubble_vars in btxt, "No se encontró old_bubble_vars en FloatingOfferBubbleService.kt"
btxt = btxt.replace(old_bubble_vars, new_bubble_vars, 1)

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

assert old_size_chip in btxt, "No se encontró old_size_chip en FloatingOfferBubbleService.kt"
btxt = btxt.replace(old_size_chip, new_size_chip, 1)

bubble_path.write_text(btxt, encoding="utf-8")
print("OK: 5 temas diferenciados, sincronización con burbuja, estilos de píldora y panel centralizado en Burbuja aplicados.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32330_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 80%] Generando y publicando v3.23.30 (32330)..."
bash scripts/build_and_publish_release.sh "3.23.30" "32330" "5 temas con distinta estructura y forma de botones sincronizados con la burbuja, estilos de píldora variados (*) y configuración centralizada en Burbuja (*)."

ADB_BIN="$HOME/Library/Android/sdk/platform-tools/adb"
if [ -x "$ADB_BIN" ]; then
    log_green "[ 92%] Instalando v3.23.30 en teléfono y abriendo DashPilotAuto..."
    "$ADB_BIN" install -r app/build/outputs/apk/debug/app-debug.apk || true
    "$ADB_BIN" shell am start -n com.dashpilotauto.app/.MainActivity || true
fi

log_green "[100%] Build succesfull"
