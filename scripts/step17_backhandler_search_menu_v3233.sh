#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 15%] Creando respaldo y agregando BackHandler, buscador rápido y botón Menú..."
git add -A
git commit -m "BACKUP before v3.23.3 backhandler, menu search and quick return button" || true

python3 - <<'PYEOF'
from pathlib import Path

screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = screen_path.read_text(encoding="utf-8")

# 1. Asegurar imports de BackHandler, OutlinedTextField e iconos Search/Close/ArrowBack
imports_to_add = [
    "import androidx.activity.compose.BackHandler",
    "import androidx.compose.material.icons.rounded.ArrowBack",
    "import androidx.compose.material.icons.rounded.Close",
    "import androidx.compose.material.icons.rounded.Search",
    "import androidx.compose.material3.OutlinedTextField",
    "import androidx.compose.material3.OutlinedTextFieldDefaults",
]
first_import_end = txt.find("\n", txt.find("import "))
for imp in imports_to_add:
    if imp not in txt:
        txt = txt[:first_import_end] + "\n" + imp + txt[first_import_end:]

# 2. Agregar BackHandler(enabled = activeTab != null) justo debajo de var activeTab
tab_anchor = "var activeTab by remember { mutableStateOf<AppMenuTab?>(null) }"
if "BackHandler(enabled = activeTab != null)" not in txt:
    if tab_anchor in txt:
        txt = txt.replace(
            tab_anchor,
            tab_anchor + "\n    BackHandler(enabled = activeTab != null) { activeTab = null }",
            1,
        )
        print("OK: BackHandler conectado para regresar al menú.")
    else:
        raise SystemExit("ERROR: No se encontró activeTab en DashPilotScreen.kt")

# 3. Agregar botón rápido "← Menú" visible en la barra superior de cada pestaña abierta
lazy_anchor = '''    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {'''

quick_menu_header = lazy_anchor + '''
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Surface(
                    onClick = { activeTab = null },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    color = theme.elevatedSurface,
                    border = androidx.compose.foundation.BorderStroke(1.dp, theme.borderColor)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        androidx.compose.material3.Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = "Volver al Menú",
                            tint = theme.primaryAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Menú",
                            color = theme.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
                Text(
                    text = currentSelection.title,
                    color = theme.textSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }'''

if "contentDescription = \"Volver al Menú\"" not in txt and lazy_anchor in txt:
    txt = txt.replace(lazy_anchor, quick_menu_header, 1)
    print("OK: Botón rápido ← Menú añadido arriba de cada pestaña.")

# 4. Actualizar ScrollableOrganizedMenu con buscador rápido en tiempo real
menu_start = txt.find("@Composable\nprivate fun ScrollableOrganizedMenu(")
menu_end = txt.find("@Composable\nprivate fun MenuSectionHeader(")
if menu_start != -1 and menu_end != -1:
    new_scrollable_menu = '''@Composable
private fun ScrollableOrganizedMenu(
    theme: AppThemeStyle,
    tabs: List<AppMenuTab>,
    onSelectTab: (AppMenuTab) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredTabs = remember(tabs, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) tabs
        else tabs.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.shortLabel.contains(q, ignoreCase = true)
        }
    }

    val controlNames = setOf("INICIO", "FILTROS_AR", "FILTROS", "VOZ", "ZONA_FRIA", "DIAGNOSTICO")
    val bubbleNames = setOf("BURBUJA", "MENSAJES", "TEMAS", "EVIDENCIA")

    val controlTabs = remember(filteredTabs) { filteredTabs.filter { it.name in controlNames } }
    val bubbleTabs = remember(filteredTabs) { filteredTabs.filter { it.name in bubbleNames } }
    val assignedNames = remember(controlTabs, bubbleTabs) {
        (controlTabs + bubbleTabs).map { it.name }.toSet()
    }
    val otherTabs = remember(filteredTabs, assignedNames) { filteredTabs.filter { it.name !in assignedNames } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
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
                        text = "${filteredTabs.size} de ${tabs.size} módulos disponibles",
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

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Buscar módulo (ej. Burbuja, Voz, Filtros, Temas...)",
                        color = theme.textSecondary,
                        fontSize = 12.sp
                    )
                },
                leadingIcon = {
                    androidx.compose.material3.Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Buscar",
                        tint = theme.primaryAccent
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        androidx.compose.material3.IconButton(onClick = { searchQuery = "" }) {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Limpiar búsqueda",
                                tint = theme.textSecondary
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = theme.textPrimary,
                    unfocusedTextColor = theme.textPrimary,
                    focusedContainerColor = theme.cardSurface,
                    unfocusedContainerColor = theme.cardSurface,
                    focusedBorderColor = theme.primaryAccent,
                    unfocusedBorderColor = theme.borderColor
                ),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filteredTabs.isEmpty()) {
            item {
                Text(
                    text = "No se encontraron módulos para \"$searchQuery\".",
                    color = theme.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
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

'''
    txt = txt[:menu_start] + new_scrollable_menu + txt[menu_end:]
    print("OK: Buscador rápido añadido a ScrollableOrganizedMenu.")
else:
    raise SystemExit("ERROR: No se encontró ScrollableOrganizedMenu en DashPilotScreen.kt")

screen_path.write_text(txt, encoding="utf-8")
PYEOF

BUILD_LOG="/tmp/dashpilot_v3233_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.23.3 (32303)..."
bash scripts/build_and_publish_release.sh "3.23.3" "32303" "Agrega BackHandler para regresar al menú con el botón Atrás, buscador rápido en el menú con scroll y botón rápido ← Menú en cada pestaña."

log_green "[100%] Build succesfull"
