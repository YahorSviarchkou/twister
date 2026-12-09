-- Order activities are appended from the aggregate snapshot alongside its status history. A due date move stores
-- both dates as ISO text yyyy-MM-dd. Existing orders start with an empty activity log because past moves were lost.

CREATE TABLE order_activities (
    order_id   TEXT    NOT NULL REFERENCES repair_orders (id),
    position   INTEGER NOT NULL CHECK (position >= 0),
    kind       TEXT    NOT NULL CHECK (kind IN ('DUE_DATE_MOVED')),
    old_value  TEXT,
    new_value  TEXT,
    changed_by TEXT    NOT NULL REFERENCES user_accounts (id),
    changed_at TEXT    NOT NULL,
    PRIMARY KEY (order_id, position),
    CHECK (kind <> 'DUE_DATE_MOVED'
        OR (old_value IS NOT NULL AND new_value IS NOT NULL
            AND old_value GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' AND date(old_value) IS old_value
            AND new_value GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' AND date(new_value) IS new_value))
) STRICT;
