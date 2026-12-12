package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.util.List;
import java.util.Optional;

/** The access log and how far each owner has read it, by sequence number. */
public interface AccessEvents {

    /** Stores the event under a sequence number larger than any stored before; returns it with that number. */
    AccessEvent record(AccessEvent event);

    /** Events with a larger sequence number, in sequence order. */
    List<AccessEvent> after(long seq);

    Optional<AccessEvent> latest(UserId subject, AccessEventKind kind);

    /** The sequence number of the newest event, 0 while there is none. */
    long lastSeq();

    /** The newest sequence number the owner has seen; empty for an owner who never got a read position. */
    Optional<Long> seenUpTo(UserId owner);

    /** Advances the owner's read position, including when acknowledgments arrive out of order. */
    void markSeen(UserId owner, long seq);
}
