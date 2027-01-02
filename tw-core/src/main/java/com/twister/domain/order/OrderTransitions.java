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
import static com.twister.domain.shared.fsm.Guard.require;

import com.twister.domain.shared.fsm.Guard;
import com.twister.domain.shared.fsm.StateMachine;
import java.util.EnumSet;

/**
 * The order status table from tw-docs/diagrams/state-order.mmd (tw-docs/adr/0005). WAIT_FOR_PARTS, PARTS_ARRIVED,
 * FINISH and REOPEN follow from the work items ({@link RepairOrder}); no user fires them.
 */
final class OrderTransitions {

    // HAND_OVER has no guard on the payment: a debt needs a reason, which RepairOrder asks for, and does not block.
    static final StateMachine<OrderStatus, OrderAction, RepairOrder> MACHINE =
            StateMachine.<OrderStatus, OrderAction, RepairOrder>builder(OrderStatus.class)
                    .on(ACCEPTED, START_DIAGNOSIS)
                    .to(DIAGNOSIS)
                    .on(DIAGNOSIS, SUBMIT_ESTIMATE)
                    .to(APPROVAL)
                    .guard(Guard.<RepairOrder>require(RepairOrder::hasDiagnosis, "order.diagnosis.missing")
                            .and(require(RepairOrder::hasActiveItems, "order.estimate.empty")))
                    .on(DIAGNOSIS, CLOSE_WITHOUT_REPAIR)
                    .to(READY)
                    .guard(Guard.<RepairOrder>require(RepairOrder::hasDiagnosis, "order.diagnosis.missing")
                            .and(require(order -> !order.hasActiveItems(), "order.items.notEmpty")))
                    .on(APPROVAL, APPROVE_ESTIMATE)
                    .to(IN_PROGRESS)
                    .guard(require(RepairOrder::hasActiveItems, "order.estimate.empty"))
                    .on(APPROVAL, DECLINE_ESTIMATE)
                    .to(READY)
                    .on(APPROVAL, RETURN_TO_DIAGNOSIS)
                    .to(DIAGNOSIS)
                    .on(READY, RETURN_TO_DIAGNOSIS)
                    .to(DIAGNOSIS)
                    .guard(require(order -> order.approval().isEmpty(), "order.return.repaired"))
                    .on(IN_PROGRESS, WAIT_FOR_PARTS)
                    .to(WAITING_FOR_PARTS)
                    .guard(require(RepairOrder::allOpenItemsWaiting, "order.items.notWaiting"))
                    .on(WAITING_FOR_PARTS, PARTS_ARRIVED)
                    .to(IN_PROGRESS)
                    .guard(require(order -> !order.allOpenItemsWaiting(), "order.items.stillWaiting"))
                    .on(IN_PROGRESS, FINISH)
                    .to(READY)
                    .guard(require(RepairOrder::workComplete, "order.items.notDone"))
                    .on(READY, REOPEN)
                    .to(IN_PROGRESS)
                    .guard(require(order -> !order.workComplete(), "order.items.allDone"))
                    .on(READY, HAND_OVER)
                    .to(HANDED_OVER)
                    .onAnyOf(EnumSet.of(ACCEPTED, DIAGNOSIS, APPROVAL, IN_PROGRESS, WAITING_FOR_PARTS), CANCEL)
                    .to(CANCELLED)
                    .build();

    private OrderTransitions() {}
}
