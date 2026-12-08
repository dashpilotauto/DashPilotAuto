#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Conectando pestaña Mensajes, panel Ajuste Burbuja y todos los comandos en FloatingOfferBubbleService.kt..."
git add -A
git commit -m "BACKUP before v3.22.58 connect all bubble commands" || true

python3 - <<'PYEOF'
import re
from pathlib import Path

svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

# 1. Reemplazar la llamada a FourDesignOfferBubbleRoot en setContent para pasar templates, autoMsgOn, dynVarsOn y todos los callbacks
call_idx = stxt.find("FourDesignOfferBubbleRoot(")
if call_idx == -1:
    print("ERROR: No se encontró FourDesignOfferBubbleRoot( en FloatingOfferBubbleService.kt")
    raise SystemExit(1)

line_start = stxt.rfind("\n", 0, call_idx)
line_start = 0 if line_start == -1 else line_start + 1

paren_open = stxt.find("(", call_idx)
depth = 0
call_end = -1
for i in range(paren_open, len(stxt)):
    if stxt[i] == "(":
        depth += 1
    elif stxt[i] == ")":
        depth -= 1
        if depth == 0:
            call_end = i + 1
            break

if call_end == -1:
    print("ERROR: No se encontró el cierre de FourDesignOfferBubbleRoot(")
    raise SystemExit(1)

new_call = '''                FourDesignOfferBubbleRoot(
                    expanded = bubbleState.expanded,
                    autoClickOn = !botPaused,
                    offerHeadline = liveOfferHeadline,
                    storeText = liveStoreText,
                    customerText = liveCustomerText,
                    minutesText = liveMinutesText,
                    dpmText = liveDpmText,
                    mpmText = liveMpmText,
                    showTime = showTime,
                    showDpm = showDpm,
                    showMpm = showMpm,
                    showCustomer = showCustomer,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onMinimize = { AppPrefs.setBubbleExpanded(false) },
                    onClose = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    },
                    onForceScan = {
                        AppPrefs.requestImmediateScan()
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Escaneando pantalla...", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleAutoClick = { activeNow ->
                        AppPrefs.setBotPaused(applicationContext, !activeNow)
                    },
                    onOpenApp = {
                        openDashPilotMainApp()
                    },
                    onCopyAll = {
                        val summary = "Oferta: $liveOfferHeadline | Tienda: $liveStoreText | Cliente: $liveCustomerText | Dir: ${bubbleState.address}"
                        copyText(summary)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Datos de la oferta copiados", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSaveSnapshot = {
                        AppPrefs.saveCurrentBubbleSnapshot(applicationContext)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Snapshot guardado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onToggleAutoMsg = { next ->
                        autoMsgOn = next
                        AppPrefs.setAutoMessagesMasterEnabled(applicationContext, next)
                    },
                    onToggleDynVars = { next ->
                        AppPrefs.setDynamicVarsEnabled(applicationContext, next)
                    },
                    onSendQuickTemplate = { tpl ->
                        val resolved = AppPrefs.formatMessageForCurrentContext(applicationContext, tpl.body)
                        copyText(resolved)
                        AppPrefs.queueBubbleManualMessage(resolved)
                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                            android.widget.Toast.makeText(applicationContext, "Mensaje enviado/copiado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                )'''

stxt = stxt[:line_start] + new_call + stxt[call_end:]

# 2. Reemplazar el bloque FOUR_BUBBLE_LAYOUTS con soporte completo para Mensajes + Ajuste Burbuja inline en los 4 diseños
stxt = re.sub(
    r"(?ms)// === FOUR_BUBBLE_LAYOUTS_START ===.*?// === FOUR_BUBBLE_LAYOUTS_END ===\n?",
    "",
    stxt,
)

