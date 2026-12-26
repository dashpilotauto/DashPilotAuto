from pathlib import Path
import shutil

root = Path.cwd()
bubble_path = root / "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

if not bubble_path.is_file():
    raise FileNotFoundError(f"No se encontró: {bubble_path}")

shutil.copy2(bubble_path, bubble_path.with_suffix(".kt.bak_realdiamond"))
src = bubble_path.read_text(encoding="utf-8")

def replace_exact(text: str, old: str, new: str, label: str) -> str:
    if old not in text:
        raise RuntimeError(f"No se encontró el bloque esperado en {label}")
    return text.replace(old, new, 1)

# 1. Agregar import de Path si no existe
if "import androidx.compose.ui.graphics.Path" not in src:
    src = replace_exact(
        src,
        "import androidx.compose.ui.graphics.Color",
        "import androidx.compose.ui.graphics.Color\nimport androidx.compose.ui.graphics.Path",
        "import Path"
    )

# 2. Agregar composable RotatingFacetedDiamond antes de UnTimeCircleTenMinBubble
diamond_composable = '''@Composable
private fun RotatingFacetedDiamond(
    primaryColor: Color,
    secondaryColor: Color,
    sizeDp: Dp
) {
    val inf = rememberInfiniteTransition(label = "realDiamondSpin")
    val spinY by inf.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(3200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "diamondSpinY"
    )
    val shimmer by inf.animateFloat(
        initialValue = 0.75f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "diamondShimmer"
    )

    Canvas(
        modifier = Modifier
            .size(sizeDp)
            .graphicsLayer {
                rotationY = spinY
                cameraDistance = 12f * density
            }
    ) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val topY = h * 0.12f
        val girdleY = h * 0.38f
        val bottomY = h * 0.90f

        val topLeftX = w * 0.28f
        val topRightX = w * 0.72f
        val leftX = w * 0.08f
        val rightX = w * 0.92f
        val midLeftX = w * 0.34f
        val midRightX = w * 0.66f

        // Silueta completa del diamante
        val outer = Path().apply {
            moveTo(topLeftX, topY)
            lineTo(topRightX, topY)
            lineTo(rightX, girdleY)
            lineTo(cx, bottomY)
            lineTo(leftX, girdleY)
            close()
        }
        drawPath(
            path = outer,
            brush = Brush.verticalGradient(
                listOf(secondaryColor, primaryColor, primaryColor.copy(alpha = 0.78f))
            )
        )

        // Faceta superior (tabla) más luminosa
        val table = Path().apply {
            moveTo(topLeftX, topY)
            lineTo(topRightX, topY)
            lineTo(midRightX, girdleY)
            lineTo(midLeftX, girdleY)
            close()
        }
        drawPath(table, color = Color.White.copy(alpha = 0.32f * shimmer))

        // Faceta izquierda inferior con sombra suave
        val leftPavilion = Path().apply {
            moveTo(leftX, girdleY)
            lineTo(midLeftX, girdleY)
            lineTo(cx, bottomY)
            close()
        }
        drawPath(leftPavilion, color = Color.Black.copy(alpha = 0.22f))

        // Faceta derecha inferior con brillo especular
        val rightPavilion = Path().apply {
            moveTo(midRightX, girdleY)
            lineTo(rightX, girdleY)
            lineTo(cx, bottomY)
            close()
        }
        drawPath(rightPavilion, color = secondaryColor.copy(alpha = 0.45f * shimmer))

        // Líneas internas de tallado (facetas)
        val stroke = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
        drawPath(outer, color = Color.White.copy(alpha = 0.85f), style = stroke)
        drawLine(Color.White.copy(alpha = 0.70f), Offset(leftX, girdleY), Offset(rightX, girdleY), strokeWidth = 1.1.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.65f), Offset(topLeftX, topY), Offset(midLeftX, girdleY), strokeWidth = 1.0.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.65f), Offset(topRightX, topY), Offset(midRightX, girdleY), strokeWidth = 1.0.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.65f), Offset(midLeftX, girdleY), Offset(cx, bottomY), strokeWidth = 1.0.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.65f), Offset(midRightX, girdleY), Offset(cx, bottomY), strokeWidth = 1.0.dp.toPx())
    }
}

// DASHPILOT_BUBBLE_VISUAL_PRO'''

src = replace_exact(
    src,
    "// DASHPILOT_BUBBLE_VISUAL_PRO",
    diamond_composable,
    "RotatingFacetedDiamond insert"
)

# 3. Mostrar el diamante real giratorio en lugar de DP / 10m cuando no hay oferta
old_branch = '''                    } else {

                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally,
                            verticalArrangement =
                                Arrangement.Center
                        ) {'''

new_branch = '''                    } else if (!hasActiveOffer && payoutText == "DP") {
                        val idleGamif by com.dashpilotauto.app.engine.DriverGamificationEngine.state.collectAsState()
                        RotatingFacetedDiamond(
                            primaryColor = Color(idleGamif.tier.primaryHex),
                            secondaryColor = Color(idleGamif.tier.secondaryHex),
                            sizeDp = (safeSize * 0.64f).dp
                        )
                    } else {

                        Column(
                            horizontalAlignment =
                                Alignment.CenterHorizontally,
                            verticalArrangement =
                                Arrangement.Center
                        ) {'''

src = replace_exact(src, old_branch, new_branch, "UnTimeCircleTenMinBubble idle diamond")

bubble_path.write_text(src, encoding="utf-8")
print("✅ Diamante real facetado giratorio aplicado en la burbuja sin oferta.")
