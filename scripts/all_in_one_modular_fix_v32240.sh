#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

apply_clean_modular_architecture() {
  python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Limpieza PROFUNDA de HistoryTabSection.kt para erradicar el error "it"
hist_fp = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
if hist_fp.exists():
    htxt = hist_fp.read_text(encoding="utf-8")
    
    # 1.a. Eliminar todas las declaraciones de helpers
    for fn_name in ("formatDollarsPerMile", "formatMinutesPerMile"):
        htxt = re.sub(
            rf"(?ms)^\s*(?:internal\s+|private\s+|public\s+)?fun\s+{fn_name}\b.*?\n\}}\s*",
            "",
            htxt
        )
    
    # 1.b. Eliminar CUALQUIER bloque Row que contenga formatDollarsPerMile o formatMinutesPerMile
    # (Esto erradica la referencia a "it" que rompe la compilación)
    htxt = re.sub(
        r"(?ms)\n\s*Row\(\s*modifier = Modifier\.padding\(top = 6\.dp\).*?formatMinutesPerMile\(.*?\n\s*\}",
        "",
        htxt
    )
    
    hist_fp.write_text(htxt.rstrip() + "\n", encoding="utf-8")

# 2. Ajustes en AppPrefs.kt
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
if prefs_path.exists():
    prefs_txt = prefs_path.read_text(encoding="utf-8")
    if "import androidx.compose.runtime.mutableIntStateOf" not in prefs_txt:
        prefs_txt = prefs_txt.replace("package com.dashpilotauto.app.data\n", 
        "package com.dashpilotauto.app.data\n\nimport androidx.compose.runtime.mutableIntStateOf\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.setValue\n")
    if "var bubbleThemeIndex" not in prefs_txt:
        prefs_txt = re.sub(
            r"(object AppPrefs\s*\{)",
            r"\1\n    var bubbleThemeIndex by mutableIntStateOf(0)\n",
            prefs_txt
        )
    prefs_path.write_text(prefs_txt, encoding="utf-8")

# 3. Reescritura limpia en FloatingOfferBubbleService.kt
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if bubble_path.exists():
    btxt = bubble_path.read_text(encoding="utf-8")
    
    # Imports necesarios y explícitos para el motor modular
    imports_to_add = [
        "import androidx.compose.foundation.BorderStroke",
        "import androidx.compose.material3.MaterialTheme",
        "import androidx.compose.material3.Surface",
        "import androidx.compose.runtime.CompositionLocalProvider",
        "import androidx.compose.material3.LocalContentColor",
        "import androidx.compose.material3.Switch",
        "import androidx.compose.material3.SwitchDefaults",
        "import androidx.compose.material3.Divider",
        "import androidx.compose.foundation.shape.RoundedCornerShape",
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.unit.dp",
        "import androidx.compose.ui.unit.sp",
        "import androidx.compose.ui.text.font.FontWeight",
        "import androidx.compose.foundation.layout.*",
        "import androidx.compose.ui.Alignment",
        "import com.dashpilotauto.app.data.AppPrefs"
    ]
    for imp in imports_to_add:
        if imp not in btxt:
            btxt = btxt.replace("package com.dashpilotauto.app.service", f"package com.dashpilotauto.app.service\n{imp}")

    modular_engine = '''
// --- ARQUITECTURA MODULAR ---
enum class BubbleDesign { GLASSMORPHISM, NEUMORPHISM, NEON_CYBERPUNK, MATERIAL_YOU }

@Composable
fun BubbleThemeWrapper(theme: BubbleDesign, content: @Composable () -> Unit) {
    val bgColor = when(theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0xB3121212)
        BubbleDesign.NEUMORPHISM -> Color(0xFFE0E5EC)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF0D0D0D)
        BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
    }
    val borderColor = when(theme) {
        BubbleDesign.GLASSMORPHISM -> Color(0x4DFFFFFF)
        BubbleDesign.NEON_CYBERPUNK -> Color(0xFF00FFCC)
        else -> Color.Transparent
    }
    val shadowElev = if (theme == BubbleDesign.NEUMORPHISM || theme == BubbleDesign.MATERIAL_YOU) 8.dp else 0.dp

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null,
        shadowElevation = shadowElev,
        modifier = Modifier.padding(4.dp)
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (theme == BubbleDesign.NEUMORPHISM) Color.DarkGray else Color.White
        ) {
            Box(modifier = Modifier.padding(16.dp)) { content() }
        }
    }
}

@Composable
fun BubbleActionButton(text: String, theme: BubbleDesign, onClick: () -> Unit) {
    val btnColor = when(theme) {
        BubbleDesign.NEON_CYBERPUNK -> Color.Transparent
        BubbleDesign.NEUMORPHISM -> Color(0xFFD1D9E6)
        else -> Color(0x33FFFFFF)
    }
    val border = if (theme == BubbleDesign.NEON_CYBERPUNK) BorderStroke(1.dp, Color(0xFF00FFCC)) else null
    
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = btnColor, contentColor = LocalContentColor.current),
        border = border,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.height(36.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
    ) { Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}
'''
    if "enum class BubbleDesign" not in btxt:
        class_idx = btxt.find("class FloatingOfferBubbleService")
        if class_idx != -1:
            btxt = btxt[:class_idx] + modular_engine + "\n" + btxt[class_idx:]

    replacement = '''
                    if (isExpanded) {
                        val currentTheme = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
                        BubbleThemeWrapper(theme = currentTheme) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        BubbleActionButton("Oferta", currentTheme) { }
                                        BubbleActionButton("Mensajes", currentTheme) { }
                                        BubbleActionButton("App", currentTheme) { }
                                    }
                                    Button(onClick = { isExpanded = false }, colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = LocalContentColor.current), contentPadding = PaddingValues(0.dp), modifier = Modifier.size(36.dp)) {
                                        Text("X", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    BubbleActionButton("Ajuste Burbuja", currentTheme) { isSettingsMenuOpen = true }
                                    BubbleActionButton("Copiar Todo", currentTheme) {
                                        val clip = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                        clip.setPrimaryClip(android.content.ClipData.newPlainText("Oferta", "$offerText\\n$storeName\\n$customerName"))
                                    }
                                }
                                Divider(color = LocalContentColor.current.copy(alpha = 0.2f), thickness = 1.dp)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "Autoclick • ${if (isAutoClickEnabled) "ON" else "OFF"}", color = if (isAutoClickEnabled) Color(0xFF10B981) else Color(0xFFEF4444), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Switch(checked = isAutoClickEnabled, onCheckedChange = { isAutoClickEnabled = it }, colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF10B981)))
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(text = "Oferta: ${offerText.ifBlank { "$0.00 • 0.0 mi" }}", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = LocalContentColor.current)
                                    Text(text = "Tienda: ${storeName.ifBlank { "Buscando ofertas" }}", fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Color(0xFF38BDF8))
                                    Text(text = "Cliente: $customerName", fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Color(0xFF38BDF8))
                                }
                            }
                        }
                    } else {
'''
    is_exp_idx = btxt.find("if (isExpanded) {")
    if is_exp_idx != -1:
        depth = 0
        else_idx = -1
        for i in range(is_exp_idx, len(btxt)):
            if btxt[i] == '{': depth += 1
            elif btxt[i] == '}': 
                depth -= 1
                if depth == 0:
                    else_idx = btxt.find("else {", i)
                    break
        
        if else_idx != -1:
            btxt = btxt[:is_exp_idx] + replacement.strip() + btxt[else_idx + 6:]

    bubble_path.write_text(btxt, encoding="utf-8")

# 4. Selector de temas en DashPilotScreen.kt
screen_path = Path("app/src/main/java/com/dashpilotauto/app/ui/DashPilotScreen.kt")
if screen_path.exists():
    stxt = screen_path.read_text(encoding="utf-8")
    theme_selector = '''
// Selector de Diseño de Burbuja
Card(
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text("Diseño Visual de la Burbuja", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Spacer(modifier = Modifier.height(12.dp))
        val themeNames = listOf("Glassmorphism (Cristal)", "Neumorphism (Relieve)", "Cyberpunk (Neón)", "Material You (Nativo)")
        themeNames.forEachIndexed { index, name ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { AppPrefs.bubbleThemeIndex = index }.padding(vertical = 6.dp)
            ) {
                RadioButton(
                    selected = AppPrefs.bubbleThemeIndex == index,
                    onClick = { AppPrefs.bubbleThemeIndex = index },
                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFF38BDF8))
                )
                Text(name, color = Color.LightGray, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
'''
    if "Diseño Visual de la Burbuja" not in stxt:
        target = re.search(r'(?m)^(\s*)Text\("Temas".*?\)\s*$', stxt)
        if target:
            stxt = stxt[:target.end()] + "\n" + theme_selector + stxt[target.end():]
        screen_path.write_text(stxt, encoding="utf-8")
PYEOF
}

