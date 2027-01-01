-- Who saved the workshop last and when, like updated_by and updated_at of the customers and the price list: the id of
-- the staff account, or SYSTEM when nobody was signed in. NULL until the next save: earlier authors are unknown.
ALTER TABLE workshop_settings ADD COLUMN changed_by TEXT;
ALTER TABLE workshop_settings ADD COLUMN changed_at TEXT;
