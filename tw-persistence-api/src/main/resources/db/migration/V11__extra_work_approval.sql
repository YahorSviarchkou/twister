-- Extra work found during repair (tw-docs/adr/0005): a work item added while the order is in repair waits for the
-- customer's decision as PROPOSED, and is approved back to CREATED or DECLINED. The approval is kept on the item with
-- the same columns and the same all-or-none rule as the estimate approval of repair_orders: approved_by stays outside
-- the rule, as it is NULL for an automatic approval. The item status history accepts the two new statuses.
--
-- SQLite adds a column with a CHECK on that column alone and cannot change the CHECK of a table, so both tables are
-- rebuilt with the same rows, the way V7 rebuilds customers. Flyway runs a migration in a transaction, where PRAGMA
-- foreign_keys cannot be switched off, and renaming a new table into place would be the one step that depends on
-- legacy_alter_table: so the rows are set aside, the old tables are dropped and created again under their own names,
-- and the rows go back. Every foreign key that points at work_items, from work_item_parts or from tables added on
-- other branches, keeps naming it. The drop of work_items leaves the part lines without their item for a moment;
-- deferred foreign keys count that, the items going back count it down again, and the commit checks that nothing is
-- left over. The pragma ends with the transaction.
PRAGMA defer_foreign_keys = ON;

CREATE TABLE work_items_before_v11 AS SELECT * FROM work_items;
CREATE TABLE work_item_status_changes_before_v11 AS SELECT * FROM work_item_status_changes;

-- The history goes first: it refers to the items, and nothing refers to it.
DROP TABLE work_item_status_changes;
DROP TABLE work_items;

CREATE TABLE work_items (
    id                   TEXT    NOT NULL PRIMARY KEY,
    order_id             TEXT    NOT NULL REFERENCES repair_orders (id),
    position             INTEGER NOT NULL CHECK (position >= 0),
    service_type_id      INTEGER NOT NULL REFERENCES service_types (id),
    labour               INTEGER NOT NULL CHECK (labour >= 0),
    approval_channel     TEXT    CHECK (approval_channel IN ('IN_PERSON', 'PHONE', 'MESSENGER', 'AUTOMATIC')),
    -- Who approved for the customer; NULL for an automatic approval.
    approved_by          TEXT,
    approval_total       INTEGER CHECK (approval_total >= 0),
    approval_recorded_by TEXT    REFERENCES user_accounts (id),
    approved_at          TEXT,
    UNIQUE (order_id, position),
    CHECK ((approval_channel IS NULL) = (approval_total IS NULL)
       AND (approval_total IS NULL) = (approval_recorded_by IS NULL)
       AND (approval_recorded_by IS NULL) = (approved_at IS NULL))
) STRICT;

CREATE INDEX work_items_service_type_idx ON work_items (service_type_id);

INSERT INTO work_items (id, order_id, position, service_type_id, labour)
SELECT id, order_id, position, service_type_id, labour
FROM work_items_before_v11;

CREATE TABLE work_item_status_changes (
    work_item_id TEXT    NOT NULL REFERENCES work_items (id),
    position     INTEGER NOT NULL CHECK (position >= 0),
    from_status  TEXT    CHECK (from_status IN ('CREATED', 'WAITING_FOR_PARTS', 'IN_PROGRESS', 'DONE', 'CANCELLED',
                                                'PROPOSED', 'DECLINED')),
    to_status    TEXT    NOT NULL CHECK (to_status IN ('CREATED', 'WAITING_FOR_PARTS', 'IN_PROGRESS', 'DONE',
                                                       'CANCELLED', 'PROPOSED', 'DECLINED')),
    changed_by   TEXT    NOT NULL REFERENCES user_accounts (id),
    changed_at   TEXT    NOT NULL,
    note         TEXT,
    PRIMARY KEY (work_item_id, position)
) STRICT;

INSERT INTO work_item_status_changes (work_item_id, position, from_status, to_status, changed_by, changed_at, note)
SELECT work_item_id, position, from_status, to_status, changed_by, changed_at, note
FROM work_item_status_changes_before_v11;

DROP TABLE work_item_status_changes_before_v11;
DROP TABLE work_items_before_v11;
