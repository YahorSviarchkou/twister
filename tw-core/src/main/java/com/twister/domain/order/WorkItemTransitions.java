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

import com.twister.domain.shared.fsm.StateMachine;
import java.util.EnumSet;

/**
 * The work item status table from tw-docs/diagrams/state-work-item.mmd. An item may wait for parts before or during
 * the work, because a missing part often shows up only after the work has started. {@link RepairOrder} adds when the
 * order allows each action.
 */
final class WorkItemTransitions {

    static final StateMachine<WorkItemStatus, WorkItemAction, WorkItem> MACHINE =
            StateMachine.<WorkItemStatus, WorkItemAction, WorkItem>builder(WorkItemStatus.class)
                    .on(PROPOSED, APPROVE)
                    .to(CREATED)
                    .on(PROPOSED, DECLINE)
                    .to(DECLINED)
                    .on(CREATED, START)
                    .to(IN_PROGRESS)
                    .onAnyOf(EnumSet.of(CREATED, IN_PROGRESS), WAIT_FOR_PARTS)
                    .to(WAITING_FOR_PARTS)
                    .on(WAITING_FOR_PARTS, PARTS_ARRIVED)
                    .to(IN_PROGRESS)
                    .on(IN_PROGRESS, FINISH)
                    .to(DONE)
                    .on(DONE, REOPEN)
                    .to(IN_PROGRESS)
                    .onAnyOf(EnumSet.of(PROPOSED, CREATED, WAITING_FOR_PARTS, IN_PROGRESS), CANCEL)
                    .to(CANCELLED)
                    .build();

    private WorkItemTransitions() {}
}
