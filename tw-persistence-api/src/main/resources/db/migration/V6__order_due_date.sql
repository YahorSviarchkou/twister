-- The planned due date of a repair order: the day the vehicle is promised back, a calendar day of the workshop
-- stored as ISO text yyyy-MM-dd. SQLite adds a NOT NULL column only with a constant default. The adapter always
-- writes the date; the default is a placeholder before any intake day, so an order that kept it fails on loading.

ALTER TABLE repair_orders ADD COLUMN due_date TEXT NOT NULL DEFAULT '0001-01-01'
    CHECK (due_date GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' AND date(due_date) IS due_date);

-- Orders taken in before due dates existed are due on their intake day, as a UTC date like the stored times.
UPDATE repair_orders
SET due_date = (SELECT substr(changed_at, 1, 10)
                FROM order_status_changes
                WHERE order_id = repair_orders.id AND position = 0)
WHERE id IN (SELECT order_id FROM order_status_changes WHERE position = 0);
