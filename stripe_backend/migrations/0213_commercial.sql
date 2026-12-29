-- 2.1.3 additive schema. Does not modify Stripe payment or license tables.
CREATE TABLE IF NOT EXISTS dp_web_companion_213 (user_id INTEGER PRIMARY KEY,code_hash TEXT NOT NULL,session_hash TEXT NOT NULL,code_expiry INTEGER NOT NULL,web_hash TEXT NOT NULL DEFAULT '',web_expiry INTEGER NOT NULL DEFAULT 0);
CREATE INDEX IF NOT EXISTS dp_web_companion_213_code ON dp_web_companion_213(code_hash);
CREATE INDEX IF NOT EXISTS dp_web_companion_213_web ON dp_web_companion_213(web_hash);
CREATE TABLE IF NOT EXISTS dp_checkout_observed_213 (session_id TEXT PRIMARY KEY,plan_id TEXT NOT NULL,created_at_ms INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS dp_checkout_observed_213_created ON dp_checkout_observed_213(created_at_ms);
CREATE TABLE IF NOT EXISTS dp_commercial_maintenance_213 (id INTEGER PRIMARY KEY AUTOINCREMENT,source TEXT NOT NULL,at_ms INTEGER NOT NULL,expired_pairs INTEGER NOT NULL,old_checkouts INTEGER NOT NULL);
