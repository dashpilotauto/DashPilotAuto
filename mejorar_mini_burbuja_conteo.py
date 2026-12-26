from pathlib import Path
import shutil

root = Path.cwd()
bubble_path = root / "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"

if not bubble_path.is_file():
    raise FileNotFoundError(f"No se encontró: {bubble_path}")

shutil.copy2(bubble_path, bubble_path.with_suffix(".kt.bak_minibubble"))
src = bubble_path.read_text(encoding="utf-8")

old_block = '''    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (panelLayout.vertical) {
            Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bubblePill()
                expandedPanel()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bubblePill()
                expandedPanel()
            }
        }

        if (showCountdownNow && !state.expanded) {
            val cdAccent = if (pendingCountdown.isVoiceReading) Color(0xFF38BDF8)
                else if (pendingCountdown.isAccept) neonGreen else neonRed
            Surface(
                color = Color(0xE60B172A),
                border = BorderStroke(1.4.dp, cdAccent),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.clickable {
                    AppPrefs.requestCancelPendingAutoAccept()
                    DashPilotStateHolder.stopSpeaking()
                }
            ) {
                Text(
                    text = "${if (pendingCountdown.isVoiceReading) "🔊" else "⏱"} ${countdownSecLeft}s · Cancelar",
                    color = cdAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }'''

new_block = '''    val topCountdownMiniBubble: @Composable () -> Unit = {
        AnimatedVisibility(
            visible = showCountdownNow && !state.expanded,
            enter = expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(260)) + fadeIn(tween(220)),
            exit = shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(240)) + fadeOut(tween(200))
        ) {
            val cdAccent = if (pendingCountdown.isVoiceReading) Color(0xFF38BDF8)
                else if (pendingCountdown.isAccept) neonGreen else neonRed
            val tickScale = remember { Animatable(1f) }
            LaunchedEffect(countdownSecLeft) {
                if (countdownSecLeft > 0) {
                    tickScale.snapTo(1.34f)
                    tickScale.animateTo(
                        1f,
                        animationSpec = spring(dampingRatio = 0.42f, stiffness = 420f)
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.padding(bottom = 5.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xF20B172A),
                    border = BorderStroke(2.dp, cdAccent),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .size(56.dp)
                        .scale(tickScale.value)
                        .clickable {
                            AppPrefs.requestCancelPendingAutoAccept()
                            DashPilotStateHolder.stopSpeaking()
                        }
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxSize().padding(3.dp)
                    ) {
                        Text(
                            text = if (pendingCountdown.isVoiceReading) "🔊" else "⏱",
                            fontSize = 10.sp,
                            lineHeight = 10.sp
                        )
                        Text(
                            text = "${countdownSecLeft}s",
                            color = cdAccent,
                            style = TextStyle(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Black,
                                fontFeatureSettings = "tnum",
                                shadow = Shadow(cdAccent.copy(alpha = 0.78f), Offset.Zero, 10f)
                            ),
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = "✕",
                            color = Color(0xFFFCA5A5),
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Black,
                            lineHeight = 8.5.sp
                        )
                    }
                }
            }
        }
    }

    val bubbleWithTopCountdown: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            topCountdownMiniBubble()
            bubblePill()
        }
    }

    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (panelLayout.vertical) {
            Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                bubbleWithTopCountdown()
                expandedPanel()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                bubbleWithTopCountdown()
                expandedPanel()
            }
        }'''

if old_block not in src:
    raise RuntimeError("No se encontró el bloque de conteo anterior en FloatingOfferBubbleService.kt")

src = src.replace(old_block, new_block, 1)
bubble_path.write_text(src, encoding="utf-8")
print("✅ Mini burbuja superior de conteo con efecto de rebote aplicada.")
