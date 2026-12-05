package com.twister.domain.shared.fsm;

import java.util.Optional;
import java.util.function.Predicate;

/** A condition on the aggregate that may block a transition; it returns the i18n key of the reason. */
@FunctionalInterface
public interface Guard<T> {

    Optional<String> violation(T target);

    static <T> Guard<T> always() {
        return target -> Optional.empty();
    }

    static <T> Guard<T> require(Predicate<? super T> condition, String reasonKey) {
        return target -> condition.test(target) ? Optional.empty() : Optional.of(reasonKey);
    }

    /** Checks this guard first and {@code next} only when this one passes. */
    default Guard<T> and(Guard<T> next) {
        return target -> violation(target).or(() -> next.violation(target));
    }
}
