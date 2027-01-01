-- The activity log also keeps when the customer was told that the vehicle is ready: the channel in new_value. The table is
-- rebuilt, as SQLite cannot change a CHECK; nothing refers to it.

CREATE TABLE order_activities_new (
    order_id   TEXT    NOT NULL REFERENCES repair_orders (id),
    position   INTEGER NOT NULL CHECK (position >= 0),
    kind       TEXT    NOT NULL CHECK (kind IN ('DUE_DATE_MOVED', 'DIAGNOSIS_REPLACED', 'CUSTOMER_TOLD')),
    old_value  TEXT,
    new_value  TEXT,
    old_fee    INTEGER CHECK (old_fee >= 0),
    old_by     TEXT REFERENCES user_accounts (id),
    old_at     TEXT,
    changed_by TEXT    NOT NULL REFERENCES user_accounts (id),
    changed_at TEXT    NOT NULL,
    PRIMARY KEY (order_id, position),
    CHECK (kind <> 'DUE_DATE_MOVED'
        OR (old_value IS NOT NULL AND new_value IS NOT NULL
            AND old_value GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' AND date(old_value) IS old_value
            AND new_value GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' AND date(new_value) IS new_value)),
    CHECK (kind <> 'DIAGNOSIS_REPLACED'
        OR (old_value IS NOT NULL AND old_fee IS NOT NULL AND old_by IS NOT NULL AND old_at IS NOT NULL)),
    CHECK (kind <> 'CUSTOMER_TOLD' OR (new_value IS NOT NULL AND new_value IN ('PHONE', 'MESSENGER')))
) STRICT;

INSERT INTO order_activities_new (order_id, position, kind, old_value, new_value, old_fee, old_by, old_at, changed_by,
                                  changed_at)
SELECT order_id, position, kind, old_value, new_value, old_fee, old_by, old_at, changed_by, changed_at
FROM order_activities;

DROP TABLE order_activities;
ALTER TABLE order_activities_new RENAME TO order_activities;