full_layouts_code = '''// === FOUR_BUBBLE_LAYOUTS_START ===
@Composable
private fun BubbleInlineSettingsPanel(
    isLightSurface: Boolean,
    onSaveSnapshot: () -> Unit,
    onOpenApp: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var showTimeLocal by remember { mutableStateOf(AppPrefs.isBubbleShowTimeEnabled(context)) }
    var showDpmLocal by remember { mutableStateOf(AppPrefs.isBubbleShowDpmEnabled(context)) }
    var showMpmLocal by remember { mutableStateOf(AppPrefs.isBubbleShowMpmEnabled(context)) }
    var showCustLocal by remember { mutableStateOf(AppPrefs.isBubbleShowCustomerEnabled(context)) }

    val panelBg = if (isLightSurface) Color(0xFFD5DFEA) else Color(0x550F172A)
    val textColor = if (isLightSurface) Color(0xFF0F172A) else Color.White

    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
        color = panelBg,
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x5538BDF8)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ajuste Rápido de Burbuja", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 12.sp)

            // Selector rápido de los 4 modelos en vivo
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("Cristal", "Relieve", "Cyber", "M3").forEachIndexed { idx, lbl ->
                    val sel = AppPrefs.bubbleThemeIndex == idx
                    androidx.compose.material3.Surface(
                        onClick = { AppPrefs.bubbleThemeIndex = idx },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        color = if (sel) Color(0xFF0EA5E9) else Color(0x3364748B),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                            Text(lbl, color = if (sel) Color.White else textColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Toggles de métricas visibles
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(
                    Triple("Min", showTimeLocal) { v: Boolean -> showTimeLocal = v; AppPrefs.setBubbleShowTimeEnabled(context, v) },
                    Triple("$/mi", showDpmLocal) { v: Boolean -> showDpmLocal = v; AppPrefs.setBubbleShowDpmEnabled(context, v) },
                    Triple("m/mi", showMpmLocal) { v: Boolean -> showMpmLocal = v; AppPrefs.setBubbleShowMpmEnabled(context, v) },
                    Triple("Cliente", showCustLocal) { v: Boolean -> showCustLocal = v; AppPrefs.setBubbleShowCustomerEnabled(context, v) }
                ).forEach { (lbl, checked, onToggle) ->
                    androidx.compose.material3.Surface(
                        onClick = { onToggle(!checked) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                        color = if (checked) Color(0x3322C55E) else Color(0x2264748B),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (checked) Color(0xFF22C55E) else Color(0x4494A3B8)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 5.dp)) {
                            Text(lbl, color = if (checked) Color(0xFF22C55E) else textColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                androidx.compose.material3.Button(
                    onClick = onSaveSnapshot,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9), contentColor = Color.White),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Snapshot", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(
                    onClick = onOpenApp,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF334155), contentColor = Color.White),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Abrir App", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun BubbleMessagesTabPanel(
    isLightSurface: Boolean,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    val textColor = if (isLightSurface) Color(0xFF0F172A) else Color.White
    val cardBg = if (isLightSurface) Color(0xFFDCE4EE) else Color(0x440F172A)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            androidx.compose.material3.Surface(
                onClick = { onToggleAutoMsg(!autoMsgOn) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                color = if (autoMsgOn) Color(0x3322C55E) else Color(0x22EF4444),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Text(if (autoMsgOn) "AutoMsg: ON" else "AutoMsg: OFF", color = if (autoMsgOn) Color(0xFF22C55E) else Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            androidx.compose.material3.Surface(
                onClick = { onToggleDynVars(!dynVarsOn) },
                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                color = if (dynVarsOn) Color(0x3338BDF8) else Color(0x2264748B),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (dynVarsOn) Color(0xFF38BDF8) else Color(0xFF64748B)),
                modifier = Modifier.weight(1f)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Text(if (dynVarsOn) "Vars: ON" else "Vars: OFF", color = if (dynVarsOn) Color(0xFF38BDF8) else textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (templates.isEmpty()) {
            Text("Sin plantillas guardadas", color = textColor.copy(alpha = 0.7f), fontSize = 12.sp)
        } else {
            templates.take(4).forEach { tpl ->
                androidx.compose.material3.Surface(
                    onClick = { onSendQuickTemplate(tpl) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                    color = cardBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x4438BDF8)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(tpl.title.ifBlank { "Mensaje rápido" }, color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                        Text(tpl.body, color = textColor.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun FourDesignOfferBubbleRoot(
    expanded: Boolean,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    showTime: Boolean,
    showDpm: Boolean,
    showMpm: Boolean,
    showCustomer: Boolean,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    val design = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Oferta, 1 = Mensajes
    var inlineCfgOpen by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(4.dp)
    ) {
        val pillBg = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x991E293B)
            BubbleDesign.NEUMORPHISM -> Color(0xFFE6ECF2)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xEB070B14)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceVariant
        }
        val pillBorder = when (design) {
            BubbleDesign.GLASSMORPHISM -> Color(0x88E2E8F0)
            BubbleDesign.NEUMORPHISM -> Color(0xFFB8C4D4)
            BubbleDesign.NEON_CYBERPUNK -> Color(0xFF00FFCC)
            BubbleDesign.MATERIAL_YOU -> MaterialTheme.colorScheme.primary
        }
        val pillText = if (design == BubbleDesign.NEUMORPHISM) Color(0xFF0F172A) else Color.White
        val pillShape = if (design == BubbleDesign.NEON_CYBERPUNK) {
            androidx.compose.foundation.shape.RoundedCornerShape(10.dp)
        } else {
            androidx.compose.foundation.shape.RoundedCornerShape(50)
        }

        androidx.compose.material3.Surface(
            onClick = onToggleExpand,
            shape = pillShape,
            color = pillBg,
            border = androidx.compose.foundation.BorderStroke(1.2.dp, pillBorder),
            shadowElevation = if (design == BubbleDesign.NEUMORPHISM) 6.dp else 2.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            if (autoClickOn) Color(0xFF22C55E) else Color(0xFFEF4444),
                            androidx.compose.foundation.shape.CircleShape
                        )
                )
                Text("DP", color = pillText, fontWeight = FontWeight.Black, fontSize = 13.sp)
                Text(if (expanded) "<" else ">", color = pillText.copy(alpha = 0.8f), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        if (expanded) {
            when (design) {
                BubbleDesign.GLASSMORPHISM -> GlassmorphismBubbleLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    showTime = showTime,
                    showDpm = showDpm,
                    showMpm = showMpm,
                    showCustomer = showCustomer,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.NEUMORPHISM -> NeumorphismExecutiveLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.NEON_CYBERPUNK -> CyberpunkHudLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
                BubbleDesign.MATERIAL_YOU -> MaterialYouDockLayout(
                    activeTab = activeTab,
                    onSelectTab = { activeTab = it },
                    inlineCfgOpen = inlineCfgOpen,
                    onToggleInlineCfg = { inlineCfgOpen = !inlineCfgOpen },
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll,
                    onSaveSnapshot = onSaveSnapshot,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
            }
        }
    }
}

@Composable
private fun GlassmorphismBubbleLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    showTime: Boolean,
    showDpm: Boolean,
    showMpm: Boolean,
    showCustomer: Boolean,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        color = Color(0xB81E293B),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0x88E2E8F0)),
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(0) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (activeTab == 0) Color(0xFF0EA5E9) else Color(0x33FFFFFF),
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (activeTab == 0) Color(0xFF38BDF8) else Color(0x55FFFFFF))
                    ) {
                        Text("Oferta", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(1) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (activeTab == 1) Color(0xFF0EA5E9) else Color(0x33FFFFFF),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x55FFFFFF))
                    ) {
                        Text("Mensajes", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                    Text("App", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.clickable { onOpenApp() }.padding(horizontal = 4.dp, vertical = 4.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("↻", color = Color(0xFFE2E8F0), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onForceScan() }.padding(2.dp))
                    Text("—", color = Color(0xFFE2E8F0), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMinimize() }.padding(2.dp))
                    Text("✕", color = Color(0xFFE2E8F0), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClose() }.padding(2.dp))
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                androidx.compose.material3.Surface(
                    onClick = onToggleInlineCfg,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = if (inlineCfgOpen) Color(0x4438BDF8) else Color(0x2838BDF8),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF38BDF8))
                ) {
                    Text(if (inlineCfgOpen) "Cerrar Ajuste" else "Ajuste Burbuja", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                }
                androidx.compose.material3.Surface(
                    onClick = onCopyAll,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = Color(0x2822C55E),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF22C55E))
                ) {
                    Text("Copiar Todo", color = Color(0xFF4ADE80), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = false, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(
                    isLightSurface = false,
                    templates = templates,
                    autoMsgOn = autoMsgOn,
                    dynVarsOn = dynVarsOn,
                    onToggleAutoMsg = onToggleAutoMsg,
                    onToggleDynVars = onToggleDynVars,
                    onSendQuickTemplate = onSendQuickTemplate
                )
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (autoClickOn) "Autoclick • ON" else "Autoclick • OFF", color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFF87171), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    androidx.compose.material3.Switch(checked = autoClickOn, onCheckedChange = onToggleAutoClick)
                }

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Oferta: $offerHeadline", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                    Text("Tienda: $storeText", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                    if (showCustomer) {
                        Text("Cliente: $customerText", color = Color(0xFF7DD3FC), fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val metrics = buildList {
                        if (showTime) add(minutesText to Color(0xFFFBBF24))
                        if (showDpm) add(dpmText to Color(0xFF4ADE80))
                        if (showMpm) add(mpmText to Color(0xFF38BDF8))
                    }
                    metrics.forEach { (label, txtColor) ->
                        androidx.compose.material3.Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                            color = Color(0x33FFFFFF),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x44FFFFFF)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)) {
                                Text(label, color = txtColor, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NeumorphismExecutiveLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
        color = Color(0xFFE6ECF2),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFFFFFF)),
        shadowElevation = 10.dp,
        modifier = Modifier.width(306.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(0) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = if (activeTab == 0) Color(0xFF0F172A) else Color(0xFFCBD5E1)
                    ) { Text("Oferta", color = if (activeTab == 0) Color.White else Color(0xFF0F172A), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(1) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                        color = if (activeTab == 1) Color(0xFF0F172A) else Color(0xFFCBD5E1)
                    ) { Text("Mensajes", color = if (activeTab == 1) Color.White else Color(0xFF0F172A), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Switch(checked = autoClickOn, onCheckedChange = onToggleAutoClick)
                    Text("—", color = Color(0xFF334155), fontWeight = FontWeight.Black, modifier = Modifier.clickable { onMinimize() }.padding(4.dp))
                    Text("✕", color = Color(0xFF334155), fontWeight = FontWeight.Black, modifier = Modifier.clickable { onClose() }.padding(4.dp))
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = true, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(true, templates, autoMsgOn, dynVarsOn, onToggleAutoMsg, onToggleDynVars, onSendQuickTemplate)
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    androidx.compose.material3.Surface(
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                        color = Color(0xFFDCE4EE),
                        modifier = Modifier.weight(1.45f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(offerHeadline, color = Color(0xFF0F172A), fontWeight = FontWeight.Black, fontSize = 16.sp)
                            Text(storeText, color = Color(0xFF1D4ED8), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            Text(customerText, color = Color(0xFF475569), fontSize = 11.sp, maxLines = 1)
                        }
                    }
                    Column(modifier = Modifier.weight(0.9f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(minutesText to Color(0xFFB45309), dpmText to Color(0xFF15803D), mpmText to Color(0xFF0369A1)).forEach { (m, c) ->
                            androidx.compose.material3.Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp), color = Color(0xFFF1F5F9), modifier = Modifier.fillMaxWidth()) {
                                Text(m, color = c, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                            }
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = onCopyAll, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = Color.White), contentPadding = PaddingValues(vertical = 6.dp), modifier = Modifier.weight(1f)) { Text("Copiar", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(onClick = onForceScan, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFCBD5E1), contentColor = Color(0xFF0F172A)), contentPadding = PaddingValues(vertical = 6.dp), modifier = Modifier.weight(1f)) { Text("Scan", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(onClick = onToggleInlineCfg, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB), contentColor = Color.White), contentPadding = PaddingValues(vertical = 6.dp), modifier = Modifier.weight(1f)) { Text("Ajustes", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun CyberpunkHudLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        color = Color(0xF0070B14),
        border = androidx.compose.foundation.BorderStroke(1.8.dp, Color(0xFF00FFCC)),
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(Color(0xFF0F172A), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$minutesText  |  $dpmText  |  $mpmText", color = Color(0xFF00FFCC), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (activeTab == 0) "MSG" else "OFR", color = Color(0xFF38BDF8), fontWeight = FontWeight.Black, fontSize = 11.sp, modifier = Modifier.clickable { onSelectTab(if (activeTab == 0) 1 else 0) })
                    Text("—", color = Color(0xFF94A3B8), modifier = Modifier.clickable { onMinimize() })
                    Text("✕", color = Color(0xFFF43F5E), modifier = Modifier.clickable { onClose() })
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = false, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(false, templates, autoMsgOn, dynVarsOn, onToggleAutoMsg, onToggleDynVars, onSendQuickTemplate)
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().background(Color(0xFF0B1324), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(offerHeadline, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    Text("TIENDA // $storeText", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    Text("CLIENTE // $customerText", color = Color(0xFFA78BFA), fontSize = 12.sp, maxLines = 1)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = { onToggleAutoClick(!autoClickOn) }, border = androidx.compose.foundation.BorderStroke(1.2.dp, if (autoClickOn) Color(0xFF22C55E) else Color(0xFFF43F5E)), modifier = Modifier.weight(1f)) {
                    Text(if (autoClickOn) "AUTO: ON" else "AUTO: OFF", color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                androidx.compose.material3.OutlinedButton(onClick = onCopyAll, border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF00FFCC)), modifier = Modifier.weight(1f)) {
                    Text("COPIAR", color = Color(0xFF00FFCC), fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(onClick = onForceScan, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8)), modifier = Modifier.weight(1f)) {
                    Text("SCAN", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                androidx.compose.material3.OutlinedButton(onClick = onToggleInlineCfg, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFBBF24)), modifier = Modifier.weight(1f)) {
                    Text("AJUSTES", color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MaterialYouDockLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    inlineCfgOpen: Boolean,
    onToggleInlineCfg: () -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    templates: List<QuickMessageTemplate>,
    autoMsgOn: Boolean,
    dynVarsOn: Boolean,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onToggleAutoMsg: (Boolean) -> Unit,
    onToggleDynVars: (Boolean) -> Unit,
    onSendQuickTemplate: (QuickMessageTemplate) -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Surface(
                        onClick = { onToggleAutoClick(!autoClickOn) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (autoClickOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                    ) {
                        Text(if (autoClickOn) "Auto ON" else "Auto OFF", color = if (autoClickOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(if (activeTab == 0) 1 else 0) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(if (activeTab == 0) "Mensajes" else "Oferta", color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMinimize() }.padding(4.dp))
                    Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClose() }.padding(4.dp))
                }
            }

            if (inlineCfgOpen) {
                BubbleInlineSettingsPanel(isLightSurface = false, onSaveSnapshot = onSaveSnapshot, onOpenApp = onOpenApp)
            }

            if (activeTab == 1) {
                BubbleMessagesTabPanel(false, templates, autoMsgOn, dynVarsOn, onToggleAutoMsg, onToggleDynVars, onSendQuickTemplate)
            } else {
                androidx.compose.material3.Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(offerHeadline, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Black, fontSize = 18.sp)
                        Text("$storeText • $customerText", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(minutesText, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(dpmText, color = Color(0xFF16A34A), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text(mpmText, color = MaterialTheme.colorScheme.tertiary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Ajustes" to onToggleInlineCfg, "Copiar" to onCopyAll, "Scan" to onForceScan).forEach { (lbl, action) ->
                    androidx.compose.material3.FilledTonalButton(onClick = action, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp), modifier = Modifier.weight(1f)) {
                        Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
// === FOUR_BUBBLE_LAYOUTS_END ===
'''

stxt = stxt.rstrip() + "\n\n" + full_layouts_code + "\n"
svc_path.write_text(stxt, encoding="utf-8")
print("OK: Todos los comandos, pestaña Mensajes y Ajuste Burbuja inline conectados en los 4 diseños.")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32258_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.58 (32258)..."
bash scripts/build_and_publish_release.sh "3.22.58" "32258" "Conecta pestaña Mensajes, panel Ajuste Burbuja inline, Snapshot, Scan, Copiar y App en los 4 diseños de burbuja."

log_green "[100%] Build succesfull"
