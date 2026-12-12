-- Owners keep only the hash of their current recovery code. Existing accounts start without a code.
ALTER TABLE user_accounts ADD COLUMN recovery_code_hash TEXT;
ALTER TABLE user_accounts ADD COLUMN recovery_code_saved INTEGER NOT NULL DEFAULT 0
    CHECK (recovery_code_saved IN (0, 1));

-- Access events are read in the order of seq, which the adapter assigns increasing; owners keep the last seq they
-- saw. The time is only shown: the clock may go back. It is fixed-width UTC ISO text, like the order histories.
CREATE TABLE access_events (
    id         TEXT NOT NULL PRIMARY KEY,
    seq        INTEGER NOT NULL UNIQUE CHECK (seq > 0),
    kind       TEXT NOT NULL CHECK (kind IN ('RECOVERED_WITH_CODE', 'RECOVERY_CODE_ISSUED', 'OWNER_PIN_RESET')),
    subject_id TEXT NOT NULL REFERENCES user_accounts (id),
    actor_id   TEXT NOT NULL REFERENCES user_accounts (id),
    at         TEXT NOT NULL
) STRICT;

CREATE TABLE access_notice_reads (
    user_id    TEXT NOT NULL PRIMARY KEY REFERENCES user_accounts (id),
    seen_seq   INTEGER NOT NULL CHECK (seen_seq >= 0)
) STRICT;
