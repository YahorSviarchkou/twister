-- Services and spares are edited by more than one person, so a change from an outdated copy is refused like one of a
-- customer. The version counts the writes; for a spare those of its details, as every repair moves the stock.
ALTER TABLE service_types ADD COLUMN version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0);
ALTER TABLE spares ADD COLUMN version INTEGER NOT NULL DEFAULT 0 CHECK (version >= 0);
