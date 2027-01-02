package com.twister.desktop.order.card;

import static com.twister.domain.order.OrderStatus.ACCEPTED;
import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.CANCELLED;
import static com.twister.domain.order.OrderStatus.DIAGNOSIS;
import static com.twister.domain.order.OrderStatus.HANDED_OVER;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.domain.order.OrderStatus.READY;
import static com.twister.domain.order.OrderStatus.WAITING_FOR_PARTS;

import com.twister.domain.order.OrderStatus;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.StatusEntry;
import java.time.Instant;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;

final class OrderSteps {

    private static final List<OrderStatus> PATH =
            List.of(ACCEPTED, DIAGNOSIS, APPROVAL, IN_PROGRESS, READY, HANDED_OVER);

    private OrderSteps() {}

    static List<OrderStep> of(OrderCard card) {
        var latest = new EnumMap<OrderStatus, StatusEntry<OrderStatus>>(OrderStatus.class);
        // Nothing was repaired: no estimate was needed, or the customer declined it.
        var skipped = EnumSet.noneOf(OrderStatus.class);
        var history = card.history();
        for (int i = 0; i < history.size(); i++) {
            var entry = history.get(i);
            // A cascade passes through a status within one operation, as WAITING_FOR_PARTS -> IN_PROGRESS -> READY
            // when the last waiting item is cancelled. Such an entry says nothing about when the step was reached,
            // so it only counts when the step has no earlier entry, like APPROVAL on an estimate approved at once.
            boolean passedThrough =
                    i + 1 < history.size() && history.get(i + 1).at().equals(entry.at());
            if (!passedThrough || !latest.containsKey(stepFor(entry.to()))) {
                latest.put(stepFor(entry.to()), entry);
            }
            if (entry.to() == DIAGNOSIS) {
                // Started or taken back: whatever followed an earlier diagnosis is ahead again.
                skipped.clear();
                latest.keySet().removeIf(step -> PATH.indexOf(step) > PATH.indexOf(DIAGNOSIS));
            } else if (entry.to() == READY && entry.from() == DIAGNOSIS) {
                skipped.addAll(List.of(APPROVAL, IN_PROGRESS));
            } else if (entry.to() == READY && entry.from() == APPROVAL) {
                skipped.add(IN_PROGRESS);
            }
        }

        OrderStatus status = card.order().status();
        var cancellation = latest.get(CANCELLED);
        OrderStatus active = cancellation == null ? stepFor(status) : stepFor(cancellation.from());
        int activeIndex = PATH.indexOf(active);

        return PATH.stream()
                .map(step -> {
                    if (skipped.contains(step)) {
                        return new OrderStep(step, State.SKIPPED, null, null, false);
                    }
                    if (PATH.indexOf(step) > activeIndex) {
                        return new OrderStep(step, State.FUTURE, null, null, false);
                    }
                    if (step == active && cancellation != null) {
                        return visited(step, State.CANCELLED, cancellation, false);
                    }
                    if (step == active && status != HANDED_OVER) {
                        return visited(step, State.CURRENT, latest.get(step), status == WAITING_FOR_PARTS);
                    }
                    return visited(step, State.DONE, latest.get(step), false);
                })
                .toList();
    }

    static String cancellationNote(OrderCard card) {
        return card.order().status() == CANCELLED ? card.history().getLast().note() : null;
    }

    private static OrderStatus stepFor(OrderStatus status) {
        return status == WAITING_FOR_PARTS ? IN_PROGRESS : status;
    }

    private static OrderStep visited(OrderStatus step, State state, StatusEntry<OrderStatus> entry, boolean waiting) {
        return new OrderStep(
                step, state, entry == null ? null : entry.at(), entry == null ? null : entry.byName(), waiting);
    }

    record OrderStep(OrderStatus step, State state, Instant at, String byName, boolean waitingForParts) {}

    enum State {
        DONE,
        CURRENT,
        FUTURE,
        SKIPPED,
        CANCELLED
    }
}
