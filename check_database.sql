\set ON_ERROR_STOP on
\pset pager off

SELECT current_database(),current_user,inet_server_addr(),inet_server_port();
SELECT 'Collector' AS table_name,COUNT(*) FROM Collector

UNION ALL SELECT 'League',COUNT(*) FROM League
UNION ALL SELECT 'Team',COUNT(*) FROM Team
UNION ALL SELECT 'Player',COUNT(*) FROM Player
UNION ALL SELECT 'CardSet',COUNT(*) FROM CardSet
UNION ALL SELECT 'Card',COUNT(*) FROM Card
UNION ALL SELECT 'CardCopy',COUNT(*) FROM CardCopy
UNION ALL SELECT 'TradeOffer',COUNT(*) FROM TradeOffer
UNION ALL SELECT 'Wishlist',COUNT(*) FROM Wishlist
UNION ALL SELECT 'TradeContent',COUNT(*) FROM TradeContent;
