-- Owners from before V12 have no read position, so they would never see access notices. They start after the newest
-- event stored now, as anyone who becomes an owner later does.
INSERT INTO access_notice_reads (user_id, seen_seq)
SELECT a.id, (SELECT COALESCE(MAX(seq), 0) FROM access_events)
FROM user_accounts a
WHERE a.active = 1
  AND EXISTS (SELECT 1 FROM user_account_roles r WHERE r.user_id = a.id AND r.role = 'OWNER')
  AND NOT EXISTS (SELECT 1 FROM access_notice_reads n WHERE n.user_id = a.id);
