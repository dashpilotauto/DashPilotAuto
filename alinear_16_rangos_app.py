from pathlib import Path
import re

base = Path("app/src/main/java/com/dashpilotauto/app")

# 1. GamificationTabScreen.kt: usar authSync.userLevel para resaltar la tarjeta activa en la pestaña Rangos y colores de los 16 rangos
g_path = base / "ui/GamificationTabScreen.kt"
s_g = g_path.read_text(encoding="utf-8")

# Reemplazar el bloque de colores para soportar los 16 rangos reales
new_colors = '''    val tierLower = authSync.rankTier.lowercase()
    val primaryColor = when {
        tierLower.contains("cósmic") || tierLower.contains("cosmic") -> Color(0xFFA855F7)
        tierLower.contains("solar") -> Color(0xFFF97316)
        tierLower.contains("obsidiana") -> Color(0xFF94A3B8)
        tierLower.contains("dorado") || tierLower.contains("oro") -> Color(0xFFFACC15)
        tierLower.contains("rosa") -> Color(0xFFF472B6)
        tierLower.contains("cian") -> Color(0xFF22D3EE)
        tierLower.contains("topacio") -> Color(0xFFF59E0B)
        tierLower.contains("amatista") -> Color(0xFFC084FC)
        tierLower.contains("rub") -> Color(0xFFEF4444)
        tierLower.contains("zafiro") -> Color(0xFF3B82F6)
        tierLower.contains("esmeralda") -> Color(0xFF10B981)
        tierLower.contains("jade") -> Color(0xFF34D399)
        tierLower.contains("platino") -> Color(0xFF38BDF8)
        tierLower.contains("plata") -> Color(0xFFCBD5E1)
        else -> Color(0xFFCD7F32)
    }
    val secondaryColor = primaryColor.copy(alpha = 0.85f)'''

s_g, n_col = re.subn(
    r'    val tierLower = authSync\.rankTier\.lowercase\(\).*?val secondaryColor = when \{.*?\n    \}',
    new_colors,
    s_g,
    count=1,
    flags=re.S
)
if n_col:
    print("✅ Colores de los 16 rangos actualizados en GamificationTabScreen.kt.")

# Hacer que la pestaña Rangos (y comparaciones de nivel) usen maxOf(state.level, authSync.userLevel)
s_g = s_g.replace("state.level >=", "maxOf(state.level, authSync.userLevel) >=")
s_g = s_g.replace("state.level in ", "maxOf(state.level, authSync.userLevel) in ")
s_g = s_g.replace("tier == state.tier", "tier.name.equals(authSync.rankTier, ignoreCase = true) || authSync.rankTier.equals(tier.label, ignoreCase = true)")
g_path.write_text(s_g, encoding="utf-8")
print("✅ Cuadrícula de 16 rangos sincronizada con authSync en GamificationTabScreen.kt.")

# 2. RankedScreen.kt: actualizar colores para los 16 rangos
r_path = base / "billing/RankedScreen.kt"
s_r = r_path.read_text(encoding="utf-8")
old_rc = '''private fun rankColor(tier: String): Color {
    val t = tier.lowercase()
    return when {
        t.startsWith("leyenda") -> Color(0xFFF43F5E)
        t.startsWith("diamante") -> Color(0xFF38BDF8)
        t.startsWith("platino") -> Color(0xFFA78BFA)
        t.startsWith("oro") -> Color(0xFFFACC15)
        t.startsWith("plata") -> Color(0xFFCBD5E1)
        else -> Color(0xFFCD7F32)
    }
}'''
new_rc = '''private fun rankColor(tier: String): Color {
    val t = tier.lowercase()
    return when {
        t.contains("cósmic") || t.contains("cosmic") -> Color(0xFFA855F7)
        t.contains("solar") -> Color(0xFFF97316)
        t.contains("obsidiana") -> Color(0xFF94A3B8)
        t.contains("dorado") || t.contains("oro") -> Color(0xFFFACC15)
        t.contains("rosa") -> Color(0xFFF472B6)
        t.contains("cian") -> Color(0xFF22D3EE)
        t.contains("topacio") -> Color(0xFFF59E0B)
        t.contains("amatista") -> Color(0xFFC084FC)
        t.contains("rub") -> Color(0xFFEF4444)
        t.contains("zafiro") -> Color(0xFF3B82F6)
        t.contains("esmeralda") -> Color(0xFF10B981)
        t.contains("jade") -> Color(0xFF34D399)
        t.contains("platino") -> Color(0xFF38BDF8)
        t.contains("plata") -> Color(0xFFCBD5E1)
        else -> Color(0xFFCD7F32)
    }
}'''
if old_rc in s_r:
    r_path.write_text(s_r.replace(old_rc, new_rc, 1), encoding="utf-8")
    print("✅ Colores de los 16 rangos actualizados en RankedScreen.kt.")
