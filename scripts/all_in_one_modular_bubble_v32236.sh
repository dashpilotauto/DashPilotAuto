#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

mkdir -p backups

apply_modular_bubble_and_themes() {
  python3 - <<'PYEOF'
import re
import sys
from pathlib import Path

# 1. Agregar imports y el estado del tema a AppPrefs
prefs_path = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
if prefs_path.exists():
    prefs_txt = prefs_path.read_text(encoding="utf-8")
    
    if "import androidx.compose.runtime.mutableIntStateOf" not in prefs_txt:
        prefs_txt = prefs_txt.replace("package com.dashpilotauto.app.data\n", 
        "package com.dashpilotauto.app.data\n\nimport androidx.compose.runtime.mutableIntStateOf\nimport androidx.compose.runtime.getValue\nimport androidx.compose.runtime.setValue\n")
        
    if "var bubbleThemeIndex" not in prefs_txt:
        prefs_txt = re.sub(
            r"(object AppPrefs\s*\{)",
            r"\1\n    var bubbleThemeIndex by mutableIntStateOf(0) // 0:Glass, 1:Neumorphism, 2:Neon, 3:Material",
            prefs_txt
        )
    prefs_path.write_text(prefs_txt, encoding="utf-8")

# 2. Inyectar arquitectura modular y los temas en el Servicio de la Burbuja
bubble_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
if bubble_path.exists():
    btxt = bubble_path.read_text(encoding="utf-8")
    
    if "import androidx.compose.foundation.BorderStroke" not in btxt:
        btxt = btxt.replace("package com.dashpilotauto.app.service\n", 
        "package com.dashpilotauto.app.service\n\nimport androidx.compose.foundation.BorderStroke\n")
    
    modular_components = '''
// --- ARQUITECTURA MODULAR DE INTERFAZ (V3.22.36+) ---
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
    val shape = RoundedCornerShape(16.dp)

    Surface(
        color = bgColor,
        shape = shape,
        border = if (borderColor != Color.Transparent) BorderStroke(1.dp, borderColor) else null,
        shadowElevation = shadowElev,
        modifier = Modifier.padding(4.dp)
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (theme == BubbleDesign.NEUMORPHISM) Color.DarkGray else Color.White
        ) {
            Box(modifier = Modifier.padding(16.dp)) {
                content()
            }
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
    ) {
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}
// ----------------------------------------------------
'''
    btxt = re.sub(r"(?ms)// --- ARQUITECTURA MODULAR DE INTERFAZ.*?// -{50,}\n", "", btxt)
    
    class_idx = btxt.find("class FloatingOfferBubbleService")
    if class_idx != -1:
        btxt = btxt[:class_idx] + modular_components + "\n" + btxt[class_idx:]
    
    bubble_path.write_text(btxt, encoding="utf-8")

# 3. Agregar selector de temas en DashPilotScreen.kt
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

auto_repair_v32236() {
  local log_file="$1"
  python3 - "$log_file" <<'PYEOF'
import re
import sys
from pathlib import Path

log_txt = Path(sys.argv[1]).read_text(encoding="utf-8", errors="ignore")
broken = set(re.findall(
    r"e: file://(/[^:\n]+\.kt):\d+:\d+ (?:Conflicting overloads|Syntax error|Expecting|Unresolved reference|Redeclaration)",
    log_txt
))
for fpath in broken:
    p = Path(fpath)
    if p.exists():
        t = p.read_text(encoding="utf-8")
        t = re.sub(r"(?ms)// --- ARQUITECTURA MODULAR DE INTERFAZ.*?// -{50,}\n", "", t)
        p.write_text(t.rstrip() + "\n", encoding="utf-8")
PYEOF
  apply_modular_bubble_and_themes
}

log_green "[ 15%] Aplicando dependencias e imports faltantes para la arquitectura modular..."
git add -A
git commit -m "BACKUP before v3.22.36 modular themes imports fix" || true
apply_modular_bubble_and_themes

BUILD_LOG="/tmp/dashpilot_v32236_build.log"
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
  log_green "Error detectado; inyectando correcciones y reintentando..."
  auto_repair_v32236 "$BUILD_LOG"
done

if [ "$COMPILED" -ne 1 ]; then
  echo "No se pudo compilar tras 5 intentos."
  exit 1
fi

log_green "[ 75%] Compilación limpia. Generando, instalando y subiendo v3.22.36 (32236)..."
bash scripts/build_and_publish_release.sh "3.22.36" "32236" "Arquitectura modular de burbuja y temas con resolución de dependencias Jetpack Compose (mutableIntStateOf, BorderStroke)."

log_green "[100%] Build succesfull"
