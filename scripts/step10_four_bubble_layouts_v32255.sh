#!/usr/bin/env bash
set -euo pipefail

export PATH="$HOME/.local/bin:/opt/homebrew/bin:/usr/local/bin:$PATH"
PROJECT_DIR="/Users/angelinacastro/AndroidStudioProjects/DashPilotAuto"
cd "$PROJECT_DIR"

BOLD_G="\033[1;92m"
NC="\033[0m"
log_green() { printf "${BOLD_G}%s${NC}\n" "$1"; }

log_green "[ 20%] Aplicando los 4 diseños con estructuras distintas en FloatingOfferBubbleService y BubbleTabSection..."
git add -A
git commit -m "BACKUP before v3.22.55 four distinct bubble layouts" || true

python3 - <<'PYEOF'
import re
from pathlib import Path

# 1. Actualizar etiquetas en BubbleTabSection.kt
tab_path = Path("app/src/main/java/com/dashpilotauto/app/ui/BubbleTabSection.kt")
if tab_path.exists():
    ttxt = tab_path.read_text(encoding="utf-8")
    ttxt = ttxt.replace('"Glassmorphism (Cristal)"', '"Glassmorphism (Cristal • Clásico)"')
    ttxt = ttxt.replace('"Neumorphism (Relieve)"', '"Neumorphism (Panel Ejecutivo)"')
    ttxt = ttxt.replace('"Cyberpunk (Neón)"', '"Cyberpunk (HUD Táctico 2x2)"')
    ttxt = ttxt.replace('"Material You"', '"Material You (Dock Moderno)"')
    tab_path.write_text(ttxt, encoding="utf-8")

# 2. Implementar los 4 layouts distintos en FloatingOfferBubbleService.kt
svc_path = Path("app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt")
stxt = svc_path.read_text(encoding="utf-8")

# Remover bloques antiguos de MultiStructureBubble si existen
stxt = re.sub(
    r"(?ms)// === FOUR_BUBBLE_LAYOUTS_START ===.*?// === FOUR_BUBBLE_LAYOUTS_END ===\n?",
    "",
    stxt,
)

