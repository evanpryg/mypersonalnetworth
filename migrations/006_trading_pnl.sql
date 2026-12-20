-- ============================================================
-- 006 — Trading PnL Calendar (inside Investment Tracker)
-- ============================================================
-- Tracks realized trading profit/loss per day/trade. Multiple entries
-- can share the same date; the calendar aggregates them into daily net.
-- The cumulative net PnL is added into Investment Tracker's total
-- portfolio net worth (`totalPortfolioValueIDR`).
--
--   trading_pnl
--     amount   NUMERIC   positive = profit, negative = loss (in IDR)
--     market   VARCHAR   optional market/instrument group (Crypto, Saham, Forex, Gold, etc.)
--     pair     VARCHAR   optional symbol/ticker (BTC/USDT, XAUUSD, BBCA, ...)
--     platform VARCHAR   optional exchange/broker
--     notes    TEXT      optional journal note (setup, emotion, reason)
--     status   VARCHAR   'Active' | 'Deleted' (soft-delete, matches other tables)
--
-- Run once in Supabase → SQL Editor. Safe to run more than once.
-- Access follows 004 / 005 (single-user, anon key, RLS off).
-- ============================================================

BEGIN;

CREATE TABLE IF NOT EXISTS trading_pnl (
  id SERIAL PRIMARY KEY,
  timestamp TIMESTAMPTZ DEFAULT NOW(),
  date DATE NOT NULL,
  amount NUMERIC NOT NULL,
  market VARCHAR DEFAULT '',
  pair VARCHAR DEFAULT '',
  platform VARCHAR DEFAULT '',
  notes TEXT DEFAULT '',
  status VARCHAR DEFAULT 'Active'
);

CREATE INDEX IF NOT EXISTS trading_pnl_date_idx ON trading_pnl (date);
CREATE INDEX IF NOT EXISTS trading_pnl_status_idx ON trading_pnl (status);

ALTER TABLE trading_pnl DISABLE ROW LEVEL SECURITY;
GRANT SELECT, INSERT, UPDATE, DELETE ON trading_pnl TO anon, authenticated;
GRANT USAGE, SELECT ON SEQUENCE trading_pnl_id_seq TO anon, authenticated;

COMMIT;

-- Tell PostgREST about the new table straight away.
NOTIFY pgrst, 'reload schema';
