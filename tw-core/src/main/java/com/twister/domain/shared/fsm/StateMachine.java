package com.twister.domain.shared.fsm;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Table-driven state machine with guards. It is immutable and shared by all aggregates of one kind; the current state
 * lives in the aggregate, which also decides which actions the UI offers ({@link #available}).
 *
 * @param <S> state
 * @param <A> action that requests a transition
 * @param <T> aggregate the guards inspect
 */
public final class StateMachine<S extends Enum<S>, A extends Enum<A>, T> {

    private final Map<S, Map<A, Rule<S, T>>> rules;

    private StateMachine(Map<S, Map<A, Rule<S, T>>> rules) {
        this.rules = rules;
    }

    public static <S extends Enum<S>, A extends Enum<A>, T> Builder<S, A, T> builder(Class<S> states) {
        return new Builder<>(states);
    }

    /**
     * Returns the state after {@code action}.
     *
     * @throws IllegalTransitionException when the table has no such transition from {@code current}
     * @throws GuardViolationException when a guard blocks it
     */
    public S fire(T target, S current, A action) {
        Rule<S, T> rule = rule(current, action).orElseThrow(() -> new IllegalTransitionException(current, action));
        rule.guard().violation(target).ifPresent(reason -> {
            throw new GuardViolationException(action, reason);
        });
        return rule.to();
    }

    /** Actions that would succeed now, in the declaration order of the action enum. */
    public Set<A> available(T target, S current) {
        Set<A> actions = new LinkedHashSet<>();
        rules.getOrDefault(current, Map.of()).forEach((action, rule) -> {
            if (rule.guard().violation(target).isEmpty()) {
                actions.add(action);
            }
        });
        return Collections.unmodifiableSet(actions);
    }

    /** The target of a transition, ignoring guards; lets tests compare the table with the diagram. */
    public Optional<S> target(S from, A action) {
        return rule(from, action).map(Rule::to);
    }

    /** Whether some action leads from {@code from} to {@code to}, ignoring guards; checks a stored history. */
    public boolean leadsTo(S from, S to) {
        return rules.getOrDefault(from, Map.of()).values().stream().anyMatch(rule -> rule.to() == to);
    }

    private Optional<Rule<S, T>> rule(S from, A action) {
        return Optional.ofNullable(rules.get(from)).map(byAction -> byAction.get(action));
    }

    private record Rule<S, T>(S to, Guard<T> guard) {}

    /** Collects transitions; {@link #guard} applies to the transitions added by the last {@code to}. */
    public static final class Builder<S extends Enum<S>, A extends Enum<A>, T> {

        private final Map<S, Map<A, Rule<S, T>>> rules;
        private final List<S> lastFrom = new ArrayList<>();
        private A lastAction;

        private Builder(Class<S> states) {
            this.rules = new EnumMap<>(states);
        }

        public Target on(S from, A action) {
            return new Target(List.of(from), action);
        }

        public Target onAnyOf(Set<S> from, A action) {
            return new Target(List.copyOf(from), action);
        }

        public Builder<S, A, T> guard(Guard<T> guard) {
            if (lastFrom.isEmpty()) {
                throw new IllegalStateException("guard() must follow on(...).to(...)");
            }
            lastFrom.forEach(from -> {
                Map<A, Rule<S, T>> byAction = rules.get(from);
                byAction.put(lastAction, new Rule<>(byAction.get(lastAction).to(), guard));
            });
            return this;
        }

        public StateMachine<S, A, T> build() {
            Map<S, Map<A, Rule<S, T>>> copy = new EnumMap<>(rules);
            copy.replaceAll((from, byAction) -> Collections.unmodifiableMap(new TreeMap<>(byAction)));
            return new StateMachine<>(Collections.unmodifiableMap(copy));
        }

        /** The second half of {@code on(from, action).to(state)}. */
        public final class Target {

            private final List<S> from;
            private final A action;

            private Target(List<S> from, A action) {
                this.from = from;
                this.action = action;
            }

            public Builder<S, A, T> to(S state) {
                from.forEach(source -> {
                    Map<A, Rule<S, T>> byAction = rules.computeIfAbsent(source, key -> new TreeMap<>());
                    if (byAction.containsKey(action)) {
                        throw new IllegalStateException("Duplicate transition " + source + " -> " + action);
                    }
                    byAction.put(action, new Rule<>(state, Guard.always()));
                });
                lastFrom.clear();
                lastFrom.addAll(from);
                lastAction = action;
                return Builder.this;
            }
        }
    }
}
