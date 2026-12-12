package com.twister.workflow.access;

import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Something that changed how an owner signs in. {@code seq} orders the events and marks what each owner has seen;
 * it is 0 until {@link AccessEvents#record} stores the event. {@code at} is for display only, as the clock may go back.
 */
public record AccessEvent(
        UUID id,
        long seq,
        AccessEventKind kind,
        UserId subject,
        UserId actor,
        Instant at,
        Optional<ModeChange> modeChange) {

    public AccessEvent(UUID id, long seq, AccessEventKind kind, UserId subject, UserId actor, Instant at) {
        this(id, seq, kind, subject, actor, at, Optional.empty());
    }

    AccessEvent(AccessEventKind kind, UserId subject, UserId actor, Instant at) {
        this(UUID.randomUUID(), 0, kind, subject, actor, at);
    }

    static AccessEvent signInModeChanged(UserId owner, Instant at, SignInMode from, SignInMode to) {
        return new AccessEvent(
                UUID.randomUUID(),
                0,
                AccessEventKind.SIGN_IN_MODE_CHANGED,
                owner,
                owner,
                at,
                Optional.of(new ModeChange(from, to)));
    }

    public AccessEvent withSeq(long number) {
        return new AccessEvent(id, number, kind, subject, actor, at, modeChange);
    }

    public record ModeChange(SignInMode from, SignInMode to) {}
}
