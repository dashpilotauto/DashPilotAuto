#!/usr/bin/env bash
set -euo pipefail

FILE="app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt"
cp "$FILE" "${FILE}.bak"

python3 - << 'PY'
from pathlib import Path

p = Path("app/src/main/java/com/dashpilotauto/app/data/AppPrefs.kt")
txt = p.read_text(encoding="utf-8")

if "private val _autoReadVoiceFlow" not in txt:
    txt = txt.replace(
        "private val _tenMinRingColorHex = MutableStateFlow(0xFFFBBF24L)",
        """private val _tenMinRingColorHex = MutableStateFlow(0xFFFBBF24L)
    private val _autoReadVoiceFlow = MutableStateFlow(false)
    val autoReadVoiceFlow: StateFlow<Boolean> = _autoReadVoiceFlow.asStateFlow()"""
    )

if 'prefs.getBoolean("bubble_auto_read_voice"' not in txt:
    txt = txt.replace(
        '_tenMinRingColorHex.value = prefs.getLong("ten_min_ring_color_hex", 0xFFFBBF24L)',
        """_tenMinRingColorHex.value = prefs.getLong("ten_min_ring_color_hex", 0xFFFBBF24L)
        _autoReadVoiceFlow.value = prefs.getBoolean("bubble_auto_read_voice", false)"""
    )

if "fun isAutoReadVoiceEnabled" not in txt:
    txt = txt.replace(
        "fun getAcceptedTotalPayout(",
        """fun isAutoReadVoiceEnabled(context: Context): Boolean {
        init(context)
        return prefs.getBoolean("bubble_auto_read_voice", false)
    }

    fun setAutoReadVoiceEnabled(context: Context, enabled: Boolean) {
        init(context)
        prefs.edit().putBoolean("bubble_auto_read_voice", enabled).apply()
        _autoReadVoiceFlow.value = enabled
    }

    fun getAcceptedTotalPayout("""
    )

p.write_text(txt, encoding="utf-8")
print("OK: AppPrefs.kt verificado/actualizado (respaldo en AppPrefs.kt.bak)")
PY
