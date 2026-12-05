-- The patronymic becomes optional: not every customer has one or wants to give it. SQLite cannot drop a NOT NULL
-- constraint in place, so the table is rebuilt with the same rows.
--
-- Flyway runs a migration in a transaction, where PRAGMA foreign_keys cannot be switched off, and renaming a parent
-- table would point the foreign keys of vehicles and repair_orders at the old name. So the rows are set aside, the
-- table is dropped and created again under its own name, and the rows go back. The drop leaves vehicles and orders
-- without their customer for a moment; deferred foreign keys count that, the rows going back count it down again, and
-- the commit checks that nothing is left over. The pragma ends with the transaction.
PRAGMA defer_foreign_keys = ON;

CREATE TABLE customers_before_v7 AS SELECT * FROM customers;

DROP TABLE customers;

CREATE TABLE customers (
    id         TEXT    NOT NULL PRIMARY KEY,
    surname    TEXT    NOT NULL,
    name       TEXT    NOT NULL,
    patronymic TEXT,
    phone      TEXT,
    email      TEXT,
    created_at TEXT    NOT NULL,
    created_by TEXT    NOT NULL,
    updated_at TEXT,
    updated_by TEXT,
    version    INTEGER NOT NULL CHECK (version >= 0)
) STRICT;

INSERT INTO customers (id, surname, name, patronymic, phone, email, created_at, created_by, updated_at, updated_by,
                       version)
SELECT id, surname, name, patronymic, phone, email, created_at, created_by, updated_at, updated_by, version
FROM customers_before_v7;

DROP TABLE customers_before_v7;
