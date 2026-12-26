#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

G="\033[1;32m"
log_green() { printf "${G}%s\033[0m\n" "$1"; }

log_green "[1/5] Actualizando versión a v3.16.0..."
python3 - <<'PYEOF'
import re
from pathlib import Path

gradle_path = Path("app/build.gradle.kts")
if not gradle_path.exists():
    gradle_path = Path("app/build.gradle")
gtxt = gradle_path.read_text(encoding="utf-8")
gtxt = re.sub(r"(versionCode\s*=?\s*)\d+", lambda m: f"{m.group(1)}3160", gtxt, count=1)
gtxt = re.sub(r'(versionName\s*=?\s*")[^"]*(")', lambda m: f"{m.group(1)}3.16.0{m.group(2)}", gtxt, count=1)
gradle_path.write_text(gtxt, encoding="utf-8")
PYEOF

log_green "[2/5] Creando AppThemePalette y BubbleExpandEffect en ThemeModels.kt..."
mkdir -p app/src/main/java/com/dashpilotauto/app/data

cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/data/ThemeModels.kt
package com.dashpilotauto.app.data

import androidx.compose.ui.graphics.Color

enum class AppThemeStyle(
    val title: String,
    val subtitle: String,
    val background: Color,
    val cardSurface: Color,
    val elevatedSurface: Color,
    val borderColor: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color
) {
    OBSIDIAN_TELEMETRY(
        title = "Obsidian Telemetry",
        subtitle = "Oscuro limpio, azul eléctrico y tarjetas de alta legibilidad",
        background = Color(0xFF070B14),
        cardSurface = Color(0xFF111827),
        elevatedSurface = Color(0xFF1E293B),
        borderColor = Color(0xFF263349),
        primaryAccent = Color(0xFF2563EB),
        secondaryAccent = Color(0xFF22C55E),
        textPrimary = Color.White,
        textSecondary = Color(0xFF9CA3AF)
    ),
    COBALT_GLASS_HUD(
        title = "Cobalt Glass HUD",
        subtitle = "Azul marino profundo con bordes cobalto y estilo HUD",
        background = Color(0xFF050D1E),
        cardSurface = Color(0xFF0C1A36),
        elevatedSurface = Color(0xFF152A52),
        borderColor = Color(0xFF3B82F6),
        primaryAccent = Color(0xFF3B82F6),
        secondaryAccent = Color(0xFF38BDF8),
        textPrimary = Color(0xFFF8FAFC),
        textSecondary = Color(0xFF93C5FD)
    ),
    CARBON_AMBER_PRO(
        title = "Carbon Amber Pro",
        subtitle = "Carbón mate con acentos ámbar dorado y esmeralda",
        background = Color(0xFF0A0A0C),
        cardSurface = Color(0xFF151519),
        elevatedSurface = Color(0xFF222127),
        borderColor = Color(0xFFD97706),
        primaryAccent = Color(0xFFF59E0B),
        secondaryAccent = Color(0xFF10B981),
        textPrimary = Color(0xFFFAFAFA),
        textSecondary = Color(0xFFD4D4D8)
    );

    companion object {
        fun fromName(name: String?): AppThemeStyle =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OBSIDIAN_TELEMETRY
    }
}

enum class BubbleExpandEffect(val title: String, val description: String) {
    RIGHT_BANNER("Banner hacia la derecha", "Despliega lateralmente a la derecha como banner"),
    EXPAND_DOWN("Despliegue hacia abajo", "Abre el panel de lectura y mensajes hacia abajo"),
    COMPACT_PANEL("Panel compacto directo", "Muestra una tarjeta compacta junto a la burbuja");

    companion object {
        fun fromName(name: String?): BubbleExpandEffect =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: RIGHT_BANNER
    }
}
KTEOF

log_green "[3/5] Conectando AppThemeStyle y BubbleExpandEffect en AppPrefs..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

