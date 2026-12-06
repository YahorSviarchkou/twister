-- The workshop's own details for printed documents and its print settings, kept once per installation: the table
-- holds at most one row, id 1, written when the owner first saves the details. No row means the workshop is not set
-- up yet. The domain limits the lengths; optional texts are NULL when not given, never blank.
CREATE TABLE workshop_settings (
    id           INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
    name         TEXT    NOT NULL CHECK (length(trim(name)) > 0),
    address      TEXT,
    phone        TEXT,
    email        TEXT,
    website      TEXT,
    tax_id       TEXT,
    intake_terms TEXT,
    paper_format TEXT    NOT NULL CHECK (paper_format IN ('A4', 'ROLL_80')),
    version      INTEGER NOT NULL CHECK (version > 0)
) STRICT;
