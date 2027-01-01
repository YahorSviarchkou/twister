-- A work item and its parts keep the names they were added with, as they already keep the prices: a later rename in
-- the price list or the stock must not rewrite past orders. Rows stored before this take the current names, as the
-- original ones are not known any more. The repository copies the name when it inserts a row.

ALTER TABLE work_items ADD COLUMN service_name TEXT;
ALTER TABLE work_item_parts ADD COLUMN spare_name TEXT;

UPDATE work_items SET service_name = (SELECT s.name FROM service_types s WHERE s.id = work_items.service_type_id);
UPDATE work_item_parts SET spare_name = (SELECT s.name FROM spares s WHERE s.id = work_item_parts.spare_id);
