# Indexing and Performance Analysis

## Testing

I ran `performance.sql` on the school PostgreSQL server. It created a temporary table with **200,000 rows** by repeating the 200 sample card copies 1,000 times with new IDs. The larger dataset makes index effects easier to observe.

I ran two queries once before creating indexes and once afterward using `EXPLAIN (ANALYZE, BUFFERS)`. The script updated table statistics with `ANALYZE` before each comparison stage. The final `ROLLBACK` removed the temporary test work; the application's data and indexes stayed unchanged.

## Queries and indexes

- **Q1 — A collector's copies:** Find copies owned by collector 2, ordered by copy ID. The index starts with `owner_id` so PostgreSQL can locate that collector's copies.
- **Q2 — Available copies of a card:** Find copies of card 7 that are available for trade. The index includes `card_id` and `available_for_trade` to support both conditions.

These indexes were created on the temporary table:

```sql
CREATE INDEX bench_owner_card_idx
    ON bench_copy (owner_id, card_id);

CREATE INDEX bench_card_available_idx
    ON bench_copy (card_id, available_for_trade);
```

They use the same columns as the application's existing `copy_owner_card_idx` and `copy_card_available_idx` indexes. The tests measure these two lookups, not all six application reports.

## Results

Source: `performance_results.txt`

| Query | Before (ms) | After (ms) | Speedup |
|---|---:|---:|---:|
| Q1: Collector's copies | 21.817 | 10.734 | 2.03x |
| Q2: Available card copies | 19.485 | 3.413 | 5.71x |

**Speedup = before time / after time.** These are PostgreSQL execution times, excluding planning and GUI display time.

Before indexing, both plans used a **Seq Scan**, checking the table's rows. After indexing, both used a **Bitmap Index Scan** to identify matching rows and a **Bitmap Heap Scan** to retrieve them.

Q1 returned 17,000 rows and still needed a sort by copy ID. Q2 returned only 1,000 rows and showed the larger speedup.

> I tested two common lookups on a temporary dataset of 200,000 rows. Before indexing, PostgreSQL scanned the table. After creating the indexes, it used bitmap index scans. The collector lookup was about twice as fast, and the available-card lookup was about 5.7 times as fast in this run.

Indexes also require storage and maintenance when records are inserted, updated, or deleted. This was one run before and one run after, so caching and server activity can affect the times, so the measured speedups are not guaranteed for every run or dataset.
