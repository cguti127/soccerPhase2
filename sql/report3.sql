-- Finds cards on the collector's wishlist that other collectors have available
-- Shows who owns each available copy and its condition
-- Excludes copies already owned by the selected collector

-- Available wishlist matches
SELECT c.card_id, p.name AS player, s.name AS card_set,
       c.card_number, c.variant, cc.copy_id,
       co.username AS owner, cc.condition
FROM Card c
JOIN Player p ON p.player_id = c.player_id
JOIN CardSet s ON s.set_id = c.set_id
JOIN CardCopy cc ON cc.card_id = c.card_id
JOIN Collector co ON co.collector_id = cc.owner_id
WHERE cc.available_for_trade
  AND cc.owner_id <> :collector_id
  AND EXISTS (
      SELECT 1
      FROM Wishlist w
      WHERE w.collector_id = :collector_id
        AND w.card_id = c.card_id
  )
ORDER BY c.card_id, cc.copy_id;
