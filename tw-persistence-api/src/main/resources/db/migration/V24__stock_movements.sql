-- What repairs took from the stock and put back; entries are only added. spares.warehouse_quantity stays the stock
-- now: the owner's own counts are not recorded here. Work finished before this version has no entries, so reopening
-- it puts nothing back.

CREATE TABLE stock_movements (
    id           INTEGER PRIMARY KEY,
    spare_id     INTEGER NOT NULL REFERENCES spares (id),
    work_item_id TEXT    NOT NULL REFERENCES work_items (id),
    change       INTEGER NOT NULL,
    missing      INTEGER NOT NULL CHECK (missing >= 0),
    moved_by     TEXT    NOT NULL REFERENCES user_accounts (id),
    moved_at     TEXT    NOT NULL,
    CHECK (change <> 0 OR missing > 0),
    CHECK (change <= 0 OR missing = 0)
) STRICT;

CREATE INDEX stock_movements_work_item_idx ON stock_movements (work_item_id);
CREATE INDEX stock_movements_spare_idx ON stock_movements (spare_id);
