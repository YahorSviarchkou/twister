-- Repair orders with their work items, part lines and status histories, saved whole from the snapshot of the
-- aggregate (tw-docs/adr/0005, 0009). Children only grow: histories are appended, items and part lines never change.
-- The vehicle is an opaque subject id without a foreign key, so order tables know nothing about vehicles.

CREATE TABLE order_number_sequences (
    order_year    INTEGER NOT NULL PRIMARY KEY,
    last_sequence INTEGER NOT NULL CHECK (last_sequence >= 1)
) STRICT;

CREATE TABLE repair_orders (
    id                   TEXT    NOT NULL PRIMARY KEY,
    number_year          INTEGER NOT NULL,
    number_sequence      INTEGER NOT NULL CHECK (number_sequence >= 1),
    customer_id          TEXT    NOT NULL REFERENCES customers (id),
    subject_id           TEXT    NOT NULL,
    complaint            TEXT    NOT NULL,
    -- A copy of the last history entry, for lists and the board.
    status               TEXT    NOT NULL CHECK (status IN ('ACCEPTED', 'DIAGNOSIS', 'APPROVAL', 'IN_PROGRESS',
                                                          'WAITING_FOR_PARTS', 'READY', 'HANDED_OVER', 'CANCELLED')),
    diagnosis_findings   TEXT,
    diagnosis_fee        INTEGER CHECK (diagnosis_fee >= 0),
    diagnosed_by         TEXT    REFERENCES user_accounts (id),
    diagnosed_at         TEXT,
    approval_channel     TEXT    CHECK (approval_channel IN ('IN_PERSON', 'PHONE', 'MESSENGER', 'AUTOMATIC')),
    -- Who approved for the customer; NULL for an automatic approval.
    approved_by          TEXT,
    approval_total       INTEGER CHECK (approval_total >= 0),
    approval_recorded_by TEXT    REFERENCES user_accounts (id),
    approved_at          TEXT,
    version              INTEGER NOT NULL CHECK (version >= 1),
    UNIQUE (number_year, number_sequence),
    CHECK ((diagnosis_findings IS NULL) = (diagnosis_fee IS NULL)
       AND (diagnosis_fee IS NULL) = (diagnosed_by IS NULL)
       AND (diagnosed_by IS NULL) = (diagnosed_at IS NULL)),
    CHECK ((approval_channel IS NULL) = (approval_total IS NULL)
       AND (approval_total IS NULL) = (approval_recorded_by IS NULL)
       AND (approval_recorded_by IS NULL) = (approved_at IS NULL))
) STRICT;

CREATE INDEX repair_orders_customer_idx ON repair_orders (customer_id);
CREATE INDEX repair_orders_subject_idx ON repair_orders (subject_id);
CREATE INDEX repair_orders_status_idx ON repair_orders (status);

CREATE TABLE order_status_changes (
    order_id    TEXT    NOT NULL REFERENCES repair_orders (id),
    position    INTEGER NOT NULL CHECK (position >= 0),
    from_status TEXT    CHECK (from_status IN ('ACCEPTED', 'DIAGNOSIS', 'APPROVAL', 'IN_PROGRESS',
                                               'WAITING_FOR_PARTS', 'READY', 'HANDED_OVER', 'CANCELLED')),
    to_status   TEXT    NOT NULL CHECK (to_status IN ('ACCEPTED', 'DIAGNOSIS', 'APPROVAL', 'IN_PROGRESS',
                                                      'WAITING_FOR_PARTS', 'READY', 'HANDED_OVER', 'CANCELLED')),
    changed_by  TEXT    NOT NULL REFERENCES user_accounts (id),
    changed_at  TEXT    NOT NULL,
    note        TEXT,
    PRIMARY KEY (order_id, position)
) STRICT;

CREATE TABLE work_items (
    id              TEXT    NOT NULL PRIMARY KEY,
    order_id        TEXT    NOT NULL REFERENCES repair_orders (id),
    position        INTEGER NOT NULL CHECK (position >= 0),
    service_type_id INTEGER NOT NULL REFERENCES service_types (id),
    labour          INTEGER NOT NULL CHECK (labour >= 0),
    UNIQUE (order_id, position)
) STRICT;

CREATE INDEX work_items_service_type_idx ON work_items (service_type_id);

CREATE TABLE work_item_parts (
    work_item_id TEXT    NOT NULL REFERENCES work_items (id),
    position     INTEGER NOT NULL CHECK (position >= 0),
    spare_id     INTEGER NOT NULL REFERENCES spares (id),
    quantity     INTEGER NOT NULL CHECK (quantity >= 1),
    unit_price   INTEGER NOT NULL CHECK (unit_price >= 0),
    PRIMARY KEY (work_item_id, position)
) STRICT;

CREATE INDEX work_item_parts_spare_idx ON work_item_parts (spare_id);

CREATE TABLE work_item_status_changes (
    work_item_id TEXT    NOT NULL REFERENCES work_items (id),
    position     INTEGER NOT NULL CHECK (position >= 0),
    from_status  TEXT    CHECK (from_status IN ('CREATED', 'WAITING_FOR_PARTS', 'IN_PROGRESS', 'DONE', 'CANCELLED')),
    to_status    TEXT    NOT NULL CHECK (to_status IN ('CREATED', 'WAITING_FOR_PARTS', 'IN_PROGRESS', 'DONE',
                                                       'CANCELLED')),
    changed_by   TEXT    NOT NULL REFERENCES user_accounts (id),
    changed_at   TEXT    NOT NULL,
    note         TEXT,
    PRIMARY KEY (work_item_id, position)
) STRICT;
