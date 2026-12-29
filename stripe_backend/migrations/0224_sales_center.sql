-- 2.2.4 additive schema: Dynamic Billing Plans & Wallet Top-Up Packs with icons.
CREATE TABLE IF NOT EXISTS dp_billing_plans_224 (
  plan_id TEXT PRIMARY KEY,
  tier TEXT NOT NULL CHECK(tier IN ('basic','pro','elite')),
  duration TEXT NOT NULL CHECK(duration IN ('hourly','daily','weekly','monthly','annual')),
  duration_hours INTEGER NOT NULL CHECK(duration_hours >= 1),
  label TEXT NOT NULL,
  name TEXT NOT NULL,
  amount_cents INTEGER NOT NULL CHECK(amount_cents >= 50),
  badge TEXT NOT NULL DEFAULT '',
  icon TEXT NOT NULL DEFAULT '⭐',
  sort_order INTEGER NOT NULL DEFAULT 0,
  active INTEGER NOT NULL DEFAULT 1,
  updated_at_ms INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS dp_billing_plans_active_224 ON dp_billing_plans_224(active, sort_order ASC);

CREATE TABLE IF NOT EXISTS dp_topup_packs_224 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title TEXT NOT NULL,
  icon TEXT NOT NULL DEFAULT '💵',
  badge TEXT NOT NULL DEFAULT '',
  amount_cents INTEGER NOT NULL CHECK(amount_cents >= 500 AND amount_cents <= 25000),
  sort_order INTEGER NOT NULL DEFAULT 0,
  active INTEGER NOT NULL DEFAULT 1,
  updated_at_ms INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS dp_topup_packs_active_224 ON dp_topup_packs_224(active, sort_order ASC, amount_cents ASC);
