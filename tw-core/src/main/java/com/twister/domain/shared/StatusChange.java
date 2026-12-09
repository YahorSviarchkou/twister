package com.twister.domain.shared;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * One entry of a status history. The current status of an aggregate is the {@code to} of its last entry.
 *
 * @param from the previous status, {@code null} for the first entry
 * @param note free text, for example the reason of a cancellation
 */
public record StatusChange<S>(S from, S to, UserId by, Instant at, String note) {

    public StatusChange {
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
        if (to.equals(from)) {
            throw new DomainException("history.broken", to);
        }
    }

    public static <S> StatusChange<S> initial(S to, UserId by, Instant at) {
        return new StatusChange<>(null, to, by, at, null);
    }

    /**
     * Returns an unmodifiable copy of a restored history after checking that the state machine could have produced
     * it: it starts with {@code initial}, every entry continues from the previous one, and every step is allowed.
     *
     * @param allowedStep whether some transition leads from the first status to the second, ignoring guards
     */
    public static <S> List<StatusChange<S>> requireChain(
            List<StatusChange<S>> history, S initial, BiPredicate<? super S, ? super S> allowedStep) {
        return requireChain(history, Set.of(initial), allowedStep);
    }

    public static <S> List<StatusChange<S>> requireChain(
            List<StatusChange<S>> history, Set<S> initialStatuses, BiPredicate<? super S, ? super S> allowedStep) {
        if (history.isEmpty()
                || history.getFirst().from() != null
                || !initialStatuses.contains(history.getFirst().to())) {
            throw new DomainException("history.broken", 0);
        }
        for (int i = 1; i < history.size(); i++) {
            StatusChange<S> change = history.get(i);
            if (!Objects.equals(change.from(), history.get(i - 1).to())
                    || !allowedStep.test(change.from(), change.to())) {
                throw new DomainException("history.broken", i);
            }
        }
        return List.copyOf(history);
    }
}
