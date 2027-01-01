package com.twister.desktop.order.card;

import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import com.twister.workflow.order.OrderCard;
import java.util.List;

/**
 * What moves the order on from where it stands, in one line of the card.
 *
 * @param key the message key of the line
 * @param args its arguments, counts
 * @param conditions what has to be there first, met or not; empty when the step can be taken
 * @param target where on the card it is done
 */
record NextStep(String key, List<Integer> args, List<Condition> conditions, Target target) {

    enum Target {
        /** The buttons of the header. */
        HEADER,
        FINDINGS,
        NEW_ITEM,
        WORK_ITEMS
    }

    /** @param key the message key that says what has to be there */
    record Condition(String key, boolean met) {}

    private static final String PREFIX = "orderCard.next.";

    /** The next step, {@code null} when nothing is left to do. */
    static NextStep of(OrderCard card) {
        OrderStatus status = card.order().status();
        return switch (status) {
            case ACCEPTED, APPROVAL, READY -> plain(status.name(), Target.HEADER);
            case DIAGNOSIS -> diagnosis(card.missingForEstimate());
            case IN_PROGRESS -> repair(card);
            case WAITING_FOR_PARTS -> plain(status.name(), Target.WORK_ITEMS);
            case HANDED_OVER -> card.order().balance().isOwed() ? plain("HANDED_OVER.owed", Target.HEADER) : null;
            case CANCELLED -> null;
        };
    }

    private static NextStep diagnosis(List<String> missing) {
        if (missing.isEmpty()) {
            return plain("DIAGNOSIS", Target.HEADER);
        }
        boolean diagnosed = !missing.contains(OrderCard.DIAGNOSIS_MISSING);
        return new NextStep(
                PREFIX + "DIAGNOSIS.missing",
                List.of(),
                List.of(
                        new Condition(PREFIX + "DIAGNOSIS.findings", diagnosed),
                        new Condition(PREFIX + "DIAGNOSIS.work", !missing.contains(OrderCard.ESTIMATE_EMPTY))),
                diagnosed ? Target.NEW_ITEM : Target.FINDINGS);
    }

    private static NextStep repair(OrderCard card) {
        int done = 0;
        int open = 0;
        for (OrderCard.Item item : card.items()) {
            switch (item.status()) {
                case DONE -> done++;
                case CREATED, WAITING_FOR_PARTS, IN_PROGRESS -> open++;
                case PROPOSED, DECLINED, CANCELLED -> {}
            }
        }
        boolean undecided = card.items().stream().anyMatch(item -> item.status() == WorkItemStatus.PROPOSED);
        if (open == 0 && undecided) {
            return plain("IN_PROGRESS.proposed", Target.WORK_ITEMS);
        }
        return new NextStep(PREFIX + "IN_PROGRESS", List.of(done, done + open), List.of(), Target.WORK_ITEMS);
    }

    private static NextStep plain(String step, Target target) {
        return new NextStep(PREFIX + step, List.of(), List.of(), target);
    }
}
