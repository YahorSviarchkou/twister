package com.twister.workflow.access;

import com.twister.domain.access.UserId;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wrong PINs per person: five in a row lock that person for a minute (tw-docs/adr/0010). Kept in memory only, so a
 * restart forgets them; the lock slows down guessing at the keypad, it does not protect the database file.
 */
public class SignInAttempts {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK = Duration.ofMinutes(1);

    private final Clock clock;
    private final Map<UserId, Failures> failures = new ConcurrentHashMap<>();

    public SignInAttempts(Clock clock) {
        this.clock = clock;
    }

    /** Until when the person cannot sign in, if they are locked now. */
    public Optional<Instant> lockedUntil(UserId user) {
        Failures current = failures.get(user);
        Instant now = clock.instant();
        return current == null || current.lockedUntil() == null || !now.isBefore(current.lockedUntil())
                ? Optional.empty()
                : Optional.of(current.lockedUntil());
    }

    /**
     * Counts a wrong PIN.
     *
     * @return until when the person is locked, if this failure locked them
     */
    public Optional<Instant> failed(UserId user) {
        Instant now = clock.instant();
        Failures updated = failures.compute(user, (id, current) -> {
            // A lock that has run out starts a new count.
            int count = current == null || current.lockedUntil() != null ? 1 : current.count() + 1;
            return count >= MAX_FAILURES ? new Failures(count, now.plus(LOCK)) : new Failures(count, null);
        });
        return Optional.ofNullable(updated.lockedUntil());
    }

    /** Forgets the wrong PINs of a person who has just signed in. */
    public void succeeded(UserId user) {
        failures.remove(user);
    }

    private record Failures(int count, Instant lockedUntil) {}
}