four_layouts_code = '''// === FOUR_BUBBLE_LAYOUTS_START ===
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
    onToggleExpand: () -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit
) {
    val design = BubbleDesign.values().getOrElse(AppPrefs.bubbleThemeIndex) { BubbleDesign.GLASSMORPHISM }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Oferta, 1 = Mensajes

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(4.dp)
    ) {
        // Píldora flotante adaptada a cada diseño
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
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll
                )
                BubbleDesign.NEUMORPHISM -> NeumorphismExecutiveLayout(
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll
                )
                BubbleDesign.NEON_CYBERPUNK -> CyberpunkHudLayout(
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll
                )
                BubbleDesign.MATERIAL_YOU -> MaterialYouDockLayout(
                    autoClickOn = autoClickOn,
                    offerHeadline = offerHeadline,
                    storeText = storeText,
                    customerText = customerText,
                    minutesText = minutesText,
                    dpmText = dpmText,
                    mpmText = mpmText,
                    onMinimize = onMinimize,
                    onClose = onClose,
                    onForceScan = onForceScan,
                    onToggleAutoClick = onToggleAutoClick,
                    onOpenApp = onOpenApp,
                    onCopyAll = onCopyAll
                )
            }
        }
    }
}

@Composable
private fun GlassmorphismBubbleLayout(
    activeTab: Int,
    onSelectTab: (Int) -> Unit,
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        color = Color(0xB81E293B),
        border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0x88E2E8F0)),
        modifier = Modifier.width(304.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Fila 1: Oferta, Mensajes, App + Controles ventana
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Surface(
                        onClick = { onSelectTab(0) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        color = if (activeTab == 0) Color(0xFF0EA5E9) else Color(0x44FFFFFF),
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
                    Text(
                        text = "App",
                        color = Color(0xFF4ADE80),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable { onOpenApp() }.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("↻", color = Color(0xFFE2E8F0), fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onForceScan() }.padding(2.dp))
                    Text("—", color = Color(0xFFE2E8F0), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMinimize() }.padding(2.dp))
                    Text("✕", color = Color(0xFFE2E8F0), fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClose() }.padding(2.dp))
                }
            }

            // Fila 2: Ajuste Burbuja y Copiar Todo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                androidx.compose.material3.Surface(
                    onClick = onOpenApp,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                    color = Color(0x2838BDF8),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF38BDF8))
                ) {
                    Text("Ajuste Burbuja", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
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

            // Fila 3: Autoclick + Switch grande
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (autoClickOn) "Autoclick • ON" else "Autoclick • OFF",
                    color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFF87171),
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                androidx.compose.material3.Switch(
                    checked = autoClickOn,
                    onCheckedChange = onToggleAutoClick
                )
            }

            // Bloque central espaciado
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("Oferta: $offerHeadline", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text("Tienda: $storeText", color = Color(0xFF38BDF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1)
                Text("Cliente: $customerText", color = Color(0xFF7DD3FC), fontWeight = FontWeight.Medium, fontSize = 13.sp, maxLines = 1)
            }

            // Fila inferior: 3 píldoras de métricas
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    minutesText to Color(0xFFFBBF24),
                    dpmText to Color(0xFF4ADE80),
                    mpmText to Color(0xFF38BDF8)
                ).forEach { (label, txtColor) ->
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

@Composable
private fun NeumorphismExecutiveLayout(
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
        color = Color(0xFFE6ECF2),
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFFFFFFFF)),
        shadowElevation = 10.dp,
        modifier = Modifier.width(306.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (autoClickOn) "● AUTO ACTIVO" else "● PAUSADO",
                    color = if (autoClickOn) Color(0xFF15803D) else Color(0xFFB91C1C),
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Switch(checked = autoClickOn, onCheckedChange = onToggleAutoClick)
                    Text("—", color = Color(0xFF334155), fontWeight = FontWeight.Black, modifier = Modifier.clickable { onMinimize() }.padding(4.dp))
                    Text("✕", color = Color(0xFF334155), fontWeight = FontWeight.Black, modifier = Modifier.clickable { onClose() }.padding(4.dp))
                }
            }

            // Estructura dividida: Info a la izquierda, métricas apiladas a la derecha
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
                        androidx.compose.material3.Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                            color = Color(0xFFF1F5F9),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(m, color = c, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp))
                        }
                    }
                }
            }

            // Barra inferior de acciones táctiles
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(
                    onClick = onCopyAll,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A), contentColor = Color.White),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Copiar", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(
                    onClick = onForceScan,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFFCBD5E1), contentColor = Color(0xFF0F172A)),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Escanear", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                androidx.compose.material3.Button(
                    onClick = onOpenApp,
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB), contentColor = Color.White),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) { Text("Ajustes", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun CyberpunkHudLayout(
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
        color = Color(0xF0070B14),
        border = androidx.compose.foundation.BorderStroke(1.8.dp, Color(0xFF00FFCC)),
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Tira superior de telemetría HUD
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$minutesText  |  $dpmText  |  $mpmText", color = Color(0xFF00FFCC), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("—", color = Color(0xFF94A3B8), modifier = Modifier.clickable { onMinimize() })
                    Text("✕", color = Color(0xFFF43F5E), modifier = Modifier.clickable { onClose() })
                }
            }

            // Lectura central tipo radar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B1324), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(offerHeadline, color = Color.White, fontWeight = FontWeight.Black, fontSize = 18.sp)
                Text("TIENDA // $storeText", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("CLIENTE // $customerText", color = Color(0xFFA78BFA), fontSize = 12.sp, maxLines = 1)
            }

            // Cuadrícula táctica 2x2 de botones grandes
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(
                    onClick = { onToggleAutoClick(!autoClickOn) },
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, if (autoClickOn) Color(0xFF22C55E) else Color(0xFFF43F5E)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (autoClickOn) "AUTO: ON" else "AUTO: OFF", color = if (autoClickOn) Color(0xFF4ADE80) else Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = onCopyAll,
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF00FFCC)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("COPIAR TODO", color = Color(0xFF00FFCC), fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.OutlinedButton(
                    onClick = onForceScan,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF38BDF8)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("ESCANEAR", color = Color(0xFF38BDF8), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                androidx.compose.material3.OutlinedButton(
                    onClick = onOpenApp,
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFBBF24)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("AJUSTES APP", color = Color(0xFFFBBF24), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MaterialYouDockLayout(
    autoClickOn: Boolean,
    offerHeadline: String,
    storeText: String,
    customerText: String,
    minutesText: String,
    dpmText: String,
    mpmText: String,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onForceScan: () -> Unit,
    onToggleAutoClick: (Boolean) -> Unit,
    onOpenApp: () -> Unit,
    onCopyAll: () -> Unit
) {
    androidx.compose.material3.Surface(
        shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = Modifier.width(304.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Surface(
                    onClick = { onToggleAutoClick(!autoClickOn) },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                    color = if (autoClickOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = if (autoClickOn) "Autoclick ON" else "Autoclick OFF",
                        color = if (autoClickOn) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("—", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onMinimize() }.padding(4.dp))
                    Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onClose() }.padding(4.dp))
                }
            }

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

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    "Ajustes" to onOpenApp,
                    "Copiar" to onCopyAll,
                    "Scan" to onForceScan
                ).forEach { (lbl, action) ->
                    androidx.compose.material3.FilledTonalButton(
                        onClick = action,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(lbl, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
// === FOUR_BUBBLE_LAYOUTS_END ===
'''

