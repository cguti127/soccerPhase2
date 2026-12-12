-- Ranks collectors by how many physical card copies they own
-- Collectors with the same number of copies receive the same rank
-- Also shows their number of different cards and includes collectors with no copies

-- Collector ranking
SELECT DENSE_RANK() OVER (ORDER BY COUNT(cc.copy_id) DESC) AS collection_rank,
       co.collector_id, co.username,
       COUNT(cc.copy_id) AS total_copies,
       COUNT(DISTINCT cc.card_id) AS distinct_cards
FROM Collector co
LEFT JOIN CardCopy cc ON cc.owner_id = co.collector_id
GROUP BY co.collector_id, co.username
ORDER BY total_copies DESC, co.collector_id;
