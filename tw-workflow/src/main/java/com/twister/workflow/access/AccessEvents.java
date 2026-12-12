package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AccessEvents {

    void record(AccessEvent event);

    /** Events strictly after this point, oldest first. */
    List<AccessEvent> since(Instant instant);

    Optional<AccessEvent> latest(UserId subject, AccessEventKind kind);

    Optional<Instant> seenUntil(UserId owner);

    /** Advances the owner's read position, including when acknowledgments arrive out of order. */
    void markSeen(UserId owner, Instant until);
}
