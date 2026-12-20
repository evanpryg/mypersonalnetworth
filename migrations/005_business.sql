-- ============================================================
-- 005 — Business workspace
-- ============================================================
-- Adds a separate ledger for the business so its money never mixes
-- with the personal (Money Management) records:
--
--   biz_account       exactly one row: the business cash account
--   biz_transactions  business cash flow
--       type 'Income'      pemasukan usaha        (counts toward profit)
--       type 'Expense'     pengeluaran usaha      (counts toward profit)
--       type 'Capital In'  setor modal dari rekening pribadi
--       type 'Owner Draw'  ambil uang ke rekening pribadi
--     Capital In / Owner Draw rows carry mm_tx_id: the paired row in
--     mm_transactions, so deleting either side removes both.
--
-- Run once in Supabase → SQL Editor. Safe to run more than once.
-- Access follows 004 (single-user, anon key, RLS off).
-- ============================================================

BEGIN;

CREATE TABLE IF NOT EXISTS biz_account (
  id INTEGER PRIMARY KEY DEFAULT 1 CHECK (id = 1),   -- one business account only
  name VARCHAR NOT NULL DEFAULT 'Kas Bisnis',
  initialbalance NUMERIC NOT NULL DEFAULT 0,
  startdate DATE DEFAULT CURRENT_DATE
);
INSERT INTO biz_account (id) VALUES (1) ON CONFLICT (id) DO NOTHING;

CREATE TABLE IF NOT EXISTS biz_transactions (
  id SERIAL PRIMARY KEY,
  timestamp TIMESTAMPTZ DEFAULT NOW(),
  date DATE NOT NULL,
  type VARCHAR NOT NULL CHECK (type IN ('Income', 'Expense', 'Capital In', 'Owner Draw')),
  category VARCHAR,
  amount NUMERIC NOT NULL CHECK (amount > 0),
  notes TEXT,
  mm_tx_id INTEGER,
  status VARCHAR DEFAULT 'Active'
);
CREATE INDEX IF NOT EXISTS biz_transactions_date_idx ON biz_transactions (date);
CREATE INDEX IF NOT EXISTS biz_transactions_mm_tx_idx ON biz_transactions (mm_tx_id);

ALTER TABLE biz_account DISABLE ROW LEVEL SECURITY;
ALTER TABLE biz_transactions DISABLE ROW LEVEL SECURITY;
GRANT SELECT, INSERT, UPDATE, DELETE ON biz_account, biz_transactions TO anon, authenticated;
GRANT USAGE, SELECT ON SEQUENCE biz_transactions_id_seq TO anon, authenticated;

COMMIT;

-- Tell PostgREST about the new tables straight away.
NOTIFY pgrst, 'reload schema';
