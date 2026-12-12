-- Shows all card copies owned by the selected collector
-- Includes the player, team, league, card set, condition, and trade availability
-- Each row represents one physical card copy

-- Collection details
SELECT cc.copy_id, p.name AS player, t.name AS team, l.name AS league,
       s.name AS card_set, c.card_number, c.variant,
       cc.condition, cc.available_for_trade
FROM CardCopy cc
JOIN Card c ON c.card_id = cc.card_id
JOIN Player p ON p.player_id = c.player_id
JOIN Team t ON t.team_id = c.team_id
JOIN League l ON l.league_id = c.league_id
JOIN CardSet s ON s.set_id = c.set_id
WHERE cc.owner_id = :collector_id
ORDER BY s.name, c.card_number, cc.copy_id;