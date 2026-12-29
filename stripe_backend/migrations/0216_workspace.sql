-- Isolated additive schema. Does not write licenses, credit balances, payments, or previous rankings.
CREATE TABLE IF NOT EXISTS dp_journal_sync_216 (
 user_id INTEGER PRIMARY KEY, revision TEXT NOT NULL, envelope TEXT, updated_at_ms INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS dp_filter_market_216 (
 id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, profile TEXT NOT NULL,
 min_pay_cents INTEGER NOT NULL CHECK(min_pay_cents BETWEEN 0 AND 10000),
 min_mile_cents INTEGER NOT NULL CHECK(min_mile_cents BETWEEN 0 AND 2000),
 max_miles INTEGER NOT NULL CHECK(max_miles BETWEEN 1 AND 100),
 state TEXT NOT NULL CHECK(state IN ('active','archived','hidden')),
 revision INTEGER NOT NULL DEFAULT 0, updated_at_ms INTEGER NOT NULL,
 UNIQUE(user_id,profile)
);
CREATE INDEX IF NOT EXISTS dp_filter_market_page_216 ON dp_filter_market_216(state,id);
CREATE TABLE IF NOT EXISTS dp_challenge_216 (
 user_id INTEGER NOT NULL, week INTEGER NOT NULL, clan_id INTEGER, completed_at_ms INTEGER NOT NULL,
 PRIMARY KEY(user_id,week)
);
CREATE INDEX IF NOT EXISTS dp_challenge_clan_216 ON dp_challenge_216(week,clan_id);
CREATE TABLE IF NOT EXISTS dp_fleet_assets_216 (
 user_id INTEGER NOT NULL, slot INTEGER NOT NULL CHECK(slot BETWEEN 1 AND 8),
 type TEXT NOT NULL, odometer INTEGER NOT NULL CHECK(odometer BETWEEN 0 AND 1000000),
 maintenance_at INTEGER NOT NULL CHECK(maintenance_at BETWEEN 0 AND 1000000),
 updated_at_ms INTEGER NOT NULL, PRIMARY KEY(user_id,slot)
);
