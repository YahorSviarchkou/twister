package com.twister.domain.order;

import static com.twister.domain.order.OrderAction.APPROVE_ESTIMATE;
import static com.twister.domain.order.OrderAction.CANCEL;
import static com.twister.domain.order.OrderAction.CLOSE_WITHOUT_REPAIR;
import static com.twister.domain.order.OrderAction.DECLINE_ESTIMATE;
import static com.twister.domain.order.OrderAction.FINISH;
import static com.twister.domain.order.OrderAction.HAND_OVER;
import static com.twister.domain.order.OrderAction.PARTS_ARRIVED;
import static com.twister.domain.order.OrderAction.REOPEN;
import static com.twister.domain.order.OrderAction.RETURN_TO_DIAGNOSIS;
import static com.twister.domain.order.OrderAction.START_DIAGNOSIS;
import static com.twister.domain.order.OrderAction.SUBMIT_ESTIMATE;
import static com.twister.domain.order.OrderAction.WAIT_FOR_PARTS;
import static com.twister.domain.order.OrderStatus.ACCEPTED;
import static com.twister.domain.order.OrderStatus.APPROVAL;
import static com.twister.domain.order.OrderStatus.CANCELLED;
import static com.twister.domain.order.OrderStatus.DIAGNOSIS;
import static com.twister.domain.order.OrderStatus.HANDED_OVER;
import static com.twister.domain.order.OrderStatus.IN_PROGRESS;
import static com.twister.domain.order.OrderStatus.READY;
import static com.twister.domain.order.OrderStatus.WAITING_FOR_PARTS;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/** The table must match tw-docs/diagrams/state-order.mmd; every pair not listed here must be rejected. */
class OrderTransitionsTest {

    private static final Map<OrderStatus, Map<OrderAction, OrderStatus>> DIAGRAM = Map.of(
            ACCEPTED, Map.of(START_DIAGNOSIS, DIAGNOSIS, CANCEL, CANCELLED),
            DIAGNOSIS, Map.of(SUBMIT_ESTIMATE, APPROVAL, CLOSE_WITHOUT_REPAIR, READY, CANCEL, CANCELLED),
            APPROVAL,
                    Map.of(
                            APPROVE_ESTIMATE, IN_PROGRESS,
                            DECLINE_ESTIMATE, READY,
                            RETURN_TO_DIAGNOSIS, DIAGNOSIS,
                            CANCEL, CANCELLED),
            IN_PROGRESS, Map.of(WAIT_FOR_PARTS, WAITING_FOR_PARTS, FINISH, READY, CANCEL, CANCELLED),
            WAITING_FOR_PARTS, Map.of(PARTS_ARRIVED, IN_PROGRESS, CANCEL, CANCELLED),
            READY, Map.of(HAND_OVER, HANDED_OVER, REOPEN, IN_PROGRESS, RETURN_TO_DIAGNOSIS, DIAGNOSIS),
            HANDED_OVER, Map.of(),
            CANCELLED, Map.of());

    static Stream<Arguments> everyStatusAndAction() {
        return Arrays.stream(OrderStatus.values())
                .flatMap(status -> Arrays.stream(OrderAction.values()).map(action -> Arguments.of(status, action)));
    }

    @ParameterizedTest(name = "{0} + {1}")
    @MethodSource("everyStatusAndAction")
    void matchesTheDiagram(OrderStatus from, OrderAction action) {
        assertEquals(Optional.ofNullable(DIAGRAM.get(from).get(action)), OrderTransitions.MACHINE.target(from, action));
    }
}
