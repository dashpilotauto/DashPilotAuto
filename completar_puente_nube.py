from pathlib import Path
import re

base = Path("app/src/main/java/com/dashpilotauto/app")

# 1. Ampliar syncFromCloud() en DriverGamificationEngine.kt
eng_path = base / "engine/DriverGamificationEngine.kt"
s_eng = eng_path.read_text(encoding="utf-8")

new_sync_fn = '''    fun syncFromCloud(
        xpPoints: Int,
        userLevel: Int,
        rankTier: String,
        acceptedOrders: Int = -1
    ) {
        val xpLong = xpPoints.coerceAtLeast(0).toLong()
        val (calcLvl, rem, need) = computeLevelProgress(xpLong)
        val finalLevel = maxOf(userLevel.coerceAtLeast(1), calcLvl)
        val cur = _state.value
        val finalOrders = if (acceptedOrders >= 0) acceptedOrders else cur.totalAcceptedOrders
        _state.value = cur.copy(
            level = finalLevel,
            tier = DriverDiamondTier.forLevel(finalLevel),
            totalXp = xpLong,
            spendableXp = xpLong,
            xpInLevel = rem,
            xpForNextLevel = need,
            totalAcceptedOrders = finalOrders,
            totalTasksCompleted = maxOf(cur.totalTasksCompleted, finalOrders)
        )
    }'''

s_eng, n_eng = re.subn(
    r'    fun syncFromCloud\(.*?\n    \}',
    new_sync_fn,
    s_eng,
    count=1,
    flags=re.S
)
assert n_eng == 1, "No se encontró syncFromCloud en DriverGamificationEngine.kt"
eng_path.write_text(s_eng, encoding="utf-8")
print("✅ DriverGamificationEngine.syncFromCloud() ampliado con XP canjeable, órdenes aceptadas y tareas.")

# 2. Pasar acceptedOrders desde AuthManager.kt
am_path = base / "billing/AuthManager.kt"
s_am = am_path.read_text(encoding="utf-8")

s_am = s_am.replace(
    '''                    xpPoints = json.optInt("xpPoints", cur.xpPoints),
                    userLevel = level,
                    rankTier = rank
                )''',
    '''                    xpPoints = json.optInt("xpPoints", cur.xpPoints),
                    userLevel = level,
                    rankTier = rank,
                    acceptedOrders = json.optInt("acceptedOrders", cur.acceptedOrders)
                )'''
)
s_am = s_am.replace(
    '''                        xpPoints = json.optInt("xpPoints", 0),
                        userLevel = level,
                        rankTier = rank
                    )''',
    '''                        xpPoints = json.optInt("xpPoints", 0),
                        userLevel = level,
                        rankTier = rank,
                        acceptedOrders = json.optInt("acceptedOrders", 0)
                    )'''
)

am_path.write_text(s_am, encoding="utf-8")
print("✅ AuthManager.kt ahora sincroniza también acceptedOrders hacia DriverGamificationEngine.")
