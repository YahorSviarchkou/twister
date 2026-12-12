package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.UUID;

/**
 * Something that changed how an owner signs in. {@code seq} orders the events and marks what each owner has seen;
 * it is 0 until {@link AccessEvents#record} stores the event. {@code at} is for display only, as the clock may go back.
 */
public record AccessEvent(UUID id, long seq, AccessEventKind kind, UserId subject, UserId actor, Instant at) {

    AccessEvent(AccessEventKind kind, UserId subject, UserId actor, Instant at) {
        this(UUID.randomUUID(), 0, kind, subject, actor, at);
    }

    public AccessEvent withSeq(long number) {
        return new AccessEvent(id, number, kind, subject, actor, at);
    }
}
