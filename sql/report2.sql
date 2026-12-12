-- Shows the collector's progress toward completing each card set
-- Compares the number of different cards owned with the total cards in the set
-- Calculates the completion percentage. Duplicate copies count only once

-- Set completion progress
SELECT s.set_id, s.name,
       COUNT(DISTINCT c.card_id) AS cards_in_set,
       COUNT(DISTINCT cc.card_id) AS cards_owned,
       ROUND(100.0 * COUNT(DISTINCT cc.card_id)
             / NULLIF(COUNT(DISTINCT c.card_id), 0), 1) AS percent_complete
FROM CardSet s
JOIN Card c ON c.set_id = s.set_id
LEFT JOIN CardCopy cc ON cc.card_id = c.card_id
                    AND cc.owner_id = :collector_id
GROUP BY s.set_id, s.name
ORDER BY percent_complete DESC, s.set_id;
