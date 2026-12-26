from pathlib import Path
import re

base = Path("app/src/main/java/com/dashpilotauto/app")

# 1. DriverGamificationEngine.kt: alinear fórmula a +50 XP/nivel y agregar syncFromCloud()
eng_path = base / "engine/DriverGamificationEngine.kt"
s_eng = eng_path.read_text(encoding="utf-8")

# Alinear escalado de XP por nivel con worker.js (50L en vez de 70L)
s_eng = s_eng.replace("* 70L)", "* 50L)")

if "fun syncFromCloud(" not in s_eng:
    # Detectar campos reales de GamificationState para no fallar en compilación
    m_state = re.search(r'data class GamificationState\((.*?)\)', s_eng, re.S)
    state_body = m_state.group(1) if m_state else ""
    fields = set(re.findall(r'val\s+(\w+)\s*:', state_body))

    m_tier_fn = re.search(r'fun\s+(\w+)\s*\(\s*level\s*:\s*Int\s*\)', s_eng)
    tier_expr = f"{m_tier_fn.group(1)}(finalLevel)" if m_tier_fn else "cur.tier"

    copy_parts = []
    if "level" in fields:
        copy_parts.append("level = finalLevel")
    if "tier" in fields:
        copy_parts.append(f"tier = {tier_expr}")
    if "totalXp" in fields:
        copy_parts.append("totalXp = xpLong")
    if "xpInLevel" in fields:
        copy_parts.append("xpInLevel = rem")
    elif "currentLevelXp" in fields:
        copy_parts.append("currentLevelXp = rem")
    if "xpForNextLevel" in fields:
        copy_parts.append("xpForNextLevel = need")

    copy_str = ",\n            ".join(copy_parts)
    sync_fn = f'''
    fun syncFromCloud(xpPoints: Int, userLevel: Int, rankTier: String) {{
        val xpLong = xpPoints.coerceAtLeast(0).toLong()
        val (calcLvl, rem, need) = computeLevelProgress(xpLong)
        val finalLevel = maxOf(userLevel.coerceAtLeast(1), calcLvl)
        val cur = _state.value
        _state.value = cur.copy(
            {copy_str}
        )
    }}
'''
    s_eng = s_eng.replace(
        "    private fun dayStamp(): String {",
        sync_fn + "\n    private fun dayStamp(): String {",
        1
    )
    eng_path.write_text(s_eng, encoding="utf-8")
    print("✅ DriverGamificationEngine.kt actualizado con syncFromCloud() y fórmula alineada (+50 XP/nivel).")
else:
    print("ℹ️ syncFromCloud() ya existía en DriverGamificationEngine.kt.")

# 2. AuthManager.kt: empujar los datos de la nube a DriverGamificationEngine al sincronizar e iniciar sesión
am_path = base / "billing/AuthManager.kt"
s_am = am_path.read_text(encoding="utf-8")

if "DriverGamificationEngine.syncFromCloud(" not in s_am:
    s_am = s_am.replace(
        '''                    userLevel = level,
                    diamonds = diamonds,
                    rankTier = rank
                )''',
        '''                    userLevel = level,
                    diamonds = diamonds,
                    rankTier = rank
                )
                com.dashpilotauto.app.engine.DriverGamificationEngine.syncFromCloud(
                    xpPoints = json.optInt("xpPoints", cur.xpPoints),
                    userLevel = level,
                    rankTier = rank
                )''',
        1
    )
    s_am = s_am.replace(
        '''                        userLevel = level,
                        diamonds = diamonds,
                        rankTier = rank
                    )''',
        '''                        userLevel = level,
                        diamonds = diamonds,
                        rankTier = rank
                    )
                    com.dashpilotauto.app.engine.DriverGamificationEngine.syncFromCloud(
                        xpPoints = json.optInt("xpPoints", 0),
                        userLevel = level,
                        rankTier = rank
                    )''',
        1
    )
    am_path.write_text(s_am, encoding="utf-8")
    print("✅ AuthManager.kt conectado a DriverGamificationEngine.syncFromCloud().")
