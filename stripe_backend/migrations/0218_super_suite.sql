-- 2.1.8 additive schema: Clan Chat, Clan Duels 1v1, DashPass 25L, Stripe Customers/Abandoned Carts, Flash Events.
CREATE TABLE IF NOT EXISTS dp_clan_messages (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  clan_id INTEGER NOT NULL,
  user_id INTEGER NOT NULL,
  username TEXT NOT NULL DEFAULT '',
  role TEXT NOT NULL DEFAULT 'member',
  message TEXT NOT NULL,
  is_pinned INTEGER NOT NULL DEFAULT 0,
  created_at_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS dp_clan_messages_clan ON dp_clan_messages(clan_id, is_pinned DESC, id DESC);

CREATE TABLE IF NOT EXISTS dp_clan_duels (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  week_key TEXT NOT NULL,
  clan_a_id INTEGER NOT NULL,
  clan_b_id INTEGER NOT NULL,
  starts_at_ms INTEGER NOT NULL,
  ends_at_ms INTEGER NOT NULL,
  status TEXT NOT NULL DEFAULT 'active',
  winner_clan_id INTEGER NOT NULL DEFAULT 0,
  reward_diamonds INTEGER NOT NULL DEFAULT 75,
  reward_hours INTEGER NOT NULL DEFAULT 6,
  created_at_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS dp_clan_duels_active ON dp_clan_duels(status, ends_at_ms DESC);

CREATE TABLE IF NOT EXISTS dp_clan_duel_baselines (
  duel_id INTEGER NOT NULL,
  clan_id INTEGER NOT NULL,
  user_id INTEGER NOT NULL,
  base_earnings REAL NOT NULL DEFAULT 0,
  base_orders INTEGER NOT NULL DEFAULT 0,
  base_xp INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY (duel_id, user_id)
);

CREATE TABLE IF NOT EXISTS dp_dashpass_claims (
  user_id INTEGER NOT NULL,
  season_number INTEGER NOT NULL,
  level INTEGER NOT NULL,
  track TEXT NOT NULL CHECK(track IN ('free','pro')),
  claimed_at_ms INTEGER NOT NULL,
  PRIMARY KEY (user_id, season_number, level, track)
);

CREATE TABLE IF NOT EXISTS dp_stripe_customers_218 (
  user_id INTEGER PRIMARY KEY,
  email TEXT NOT NULL DEFAULT '',
  stripe_customer_id TEXT NOT NULL DEFAULT '',
  subscription_id TEXT NOT NULL DEFAULT '',
  plan_id TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'active',
  updated_at_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS dp_stripe_customers_email_218 ON dp_stripe_customers_218(email);

CREATE TABLE IF NOT EXISTS dp_abandoned_checkouts_218 (
  session_id TEXT PRIMARY KEY,
  email TEXT NOT NULL DEFAULT '',
  device_id TEXT NOT NULL DEFAULT '',
  plan_id TEXT NOT NULL DEFAULT '',
  amount_cents INTEGER NOT NULL DEFAULT 0,
  expired_at_ms INTEGER NOT NULL,
  recovered_at_ms INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS dp_abandoned_email_218 ON dp_abandoned_checkouts_218(email, expired_at_ms DESC);

CREATE TABLE IF NOT EXISTS dp_flash_events_218 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  title TEXT NOT NULL,
  badge TEXT NOT NULL DEFAULT 'FLASH',
  discount_percent INTEGER NOT NULL DEFAULT 0,
  xp_multiplier REAL NOT NULL DEFAULT 1.0,
  diamonds_bonus INTEGER NOT NULL DEFAULT 0,
  starts_at_ms INTEGER NOT NULL,
  ends_at_ms INTEGER NOT NULL,
  active INTEGER NOT NULL DEFAULT 1,
  created_at_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS dp_flash_events_active_218 ON dp_flash_events_218(active, ends_at_ms DESC);