stxt = stxt.rstrip() + "\n\n" + four_layouts_code + "\n"

# Reemplazar la llamada actual del Composable de la burbuja en setContent por FourDesignOfferBubbleRoot
anchor_idx = stxt.find("onToggleExpand =")
if anchor_idx != -1:
    depth = 0
    paren_open = -1
    for i in range(anchor_idx, -1, -1):
        ch = stxt[i]
        if ch == ')':
            depth += 1
        elif ch == '(':
            if depth == 0:
                paren_open = i
                break
            depth -= 1

    if paren_open != -1:
        line_start = stxt.rfind("\n", 0, paren_open)
        line_start = 0 if line_start == -1 else line_start + 1
        depth = 0
        call_end = -1
        for i in range(paren_open, len(stxt)):
            ch = stxt[i]
            if ch == '(':
                depth += 1
            elif ch == ')':
                depth -= 1
                if depth == 0:
                    call_end = i + 1
                    break

        if call_end != -1:
            new_call = '''                FourDesignOfferBubbleRoot(
                    expanded = bubbleState.expanded,
                    autoClickOn = !botPaused,
                    offerHeadline = "$0.00 • 0.0 mi",
                    storeText = activeStore.ifBlank { "Buscando ofertas" },
                    customerText = activeCust.ifBlank { "Sin detectar" },
                    minutesText = "0 min",
                    dpmText = "$0.00/mi",
                    mpmText = "0.0m/mi",
                    onToggleExpand = { AppPrefs.setBubbleExpanded(!bubbleState.expanded) },
                    onMinimize = { AppPrefs.setBubbleExpanded(false) },
                    onClose = {
                        AppPrefs.setBubbleEnabled(applicationContext, false)
                        stopSelf()
                    },
                    onForceScan = { AppPrefs.requestImmediateScan() },
                    onToggleAutoClick = { activeNow -> AppPrefs.setBotPaused(applicationContext, !activeNow) },
                    onOpenApp = {
                        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
                        if (launchIntent != null) {
                            launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launchIntent)
                        }
                    },
                    onCopyAll = {
                        val clip = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                        val summary = "Tienda: ${activeStore.ifBlank { "Sin tienda" }} | Cliente: ${activeCust.ifBlank { "Sin cliente" }}"
                        clip?.setPrimaryClip(android.content.ClipData.newPlainText("DashPilot", summary))
                        android.widget.Toast.makeText(applicationContext, "Datos copiados", android.widget.Toast.LENGTH_SHORT).show()
                    }
                )'''
            stxt = stxt[:line_start] + new_call + stxt[call_end:]
            print("OK: FourDesignOfferBubbleRoot conectado en FloatingOfferBubbleService.kt")

svc_path.write_text(stxt, encoding="utf-8")
PYEOF

BUILD_LOG="/tmp/dashpilot_v32255_build.log"
log_green "[ 50%] Compilando proyecto..."
./gradlew :app:assembleDebug --no-build-cache --console=plain >"$BUILD_LOG" 2>&1 || { cat "$BUILD_LOG"; exit 1; }

log_green "[ 85%] Compilación exitosa. Generando y publicando v3.22.55 (32255)..."
bash scripts/build_and_publish_release.sh "3.22.55" "32255" "Implementa 4 diseños de burbuja con estructuras distintas (Glassmorphism Cristal, Neumorphism Ejecutivo, Cyberpunk HUD 2x2 y Material You Dock)."

log_green "[100%] Build succesfull"
