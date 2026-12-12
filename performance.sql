
\set ON_ERROR_STOP on
\pset pager off

-- Two queries, measured once before and once after indexing
-- Use a temporary larger dataset so the index effects are easier to observe
-- Original data and indexes are unchanged, run times can vary with caching
BEGIN;
CREATE TEMP TABLE bench_copy ON COMMIT DROP AS SELECT * FROM CardCopy;
TRUNCATE bench_copy;

-- Repeat each current copy 1,000 times with new IDs (200 copies -> 200,000 rows).
INSERT INTO bench_copy
SELECT (ROW_NUMBER() OVER ())::integer,
       cc.card_id, cc.owner_id, cc.condition,
       cc.acquisition_date, cc.available_for_trade
FROM CardCopy cc CROSS JOIN generate_series(1, 1000) g;

ANALYZE bench_copy;
SELECT 'large' AS dataset, COUNT(*) AS rows FROM bench_copy;

-- BEFORE: no indexes on the temporary table.
SELECT 'large_before_Q1_run1' AS measurement;
EXPLAIN (ANALYZE, BUFFERS)
SELECT copy_id, card_id, condition
FROM bench_copy
WHERE owner_id = 2
ORDER BY copy_id;

SELECT 'large_before_Q2_run1' AS measurement;
EXPLAIN (ANALYZE, BUFFERS)
SELECT copy_id, owner_id, condition
FROM bench_copy
WHERE card_id = 7 AND available_for_trade;

-- Support retrieving the copies owned by one collector.
CREATE INDEX bench_owner_card_idx ON bench_copy (owner_id, card_id);

-- Support finding available copies of a particular card.
CREATE INDEX bench_card_available_idx ON bench_copy (card_id, available_for_trade);
ANALYZE bench_copy;

-- AFTER: run exactly the same queries with the indexes present.
SELECT 'large_after_Q1_run1' AS measurement;
EXPLAIN (ANALYZE, BUFFERS)
SELECT copy_id, card_id, condition
FROM bench_copy
WHERE owner_id = 2
ORDER BY copy_id;

SELECT 'large_after_Q2_run1' AS measurement;
EXPLAIN (ANALYZE, BUFFERS)
SELECT copy_id, owner_id, condition
FROM bench_copy
WHERE card_id = 7 AND available_for_trade;

-- Discard the temporary test table and its indexes.
ROLLBACK;