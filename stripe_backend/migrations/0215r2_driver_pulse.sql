-- Additive: voluntary regional observations; no precise coordinates, routes or financial data.
CREATE TABLE IF NOT EXISTS dp_driver_pulse_215r2(user_id INTEGER NOT NULL,area TEXT NOT NULL,platform TEXT NOT NULL,slot INTEGER NOT NULL,level TEXT NOT NULL CHECK(level IN ('low','medium','high')),PRIMARY KEY(user_id,platform,slot));
CREATE INDEX IF NOT EXISTS dp_driver_pulse_rollup_215r2 ON dp_driver_pulse_215r2(slot,area,platform,level);
