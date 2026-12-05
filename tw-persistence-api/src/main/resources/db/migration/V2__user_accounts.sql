-- Staff accounts and their roles, see tw-docs/adr/0010. Accounts are deactivated, never deleted.
CREATE TABLE user_accounts (
    id           TEXT    NOT NULL PRIMARY KEY,
    display_name TEXT    NOT NULL,
    pin_hash     TEXT    NOT NULL,
    active       INTEGER NOT NULL CHECK (active IN (0, 1)),
    version      INTEGER NOT NULL
) STRICT;

CREATE TABLE user_account_roles (
    user_id TEXT NOT NULL REFERENCES user_accounts (id),
    role    TEXT NOT NULL CHECK (role IN ('OWNER', 'FRONT_DESK', 'MECHANIC')),
    PRIMARY KEY (user_id, role)
) STRICT;
