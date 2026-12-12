CREATE TABLE access_settings (
    id           INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
    sign_in_mode TEXT    NOT NULL CHECK (sign_in_mode IN ('PIN', 'NAME_PICK')),
    version      INTEGER NOT NULL
) STRICT;

ALTER TABLE user_accounts ADD COLUMN pin_set INTEGER NOT NULL DEFAULT 1 CHECK (pin_set IN (0, 1));

CREATE TABLE access_events_v14 (
    id         TEXT    NOT NULL PRIMARY KEY,
    seq        INTEGER NOT NULL UNIQUE CHECK (seq > 0),
    kind       TEXT    NOT NULL CHECK (kind IN (
        'RECOVERED_WITH_CODE', 'RECOVERY_CODE_ISSUED', 'OWNER_PIN_RESET', 'SIGN_IN_MODE_CHANGED'
    )),
    subject_id TEXT NOT NULL REFERENCES user_accounts (id),
    actor_id   TEXT NOT NULL REFERENCES user_accounts (id),
    at         TEXT NOT NULL,
    mode_from  TEXT CHECK (mode_from IN ('PIN', 'NAME_PICK')),
    mode_to    TEXT CHECK (mode_to IN ('PIN', 'NAME_PICK')),
    CHECK (
        (kind = 'SIGN_IN_MODE_CHANGED' AND mode_from IS NOT NULL AND mode_to IS NOT NULL AND mode_from <> mode_to)
        OR (kind <> 'SIGN_IN_MODE_CHANGED' AND mode_from IS NULL AND mode_to IS NULL)
    )
) STRICT;

INSERT INTO access_events_v14 (id, seq, kind, subject_id, actor_id, at)
SELECT id, seq, kind, subject_id, actor_id, at FROM access_events;

DROP TABLE access_events;
ALTER TABLE access_events_v14 RENAME TO access_events;
