-- Owners from before V12 have no read position, so they would never see access notices. They start at the time of
-- this migration. The text matches StoredInstants: SQLite gives milliseconds in UTC, padded to nine fraction digits.
INSERT INTO access_notice_reads (user_id, seen_until)
SELECT a.id, strftime('%Y-%m-%dT%H:%M:%f', 'now') || '000000Z'
FROM user_accounts a
WHERE a.active = 1
  AND EXISTS (SELECT 1 FROM user_account_roles r WHERE r.user_id = a.id AND r.role = 'OWNER')
  AND NOT EXISTS (SELECT 1 FROM access_notice_reads n WHERE n.user_id = a.id);