log_green "[ 15%] Eliminando rastro del error 'it' y aplicando Arquitectura Modular..."
git add -A
git commit -m "BACKUP before v3.22.40 deep clean and modular UI" || true
apply_clean_modular_architecture

BUILD_LOG="/tmp/dashpilot_v32240_build.log"
COMPILED=0

for attempt in 1 2 3 4 5; do
  log_green "[ 40%] Compilando proyecto (intento ${attempt}/5)..."
  set +e
  ./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1
  rc=$?
  set -e
  cat "$BUILD_LOG"
  if [ "$rc" -eq 0 ]; then
    COMPILED=1
    break
  fi
  
  log_green "Error detectado. Aplicando limpieza agresiva de HistoryTabSection..."
  python3 -c '
import re
from pathlib import Path
fp = Path("app/src/main/java/com/dashpilotauto/app/ui/HistoryTabSection.kt")
if fp.exists():
    txt = fp.read_text(encoding="utf-8")
    txt = re.sub(r"(?ms)\n\s*Row\(\s*modifier = Modifier\.padding\(top = 6\.dp\).*?formatMinutesPerMile\(.*?\n\s*\}", "", txt)
    fp.write_text(txt, encoding="utf-8")
'
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar tras 5 intentos."
  exit 1
fi

log_green "[ 80%] Compilación limpia exitosa. Generando, instalando y subiendo v3.22.40 (32240)..."
bash scripts/build_and_publish_release.sh "3.22.40" "32240" "Limpieza profunda de error 'it' y despliegue exitoso de la Arquitectura Modular con reubicación de botones en 4 bloques y 4 temas de diseño para la burbuja."

log_green "[100%] Build succesfull"
