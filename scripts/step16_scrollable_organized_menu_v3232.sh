#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y convirtiendo el menú en lista organizada con scroll..."
git add -A
git commit -m "BACKUP before v3.23.2 scrollable organized menu" || true

python3 - <<'PYEOF'
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = screen_path.read_text(encoding="utf-8")

# 1. Reemplazar la llamada a ThreeByThreeLauncherGrid por ScrollableOrganizedMenu
old_call = '''        ThreeByThreeLauncherGrid(
            theme = theme,
            tabs = AppMenuTab.entries,
            onSelectTab = { chosen -> activeTab = chosen }
        )'''
new_call = '''        ScrollableOrganizedMenu(
            theme = theme,
            tabs = AppMenuTab.entries,
            onSelectTab = { chosen -> activeTab = chosen }
        )'''

if old_call in txt:
    txt = txt.replace(old_call, new_call, 1)
    print("OK: Llamada en DashPilotScreen.kt actualizada a ScrollableOrganizedMenu.")
else:
    print("AVISO: No se encontró el bloque exacto de ThreeByThreeLauncherGrid; se agregará ScrollableOrganizedMenu al final.")

# 2. Agregar el composable ScrollableOrganizedMenu organizado por secciones con scroll vertical
if "@Composable\nprivate fun ScrollableOrganizedMenu(" not in txt:
    menu_code = '''
@Composable
private fun ScrollableOrganizedMenu(
    theme: AppThemeStyle,
    tabs: List<AppMenuTab>,
    onSelectTab: (AppMenuTab) -> Unit
) {
    val controlNames = setOf("INICIO", "FILTROS", "VOZ", "ZONA_FRIA", "DIAGNOSTICO")
    val bubbleNames = setOf("BURBUJA", "MENSAJES", "TEMAS", "EVIDENCIA")

    val controlTabs = remember(tabs) { tabs.filter { it.name in controlNames } }
    val bubbleTabs = remember(tabs) { tabs.filter { it.name in bubbleNames } }
    val assignedNames = remember(controlTabs, bubbleTabs) {
        (controlTabs + bubbleTabs).map { it.name }.toSet()
    }
    val otherTabs = remember(tabs, assignedNames) { tabs.filter { it.name !in assignedNames } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "DashPilotAuto • Menú",
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp
                    )
                    Text(
                        text = "Desplázate por categoría • ${tabs.size} módulos disponibles",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = theme.elevatedSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.borderColor)
                ) {
                    Text(
                        text = theme.title,
                        color = theme.primaryAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (controlTabs.isNotEmpty()) {
            item {
                MenuSectionHeader("Operación, Filtros y Automatización", theme)
            }
            items(controlTabs.chunked(2)) { pair ->
                MenuPairRow(pair = pair, theme = theme, onSelectTab = onSelectTab)
            }
        }

        if (bubbleTabs.isNotEmpty()) {
            item {
                MenuSectionHeader("Burbuja, Mensajes, Temas y Evidencia", theme)
            }
            items(bubbleTabs.chunked(2)) { pair ->
                MenuPairRow(pair = pair, theme = theme, onSelectTab = onSelectTab)
            }
        }

        if (otherTabs.isNotEmpty()) {
            item {
                MenuSectionHeader("Historial, Portones y Sistema", theme)
            }
            items(otherTabs.chunked(2)) { pair ->
                MenuPairRow(pair = pair, theme = theme, onSelectTab = onSelectTab)
            }
        }
    }
}

@Composable
private fun MenuSectionHeader(title: String, theme: AppThemeStyle) {
    Text(
        text = title,
        color = theme.secondaryAccent,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun MenuPairRow(
    pair: List<AppMenuTab>,
    theme: AppThemeStyle,
    onSelectTab: (AppMenuTab) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        pair.forEach { tab ->
            androidx.compose.material3.Card(
                onClick = { onSelectTab(tab) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(theme.cardCornerDp.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = theme.cardSurface),
                border = androidx.compose.foundation.BorderStroke(theme.borderWidthDp.dp, theme.borderColor),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = theme.primaryAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Text(
                        text = tab.label,
                        color = theme.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1
                    )
                }
            }
        }
        if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}
'''
    txt = txt.rstrip() + "\n" + menu_code + "\n"
    screen_path.write_text(txt, encoding="utf-8")
    print("OK: ScrollableOrganizedMenu añadido en DashPilotScreen.kt.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3232_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.2 (32302)..."
bash scripts/build_and_publish_release.sh "3.23.2" "32302" "Reemplaza los cuadros fijos del menú por un menú organizado por categorías con desplazamiento (scroll) fluido en DashPilotScreen.kt."

log_green "[100%] Build succesfull"
