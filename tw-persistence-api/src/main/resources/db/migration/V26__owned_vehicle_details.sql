-- A vehicle belongs to a customer, so the fields of the old catalogue go: two customers may both have a "Blue Merida",
-- and what tells a vehicle apart is its serial or frame number and its colour (TW-40). SQLite cannot drop a UNIQUE
-- constraint in place, so the table is rebuilt with the same rows. Nothing refers to it by a foreign key.
--
-- No form of the app ever wrote sku, url or country, but a file changed by hand may have them. The number becomes the
-- serial number, which is what the sample data kept there, and the other two go into the note: nothing is lost.
CREATE TABLE vehicles_before_v26 AS SELECT * FROM vehicles;

DROP TABLE vehicles;

CREATE TABLE vehicles (
    id            TEXT    NOT NULL PRIMARY KEY,
    owner_id      TEXT    NOT NULL REFERENCES customers (id),
    name          TEXT    NOT NULL,
    description   TEXT,
    model         TEXT,
    issue_year    INTEGER,
    type_id       INTEGER REFERENCES vehicle_types (id),
    brand_id      INTEGER REFERENCES vehicle_brands (id),
    serial_number TEXT,
    colour        TEXT,
    created_at    TEXT    NOT NULL,
    created_by    TEXT    NOT NULL,
    updated_at    TEXT,
    updated_by    TEXT,
    version       INTEGER NOT NULL CHECK (version >= 0)
) STRICT;

-- concat_ws skips what is NULL.
INSERT INTO vehicles (id, owner_id, name, description, model, issue_year, type_id, brand_id, serial_number, created_at,
                      created_by, updated_at, updated_by, version)
SELECT v.id, v.owner_id, v.name,
       nullif(concat_ws('; ', nullif(v.description, ''), nullif(c.name, ''), nullif(v.url, '')), ''),
       v.model, v.issue_year, v.type_id, v.brand_id, nullif(trim(v.sku), ''), v.created_at, v.created_by, v.updated_at,
       v.updated_by, v.version
FROM vehicles_before_v26 v LEFT JOIN countries c ON c.id = v.country_id;

DROP TABLE vehicles_before_v26;

CREATE INDEX vehicles_owner_idx ON vehicles (owner_id);
CREATE INDEX vehicles_type_idx ON vehicles (type_id);
CREATE INDEX vehicles_brand_idx ON vehicles (brand_id);
