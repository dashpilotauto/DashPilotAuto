-- Additive foundation. No payment, membership or existing account changes.
CREATE TABLE IF NOT EXISTS dp_wallet_ledger_214 (
  ref TEXT PRIMARY KEY, asset TEXT NOT NULL CHECK(asset IN ('purchased_credit','promo_credit','pro_hours','passes')),
  debit_account INTEGER NOT NULL CHECK(debit_account>=0), credit_account INTEGER NOT NULL CHECK(credit_account>=0),
  units INTEGER NOT NULL CHECK(typeof(units)='integer' AND units>0 AND units<=1000000000),
  created_at_ms INTEGER NOT NULL, CHECK(debit_account<>credit_account)
);
CREATE INDEX IF NOT EXISTS dp_wallet_debit_214 ON dp_wallet_ledger_214(debit_account,asset);
CREATE INDEX IF NOT EXISTS dp_wallet_credit_214 ON dp_wallet_ledger_214(credit_account,asset);
CREATE TRIGGER IF NOT EXISTS dp_wallet_no_update_214 BEFORE UPDATE ON dp_wallet_ledger_214 BEGIN SELECT RAISE(ABORT,'ledger immutable'); END;
CREATE TRIGGER IF NOT EXISTS dp_wallet_no_delete_214 BEFORE DELETE ON dp_wallet_ledger_214 BEGIN SELECT RAISE(ABORT,'ledger immutable'); END;
CREATE TABLE IF NOT EXISTS dp_admin_session_214 (token_hash TEXT PRIMARY KEY,role TEXT NOT NULL,key_fingerprint TEXT NOT NULL,created_at_ms INTEGER NOT NULL,expires_at_ms INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS dp_admin_session_exp_214 ON dp_admin_session_214(expires_at_ms);
CREATE TABLE IF NOT EXISTS dp_privacy_request_214 (id INTEGER PRIMARY KEY AUTOINCREMENT,user_id INTEGER NOT NULL,kind TEXT NOT NULL CHECK(kind IN ('export','delete')),state TEXT NOT NULL DEFAULT 'pending' CHECK(state IN ('pending','reviewing','closed')),created_at_ms INTEGER NOT NULL);
CREATE UNIQUE INDEX IF NOT EXISTS dp_privacy_open_214 ON dp_privacy_request_214(user_id,kind) WHERE state IN ('pending','reviewing');
CREATE TABLE IF NOT EXISTS dp_admin_audit_214 (id INTEGER PRIMARY KEY AUTOINCREMENT,actor_role TEXT NOT NULL,action TEXT NOT NULL,target TEXT NOT NULL,before_state TEXT NOT NULL,after_state TEXT NOT NULL,created_at_ms INTEGER NOT NULL);
CREATE TRIGGER IF NOT EXISTS dp_admin_audit_no_update_214 BEFORE UPDATE ON dp_admin_audit_214 BEGIN SELECT RAISE(ABORT,'audit immutable'); END;
CREATE TRIGGER IF NOT EXISTS dp_admin_audit_no_delete_214 BEFORE DELETE ON dp_admin_audit_214 BEGIN SELECT RAISE(ABORT,'audit immutable'); END;
CREATE TABLE IF NOT EXISTS dp_metrics_hour_214 (hour INTEGER NOT NULL,route TEXT NOT NULL,status_group INTEGER NOT NULL,samples INTEGER NOT NULL,total_ms INTEGER NOT NULL,max_ms INTEGER NOT NULL,PRIMARY KEY(hour,route,status_group));
CREATE TABLE IF NOT EXISTS dp_webhook_dlq_214 (event_hash TEXT PRIMARY KEY,event_type TEXT NOT NULL,status INTEGER NOT NULL,attempts INTEGER NOT NULL,first_at_ms INTEGER NOT NULL,last_at_ms INTEGER NOT NULL,resolved_at_ms INTEGER);
CREATE INDEX IF NOT EXISTS dp_webhook_dlq_pending_214 ON dp_webhook_dlq_214(resolved_at_ms,last_at_ms);
