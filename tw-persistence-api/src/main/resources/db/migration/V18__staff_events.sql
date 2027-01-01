-- Every change of a staff account is recorded, not only those of owners. The kinds are in a CHECK, which SQLite cannot
-- alter, so the table is built anew. The roles are names joined with commas; '' means none, as before an account was
-- created.

CREATE TABLE access_events_v18 (
    id         TEXT    NOT NULL PRIMARY KEY,
    seq        INTEGER NOT NULL UNIQUE CHECK (seq > 0),
    kind       TEXT    NOT NULL CHECK (kind IN (
        'RECOVERED_WITH_CODE', 'RECOVERY_CODE_ISSUED', 'OWNER_PIN_RESET', 'SIGN_IN_MODE_CHANGED',
        'USER_CREATED', 'USER_ROLES_CHANGED', 'USER_DEACTIVATED', 'USER_REACTIVATED', 'USER_PIN_RESET'
    )),
    subject_id TEXT NOT NULL REFERENCES user_accounts (id),
    actor_id   TEXT NOT NULL REFERENCES user_accounts (id),
    at         TEXT NOT NULL,
    mode_from  TEXT CHECK (mode_from IN ('PIN', 'NAME_PICK')),
    mode_to    TEXT CHECK (mode_to IN ('PIN', 'NAME_PICK')),
    roles_from TEXT,
    roles_to   TEXT,
    CHECK (
        (kind = 'SIGN_IN_MODE_CHANGED' AND mode_from IS NOT NULL AND mode_to IS NOT NULL AND mode_from <> mode_to)
        OR (kind <> 'SIGN_IN_MODE_CHANGED' AND mode_from IS NULL AND mode_to IS NULL)
    ),
    CHECK (
        (kind IN ('USER_CREATED', 'USER_ROLES_CHANGED')) = (roles_from IS NOT NULL)
        AND (roles_from IS NULL) = (roles_to IS NULL)
    )
) STRICT;

INSERT INTO access_events_v18 (id, seq, kind, subject_id, actor_id, at, mode_from, mode_to)
SELECT id, seq, kind, subject_id, actor_id, at, mode_from, mode_to FROM access_events;

DROP TABLE access_events;
ALTER TABLE access_events_v18 RENAME TO access_events;
