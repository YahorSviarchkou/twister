package com.twister.workflow.access;

import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Something that changed who can sign in, how, or with which roles. {@code seq} orders the events and marks what each owner has seen;
 * it is 0 until {@link AccessEvents#record} stores the event. {@code at} is for display only, as the clock may go back.
 */
public record AccessEvent(
        UUID id,
        long seq,
        AccessEventKind kind,
        UserId subject,
        UserId actor,
        Instant at,
        Optional<ModeChange> modeChange,
        Optional<RolesChange> rolesChange) {

    public AccessEvent(UUID id, long seq, AccessEventKind kind, UserId subject, UserId actor, Instant at) {
        this(id, seq, kind, subject, actor, at, Optional.empty(), Optional.empty());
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
                Optional.of(new ModeChange(from, to)),
                Optional.empty());
    }

    /** The account was created, then {@code from} is empty, or its roles changed. */
    static AccessEvent rolesChanged(
            AccessEventKind kind, UserId subject, UserId actor, Instant at, Set<Role> from, Set<Role> to) {
        return new AccessEvent(
                UUID.randomUUID(),
                0,
                kind,
                subject,
                actor,
                at,
                Optional.empty(),
                Optional.of(new RolesChange(from, to)));
    }

    public AccessEvent withSeq(long number) {
        return new AccessEvent(id, number, kind, subject, actor, at, modeChange, rolesChange);
    }

    public record ModeChange(SignInMode from, SignInMode to) {}

    public record RolesChange(Set<Role> from, Set<Role> to) {

        public RolesChange {
            from = Set.copyOf(from);
            to = Set.copyOf(to);
        }
    }
}
