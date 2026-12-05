-- Customers and their vehicles. Ids are UUIDs as text, assigned by the domain (tw-docs/adr/0009).
-- The version counts the writes; Hibernate starts it at 0.
CREATE TABLE customers (
    id         TEXT    NOT NULL PRIMARY KEY,
    surname    TEXT    NOT NULL,
    name       TEXT    NOT NULL,
    patronymic TEXT    NOT NULL,
    phone      TEXT,
    email      TEXT,
    created_at TEXT    NOT NULL,
    created_by TEXT    NOT NULL,
    updated_at TEXT,
    updated_by TEXT,
    version    INTEGER NOT NULL CHECK (version >= 0)
) STRICT;

CREATE TABLE vehicles (
    id          TEXT    NOT NULL PRIMARY KEY,
    owner_id    TEXT    NOT NULL REFERENCES customers (id),
    -- TODO(tw-40): a name unique among all vehicles comes from the old catalogue; decide what identifies a vehicle.
    name        TEXT    NOT NULL UNIQUE,
    description TEXT,
    model       TEXT,
    issue_year  INTEGER,
    type_id     INTEGER REFERENCES vehicle_types (id),
    brand_id    INTEGER REFERENCES vehicle_brands (id),
    country_id  INTEGER REFERENCES countries (id),
    sku         TEXT,
    url         TEXT,
    created_at  TEXT    NOT NULL,
    created_by  TEXT    NOT NULL,
    updated_at  TEXT,
    updated_by  TEXT,
    version     INTEGER NOT NULL CHECK (version >= 0)
) STRICT;

CREATE INDEX vehicles_owner_idx ON vehicles (owner_id);
CREATE INDEX vehicles_type_idx ON vehicles (type_id);
CREATE INDEX vehicles_brand_idx ON vehicles (brand_id);
CREATE INDEX vehicles_country_idx ON vehicles (country_id);
