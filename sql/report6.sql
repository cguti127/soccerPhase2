-- Shows trade offers sent or received by the selected collector
-- Joins Collector twice to get the sender's and recipient's usernames
-- Shows each offer's status, dates, and number of copies from each side
-- Lists the newest offers first

-- Trade history
SELECT o.trade_id, s.username AS sender, r.username AS recipient, o.status,
       COUNT(tc.copy_id) AS total_copies,
       COUNT(CASE WHEN tc.side = 'sender' THEN 1 END) AS sender_copies,
       COUNT(CASE WHEN tc.side = 'recipient' THEN 1 END) AS recipient_copies,
       o.creation_date, o.completion_date
FROM TradeOffer o
JOIN Collector s ON s.collector_id = o.sender_id
JOIN Collector r ON r.collector_id = o.recipient_id
LEFT JOIN TradeContent tc ON tc.trade_id = o.trade_id
WHERE o.sender_id = :collector_id OR o.recipient_id = :collector_id
GROUP BY o.trade_id, s.username, r.username
ORDER BY o.creation_date DESC, o.trade_id DESC;