if "_themeStyleFlow" not in txt:
    txt = txt.replace(
        "private val _botPausedFlow = MutableStateFlow(false)\n    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()",
        """private val _botPausedFlow = MutableStateFlow(false)
    val botPausedFlow: StateFlow<Boolean> = _botPausedFlow.asStateFlow()

    private val _themeStyleFlow = MutableStateFlow(AppThemeStyle.OBSIDIAN_TELEMETRY)
    val themeStyleFlow: StateFlow<AppThemeStyle> = _themeStyleFlow.asStateFlow()

    private val _bubbleEffectFlow = MutableStateFlow(BubbleExpandEffect.RIGHT_BANNER)
    val bubbleEffectFlow: StateFlow<BubbleExpandEffect> = _bubbleEffectFlow.asStateFlow()"""
    )

    txt = txt.replace(
        "_botPausedFlow.value = isBotPaused(context)",
        """_botPausedFlow.value = isBotPaused(context)
        _themeStyleFlow.value = getThemeStyle(context)
        _bubbleEffectFlow.value = getBubbleExpandEffect(context)"""
    )

    theme_funcs = """
    fun getThemeStyle(c: Context): AppThemeStyle =
        AppThemeStyle.fromName(prefs(c).getString("app_theme_style", AppThemeStyle.OBSIDIAN_TELEMETRY.name))

    fun setThemeStyle(c: Context, style: AppThemeStyle) {
        prefs(c).edit().putString("app_theme_style", style.name).apply()
        _themeStyleFlow.value = style
    }

    fun getBubbleExpandEffect(c: Context): BubbleExpandEffect =
        BubbleExpandEffect.fromName(prefs(c).getString("bubble_expand_effect", BubbleExpandEffect.RIGHT_BANNER.name))

    fun setBubbleExpandEffect(c: Context, effect: BubbleExpandEffect) {
        prefs(c).edit().putString("bubble_expand_effect", effect.name).apply()
        _bubbleEffectFlow.value = effect
    }
"""
    txt = txt.replace(
        "    // Interruptores maestros (solo en Inicio)",
        theme_funcs + "\n    // Interruptores maestros (solo en Inicio)"
    )

    p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[4/5] Actualizando burbuja flotante para aplicar tema y efecto de desplegamiento elegido sin chocar..."
python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
txt = p.read_text(encoding="utf-8")

if "themeStyle" not in txt:
    txt = txt.replace(
        "import com.dashpilotauto.app.data.AppPrefs",
        "import androidx.compose.animation.expandVertically\nimport androidx.compose.animation.shrinkVertically\nimport com.dashpilotauto.app.data.AppPrefs\nimport com.dashpilotauto.app.data.AppThemeStyle\nimport com.dashpilotauto.app.data.BubbleExpandEffect"
    )
    txt = txt.replace(
        "                val activeCust by AppPrefs.activeCustomerName.collectAsState()\n                val activeStore by AppPrefs.activeStoreName.collectAsState()",
        """                val activeCust by AppPrefs.activeCustomerName.collectAsState()
                val activeStore by AppPrefs.activeStoreName.collectAsState()
                val currentTheme by AppPrefs.themeStyleFlow.collectAsState()
                val currentEffect by AppPrefs.bubbleEffectFlow.collectAsState()"""
    )
    txt = txt.replace(
        "                    state = bubbleState,\n                    templates = templates,",
        """                    state = bubbleState,
                    theme = currentTheme,
                    expandEffect = currentEffect,
                    templates = templates,"""
    )
    txt = txt.replace(
        "private fun RightBannerBubbleOverlay(\n    state: com.dashpilotauto.app.data.BubbleLiveOfferState,",
        """private fun RightBannerBubbleOverlay(
    state: com.dashpilotauto.app.data.BubbleLiveOfferState,
    theme: AppThemeStyle,
    expandEffect: BubbleExpandEffect,"""
    )
    txt = txt.replace(
        "                .background(Color(0xF2111827))\n                .border(1.5.dp, accent, RoundedCornerShape(20.dp))",
        "                .background(theme.cardSurface.copy(alpha = 0.96f))\n                .border(1.5.dp, accent, RoundedCornerShape(20.dp))"
    )
    old_anim = """        AnimatedVisibility(
            visible = state.expanded,
            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
        ) {"""
    new_anim = """        val enterAnim = when (expandEffect) {
            BubbleExpandEffect.RIGHT_BANNER -> expandHorizontally(expandFrom = Alignment.Start) + fadeIn()
            BubbleExpandEffect.EXPAND_DOWN -> expandVertically(expandFrom = Alignment.Top) + fadeIn()
            BubbleExpandEffect.COMPACT_PANEL -> fadeIn()
        }
        val exitAnim = when (expandEffect) {
            BubbleExpandEffect.RIGHT_BANNER -> shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut()
            BubbleExpandEffect.EXPAND_DOWN -> shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            BubbleExpandEffect.COMPACT_PANEL -> fadeOut()
        }
        AnimatedVisibility(
            visible = state.expanded,
            enter = enterAnim,
            exit = exitAnim
        ) {"""
    txt = txt.replace(old_anim, new_anim)
    txt = txt.replace(
        "colors = CardDefaults.cardColors(containerColor = Color(0xF5111827)),",
        "colors = CardDefaults.cardColors(containerColor = theme.cardSurface.copy(alpha = 0.97f)),"
    )
    p.write_text(txt, encoding="utf-8")
