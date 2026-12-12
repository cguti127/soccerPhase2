-- Shows the card sets that the collector has fully completed
-- Checks that there are no cards in the set missing from their collection
-- Excludes empty sets that have no cards

-- Fully collected sets
SELECT s.set_id, s.name, s.publisher, s.season
FROM CardSet s
WHERE EXISTS (
    SELECT 1
    FROM Card c
    WHERE c.set_id = s.set_id
)
AND NOT EXISTS (
    SELECT 1
    FROM Card c
    WHERE c.set_id = s.set_id
      AND NOT EXISTS (
          SELECT 1
          FROM CardCopy cc
          WHERE cc.card_id = c.card_id
            AND cc.owner_id = :collector_id
      )
)
ORDER BY s.set_id;
