from pathlib import Path
import re

p = Path("stripe_backend/worker.js")
s = p.read_text(encoding="utf-8")

new_ranks = '''const RANKS_16 = [
  "Bronce", "Plata", "Oro", "Platino",
  "Jade", "Esmeralda", "Zafiro", "Rubí",
  "Amatista", "Topacio", "Cian", "Rosa",
  "Dorado", "Obsidiana", "Solar", "Cósmico"
];

const RANK_LEVELS_16 = [1, 3, 6, 10, 15, 20, 28, 36, 45, 55, 68, 82, 100, 125, 155, 190];

function rankForLevel(level) {
  const lv = Math.max(1, Number(level || 1));
  let idx = 0;
  for (let i = 0; i < RANK_LEVELS_16.length; i++) {
    if (lv >= RANK_LEVELS_16[i]) idx = i;
  }
  return RANKS_16[idx];
}'''

s, n1 = re.subn(r'const RANKS_16 = \[.*?\];', new_ranks, s, count=1, flags=re.S)
assert n1 == 1, "No se encontró RANKS_16 en worker.js"

# Actualizar computeProgressionFromXp para usar rankForLevel(level)
s = s.replace(
    'const rankIdx = Math.min(RANKS_16.length - 1, level - 1);\n  return { level, xpInLevel: remaining, xpForNext: need, rankTier: RANKS_16[rankIdx] };',
    'return { level, xpInLevel: remaining, xpForNext: need, rankTier: rankForLevel(level) };',
    1
)

# Actualizar default "Bronce I" -> "Bronce"
s = s.replace("'Bronce I'", "'Bronce'").replace('"Bronce I"', '"Bronce"')

p.write_text(s, encoding="utf-8")
print("✅ worker.js alineado con los 16 rangos reales (Bronce a Cósmico) y sus niveles exactos.")
