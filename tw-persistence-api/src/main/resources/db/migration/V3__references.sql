-- Reference data: price lists and catalogues the orders and vehicles point to (tw-docs/adr/0009).
-- Timestamps are ISO-8601 text in UTC, money is integer minor units. Reference rows have no version:
-- they are not aggregates.
CREATE TABLE countries (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL UNIQUE,
    description TEXT,
    created_at  TEXT    NOT NULL,
    created_by  TEXT    NOT NULL,
    updated_at  TEXT,
    updated_by  TEXT
) STRICT;

CREATE TABLE spare_brands (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL UNIQUE,
    description TEXT,
    created_at  TEXT    NOT NULL,
    created_by  TEXT    NOT NULL,
    updated_at  TEXT,
    updated_by  TEXT
) STRICT;

CREATE TABLE spare_types (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL UNIQUE,
    description TEXT,
    created_at  TEXT    NOT NULL,
    created_by  TEXT    NOT NULL,
    updated_at  TEXT,
    updated_by  TEXT
) STRICT;

CREATE TABLE vehicle_types (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL UNIQUE,
    description TEXT,
    created_at  TEXT    NOT NULL,
    created_by  TEXT    NOT NULL,
    updated_at  TEXT,
    updated_by  TEXT
) STRICT;

CREATE TABLE vehicle_brands (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL UNIQUE,
    description TEXT,
    created_at  TEXT    NOT NULL,
    created_by  TEXT    NOT NULL,
    updated_at  TEXT,
    updated_by  TEXT
) STRICT;

CREATE TABLE service_types (
    id          INTEGER PRIMARY KEY,
    name        TEXT    NOT NULL UNIQUE,
    description TEXT,
    price       INTEGER CHECK (price >= 0),
    created_at  TEXT    NOT NULL,
    created_by  TEXT    NOT NULL,
    updated_at  TEXT,
    updated_by  TEXT
) STRICT;

CREATE TABLE spares (
    id                 INTEGER PRIMARY KEY,
    name               TEXT    NOT NULL UNIQUE,
    description        TEXT,
    model              TEXT,
    issue_year         INTEGER,
    type_id            INTEGER REFERENCES spare_types (id),
    brand_id           INTEGER REFERENCES spare_brands (id),
    country_id         INTEGER REFERENCES countries (id),
    sku                TEXT,
    url                TEXT,
    material           TEXT,
    warehouse_quantity INTEGER CHECK (warehouse_quantity >= 0),
    price              INTEGER CHECK (price >= 0),
    created_at         TEXT    NOT NULL,
    created_by         TEXT    NOT NULL,
    updated_at         TEXT,
    updated_by         TEXT
) STRICT;

CREATE INDEX spares_type_idx ON spares (type_id);
CREATE INDEX spares_brand_idx ON spares (brand_id);
CREATE INDEX spares_country_idx ON spares (country_id);
