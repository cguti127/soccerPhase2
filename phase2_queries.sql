\set ON_ERROR_STOP on
\pset pager off
-- Change this ID to examine another collector. Collector 1 owns a complete set.
\set collector_id 1
\echo Q1: Collection details
\ir sql/report1.sql
\echo Q2: Set completion progress
\ir sql/report2.sql
\echo Q3: Available wishlist matches
\ir sql/report3.sql
\echo Q4: Fully collected sets
\ir sql/report4.sql
\echo Q5: Collector ranking
\ir sql/report5.sql
\echo Q6: Trade history
\ir sql/report6.sql
