from pathlib import Path
import re
import shutil

ROOT = Path.cwd()

accessibility_path = ROOT / "app/src/main/java/com/dashpilotauto/app/service/DashPilotAccessibilityService.kt"
bubble_path = ROOT / "app/src/main/java/com/dashpilotauto/app/service/FloatingOfferBubbleService.kt"


def backup_file(path: Path) -> None:
    bak = path.with_suffix(path.suffix + ".bak")
    if not bak.exists():
        shutil.copy2(path, bak)


def fix_accessibility(path: Path) -> bool:
    if not path.exists():
        print(f"[SKIP] No existe: {path}")
        return False

    backup_file(path)
    text = path.read_text(encoding="utf-8")
    original = text

    safe_helper = """    private fun isOrderVoiceReadingActive(
        offerKey: String,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Boolean {
        val voiceEnabled = AppPrefs.isAutoReadVoiceEnabled(applicationContext) &&
            !AppPrefs.bubbleSilentAllFlow.value
        if (!voiceEnabled) {
            speechHoldUntilMs = 0L
            speechHoldOfferKey = ""
            return false
        }

        if (offerKey != speechHoldOfferKey) {
            speechHoldOfferKey = offerKey
            speechHoldUntilMs = nowElapsedMs + 2200L
            return true
        }

        val speakingNow: Boolean = runCatching {
            val copilotField = DashPilotVoiceCopilot::class.java.declaredFields
                .firstOrNull { it.name.contains("speaking", ignoreCase = true) && it.type == Boolean::class.javaPrimitiveType }
            if (copilotField != null) {
                copilotField.isAccessible = true
                return@runCatching copilotField.getBoolean(null)
            }
            val stateObj = DashPilotStateHolder.state.value as Any
            val prop = stateObj::class.java.methods.firstOrNull {
                it.name == "isSpeaking" && it.parameterCount == 0
            }
            (prop?.invoke(stateObj) as? Boolean) ?: false
        }.getOrDefault(false)

        if (speakingNow) {
            speechHoldUntilMs = (nowElapsedMs + 1200L).coerceAtLeast(speechHoldUntilMs)
            return true
        }

        return nowElapsedMs < speechHoldUntilMs
    }"""

    pattern = re.compile(
        r"    private fun isOrderVoiceReadingActive\([\s\S]*?\n    \}",
        re.MULTILINE,
    )
    if pattern.search(text):
        text = pattern.sub(safe_helper, text, count=1)
    else:
        text = re.sub(
            r"runCatching\s*\{\s*DashPilotStateHolder\.state\.value\.isSpeaking\s*\}\s*\.getOrDefault\(false\)",
            "false",
            text,
        )

    if text != original:
        path.write_text(text, encoding="utf-8")
        print(f"[OK] Actualizado: {path}")
        return True

    print(f"[WARN] Sin cambios en: {path}")
    return False


def fix_bubble(path: Path) -> bool:
    if not path.exists():
        print(f"[SKIP] No existe: {path}")
        return False

    backup_file(path)
    text = path.read_text(encoding="utf-8")
    original = text

    marker = "private fun CompactActionBubbleOverlay("
    idx = text.find(marker)
    if idx != -1:
        head = text[:idx]
        tail = text[idx:]
        tail_fixed = re.sub(r"\bringHex\b", "ringColorHex", tail)
        text = head + tail_fixed
    else:
        text = re.sub(r"ringColorHex\s*=\s*ringHex", "ringColorHex = ringColorHex", text)

    if text != original:
        path.write_text(text, encoding="utf-8")
        print(f"[OK] Actualizado: {path}")
        return True

    print(f"[WARN] Sin cambios en: {path}")
    return False


def main() -> None:
    fix_accessibility(accessibility_path)
    fix_bubble(bubble_path)


if __name__ == "__main__":
    main()
