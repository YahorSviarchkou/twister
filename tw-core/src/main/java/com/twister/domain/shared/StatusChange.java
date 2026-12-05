package com.twister.domain.shared;

import com.twister.domain.access.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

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
    }

    public static <S> StatusChange<S> initial(S to, UserId by, Instant at) {
        return new StatusChange<>(null, to, by, at, null);
    }

    /**
     * Returns an unmodifiable copy of a restored history after checking that it starts with an initial entry and that
     * every entry continues from the previous one.
     */
    public static <S> List<StatusChange<S>> requireChain(List<StatusChange<S>> history) {
        if (history.isEmpty() || history.getFirst().from() != null) {
            throw new DomainException("history.broken");
        }
        for (int i = 1; i < history.size(); i++) {
            if (!Objects.equals(history.get(i).from(), history.get(i - 1).to())) {
                throw new DomainException("history.broken", i);
            }
        }
        return List.copyOf(history);
    }
}