PYEOF

log_green "[5/5] Creando pestaña 'Temas' con las 3 opciones, añadiendo íconos en pestañas y aplicando tema dinámico en DashPilotScreen..."
cat <<'KTEOF' > app/src/main/java/com/dashpilotauto/app/ui/ThemesTabSection.kt
package com.dashpilotauto.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.ViewQuilt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dashpilotauto.app.data.AppPrefs
import com.dashpilotauto.app.data.AppThemeStyle
import com.dashpilotauto.app.data.BubbleExpandEffect

@Composable
fun ThemesTabSection() {
    val context = LocalContext.current
    val selectedTheme by AppPrefs.themeStyleFlow.collectAsState()
    val selectedEffect by AppPrefs.bubbleEffectFlow.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(
            colors = CardDefaults.cardColors(containerColor = selectedTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, selectedTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = selectedTheme.primaryAccent)
                    Text("Paletas de Diseño (Elige cuál aplicar)", color = selectedTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 16.sp)
                }

                AppThemeStyle.entries.forEach { style ->
                    val isSelected = selectedTheme == style
                    val activeBorder = if (isSelected) style.primaryAccent else style.borderColor.copy(alpha = 0.6f)

                    Card(
                        colors = CardDefaults.cardColors(containerColor = style.elevatedSurface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(if (isSelected) 2.dp else 1.dp, activeBorder, RoundedCornerShape(14.dp))
                            .clickable { AppPrefs.setThemeStyle(context, style) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(style.primaryAccent))
                                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(style.secondaryAccent))
                                    Text(style.title, color = style.textPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                                Text(style.subtitle, color = style.textSecondary, fontSize = 11.sp)
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Aplicado",
                                    tint = style.secondaryAccent
                                )
                            } else {
                                OutlinedButton(
                                    onClick = { AppPrefs.setThemeStyle(context, style) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Aplicar", fontSize = 11.sp, color = style.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = selectedTheme.cardSurface),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, selectedTheme.borderColor, RoundedCornerShape(18.dp))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.ViewQuilt, contentDescription = null, tint = selectedTheme.secondaryAccent)
                    Text("Efecto de Desplegamiento de la Burbuja", color = selectedTheme.textPrimary, fontWeight = FontWeight.Black, fontSize = 15.sp)
                }

                BubbleExpandEffect.entries.forEach { effect ->
                    val active = selectedEffect == effect
                    Card(
                        colors = CardDefaults.cardColors(containerColor = selectedTheme.elevatedSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) selectedTheme.primaryAccent else selectedTheme.borderColor.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { AppPrefs.setBubbleExpandEffect(context, effect) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(effect.title, color = selectedTheme.textPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(effect.description, color = selectedTheme.textSecondary, fontSize = 11.sp)
                            }
                            RadioButton(
                                selected = active,
                                onClick = { AppPrefs.setBubbleExpandEffect(context, effect) },
                                colors = RadioButtonDefaults.colors(selectedColor = selectedTheme.primaryAccent)
                            )
                        }
                    }
                }
            }
        }
    }
}
KTEOF

python3 - <<'PYEOF'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
txt = p.read_text(encoding="utf-8")

txt = txt.replace(
    "import androidx.compose.material.icons.rounded.Menu",
    "import androidx.compose.material.icons.rounded.*\nimport androidx.compose.ui.graphics.vector.ImageVector"
)
txt = txt.replace(
    "import com.dashpilotauto.app.data.AppPrefs",
    "import com.dashpilotauto.app.data.AppPrefs\nimport com.dashpilotauto.app.data.AppThemeStyle"
)

