package com.twister.domain.order;

import static com.twister.domain.order.WorkItemAction.APPROVE;
import static com.twister.domain.order.WorkItemAction.CANCEL;
import static com.twister.domain.order.WorkItemAction.DECLINE;
import static com.twister.domain.order.WorkItemAction.FINISH;
import static com.twister.domain.order.WorkItemAction.PARTS_ARRIVED;
import static com.twister.domain.order.WorkItemAction.REOPEN;
import static com.twister.domain.order.WorkItemAction.START;
import static com.twister.domain.order.WorkItemAction.WAIT_FOR_PARTS;
import static com.twister.domain.order.WorkItemStatus.CANCELLED;
import static com.twister.domain.order.WorkItemStatus.CREATED;
import static com.twister.domain.order.WorkItemStatus.DECLINED;
import static com.twister.domain.order.WorkItemStatus.DONE;
import static com.twister.domain.order.WorkItemStatus.IN_PROGRESS;
import static com.twister.domain.order.WorkItemStatus.PROPOSED;
import static com.twister.domain.order.WorkItemStatus.WAITING_FOR_PARTS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The table must match tw-docs/diagrams/state-work-item.mmd, plus In progress -> Waiting for parts (owner decision
 * on #10); every pair not listed here must be rejected.
 */
class WorkItemTransitionsTest {

    private static final Map<WorkItemStatus, Map<WorkItemAction, WorkItemStatus>> DIAGRAM = Map.of(
            PROPOSED, Map.of(APPROVE, CREATED, DECLINE, DECLINED, CANCEL, CANCELLED),
            CREATED, Map.of(START, IN_PROGRESS, WAIT_FOR_PARTS, WAITING_FOR_PARTS, CANCEL, CANCELLED),
            WAITING_FOR_PARTS, Map.of(PARTS_ARRIVED, IN_PROGRESS, CANCEL, CANCELLED),
            IN_PROGRESS, Map.of(FINISH, DONE, WAIT_FOR_PARTS, WAITING_FOR_PARTS, CANCEL, CANCELLED),
            DONE, Map.of(REOPEN, IN_PROGRESS),
            DECLINED, Map.of(),
            CANCELLED, Map.of());

    static Stream<Arguments> everyStatusAndAction() {
        return Arrays.stream(WorkItemStatus.values())
                .flatMap(status -> Arrays.stream(WorkItemAction.values()).map(action -> Arguments.of(status, action)));
    }

    @ParameterizedTest(name = "{0} + {1}")
    @MethodSource("everyStatusAndAction")
    void matchesTheDiagram(WorkItemStatus from, WorkItemAction action) {
        assertEquals(
                Optional.ofNullable(DIAGRAM.get(from).get(action)), WorkItemTransitions.MACHINE.target(from, action));
    }
}
