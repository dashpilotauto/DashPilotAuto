-- 2.2.0 additive schema: Multi-Asset Wallet, Immutable Tx Ledger, Passes Vault, Store Catalog, Inventory & Gift Drops.
CREATE TABLE IF NOT EXISTS dp_wallet_accounts_220 (
  user_id INTEGER PRIMARY KEY,
  usd_cents INTEGER NOT NULL DEFAULT 0 CHECK(usd_cents >= 0),
  promo_cents INTEGER NOT NULL DEFAULT 0 CHECK(promo_cents >= 0),
  dp_tokens INTEGER NOT NULL DEFAULT 0 CHECK(dp_tokens >= 0),
  total_topup_cents INTEGER NOT NULL DEFAULT 0,
  total_spent_cents INTEGER NOT NULL DEFAULT 0,
  vip_level INTEGER NOT NULL DEFAULT 0,
  is_frozen INTEGER NOT NULL DEFAULT 0,
  pin_hash TEXT NOT NULL DEFAULT '',
  equipped_theme TEXT NOT NULL DEFAULT '',
  equipped_title_fx TEXT NOT NULL DEFAULT '',
  updated_at_ms INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS dp_wallet_tx_220 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  tx_ref TEXT UNIQUE NOT NULL,
  user_id INTEGER NOT NULL,
  counterparty_id INTEGER NOT NULL DEFAULT 0,
  kind TEXT NOT NULL,
  asset TEXT NOT NULL,
  amount INTEGER NOT NULL,
  note TEXT NOT NULL DEFAULT '',
  created_at_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS dp_wallet_tx_user_220 ON dp_wallet_tx_220(user_id, id DESC);
CREATE TRIGGER IF NOT EXISTS dp_wallet_tx_no_update_220 BEFORE UPDATE ON dp_wallet_tx_220 BEGIN SELECT RAISE(ABORT,'tx ledger immutable'); END;
CREATE TRIGGER IF NOT EXISTS dp_wallet_tx_no_delete_220 BEFORE DELETE ON dp_wallet_tx_220 BEGIN SELECT RAISE(ABORT,'tx ledger immutable'); END;

CREATE TABLE IF NOT EXISTS dp_user_passes_220 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  user_id INTEGER NOT NULL,
  pass_code TEXT NOT NULL,
  title TEXT NOT NULL,
  tier TEXT NOT NULL DEFAULT 'pro',
  duration_hours INTEGER NOT NULL,
  status TEXT NOT NULL DEFAULT 'stored' CHECK(status IN ('stored','activated','transferred')),
  source TEXT NOT NULL DEFAULT 'store',
  created_at_ms INTEGER NOT NULL,
  activated_at_ms INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS dp_user_passes_user_220 ON dp_user_passes_220(user_id, status, id DESC);

CREATE TABLE IF NOT EXISTS dp_store_catalog_220 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  item_key TEXT UNIQUE NOT NULL,
  category TEXT NOT NULL,
  title TEXT NOT NULL,
  description TEXT NOT NULL DEFAULT '',
  icon TEXT NOT NULL DEFAULT '🛍️',
  badge TEXT NOT NULL DEFAULT '',
  price_usd_cents INTEGER NOT NULL DEFAULT 0,
  price_tokens INTEGER NOT NULL DEFAULT 0,
  price_diamonds INTEGER NOT NULL DEFAULT 0,
  payload_json TEXT NOT NULL DEFAULT '{}',
  sort_order INTEGER NOT NULL DEFAULT 0,
  active INTEGER NOT NULL DEFAULT 1,
  updated_at_ms INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS dp_user_inventory_220 (
  user_id INTEGER NOT NULL,
  item_key TEXT NOT NULL,
  category TEXT NOT NULL DEFAULT 'cosmetic',
  source TEXT NOT NULL DEFAULT 'store',
  acquired_at_ms INTEGER NOT NULL,
  PRIMARY KEY (user_id, item_key)
);

CREATE TABLE IF NOT EXISTS dp_gift_drops_220 (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  code TEXT UNIQUE NOT NULL,
  creator_user_id INTEGER NOT NULL DEFAULT 0,
  title TEXT NOT NULL,
  reward_type TEXT NOT NULL,
  reward_value INTEGER NOT NULL,
  reward_tier TEXT NOT NULL DEFAULT 'pro',
  max_claims INTEGER NOT NULL DEFAULT 1,
  claimed_count INTEGER NOT NULL DEFAULT 0,
  message TEXT NOT NULL DEFAULT '',
  expires_at_ms INTEGER NOT NULL DEFAULT 0,
  active INTEGER NOT NULL DEFAULT 1,
  created_at_ms INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS dp_gift_claims_220 (
  drop_id INTEGER NOT NULL,
  user_id INTEGER NOT NULL,
  claimed_at_ms INTEGER NOT NULL,
  PRIMARY KEY (drop_id, user_id)
);