old_enum = """private enum class ClassicSection(val title: String, val shortLabel: String) {
    INICIO("Inicio", "Inicio"),
    FILTROS_AR("Filtros y AR", "Filtros"),
    MENSAJES("Mensajes", "Mensajes"),
    HISTORIAL("Historial", "Historial"),
    USUARIOS("Usuarios", "Usuarios"),
    SIMULADOR("Simulador", "Simul.")
}"""

new_enum = """private enum class ClassicSection(
    val title: String,
    val shortLabel: String,
    val icon: ImageVector
) {
    INICIO("Inicio", "Inicio", Icons.Rounded.Home),
    FILTROS_AR("Filtros y AR", "Filtros", Icons.Rounded.Tune),
    MENSAJES("Mensajes", "Mensajes", Icons.Rounded.ChatBubble),
    HISTORIAL("Historial", "Historial", Icons.Rounded.History),
    USUARIOS("Usuarios", "Usuarios", Icons.Rounded.People),
    TEMAS("Temas", "Temas", Icons.Rounded.Palette),
    SIMULADOR("Simulador", "Simul.", Icons.Rounded.Speed)
}"""

txt = txt.replace(old_enum, new_enum)
txt = txt.replace("DashPilotAuto • v3.14.0", "DashPilotAuto • v3.16.0")

txt = txt.replace(
    "    val historyList by AppPrefs.historyRecords.collectAsState()",
    "    val historyList by AppPrefs.historyRecords.collectAsState()\n    val theme by AppPrefs.themeStyleFlow.collectAsState()"
)

txt = txt.replace(".background(Color(0xFF070B14))", ".background(theme.background)")
txt = txt.replace("containerColor = Color(0xFF111827)", "containerColor = theme.cardSurface")
txt = txt.replace("containerColor = Color(0xFF1E293B)", "containerColor = theme.elevatedSurface")
txt = txt.replace("containerColor = Color(0xFF2563EB)", "containerColor = theme.primaryAccent")

# Ícono en DropdownMenuItem
txt = txt.replace(
    """                                    DropdownMenuItem(
                                        text = { Text(item.title) },""",
    """                                    DropdownMenuItem(
                                        leadingIcon = { Icon(item.icon, contentDescription = null) },
                                        text = { Text(item.title) },"""
)

# Ícono + etiqueta en botones de pestañas
old_tab_btn = """                            Button(
                                onClick = { section = tab },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (active) Color(0xFF2563EB) else Color(0xFF1E293B),
                                    contentColor = Color.White
                                )
                            ) {
                                Text(tab.shortLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            }"""

new_tab_btn = """                            Button(
                                onClick = { section = tab },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (active) theme.primaryAccent else theme.elevatedSurface,
                                    contentColor = theme.textPrimary
                                )
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(tab.icon, contentDescription = tab.title, modifier = Modifier.size(14.dp))
                                    Text(tab.shortLabel, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }"""

txt = txt.replace(old_tab_btn, new_tab_btn)

if "ClassicSection.TEMAS ->" not in txt:
    txt = txt.replace(
        "            ClassicSection.USUARIOS -> {\n                item { CustomersTabSection() }\n            }",
        "            ClassicSection.USUARIOS -> {\n                item { CustomersTabSection() }\n            }\n            ClassicSection.TEMAS -> {\n                item { ThemesTabSection() }\n            }"
    )

p.write_text(txt, encoding="utf-8")
PYEOF

./gradlew clean >/dev/null 2>&1 || true
./gradlew :app:assembleDebug --no-build-cache --console=plain

APK_PATH="app/build/outputs/apk/debug/app-debug.apk"
if [ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]; then
  "$HOME/Library/Android/sdk/platform-tools/adb" -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
elif command -v adb >/dev/null 2>&1; then
  adb -d install -r -d "$APK_PATH" || log_green "Usa el botón RUN en Android Studio."
else
  log_green "APK compilado. Usa el botón RUN en Android Studio para instalar."
fi

git add -A
git commit -m "V3.16.0: Added Temas tab with Obsidian Telemetry, Cobalt Glass HUD, Carbon Amber Pro, tab icons, and bubble unfold animations" || true
git push origin main
log_green "=========================================================="
log_green "EXITO TOTAL: DASHPILOTAUTO v3.16.0 COMPILADO"
log_green "=========================================================="
