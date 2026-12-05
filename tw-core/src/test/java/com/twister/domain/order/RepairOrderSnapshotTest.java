package com.twister.domain.order;

import static com.twister.domain.order.TestOrders.FRONT_DESK;
import static com.twister.domain.order.TestOrders.MECHANIC;
import static com.twister.domain.order.TestOrders.NOW;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.StatusChange;
import java.util.List;
import org.junit.jupiter.api.Test;

class RepairOrderSnapshotTest {

    @Test
    void restoredOrderHasTheSameStateAndNoEvents() {
        RepairOrder order = TestOrders.inProgress();
        WorkItem brakes = order.items().getFirst();
        order.changeWorkItem(brakes.id(), WorkItemAction.START, MECHANIC, NOW);

        RepairOrder restored = RepairOrder.restore(order.snapshot());

        assertEquals(order.snapshot(), restored.snapshot());
        assertEquals(OrderStatus.IN_PROGRESS, restored.status());
        assertEquals(WorkItemStatus.IN_PROGRESS, restored.item(brakes.id()).status());
        assertEquals(order.approval(), restored.approval());
        assertEquals(order.diagnosis(), restored.diagnosis());
        assertEquals(List.of(), restored.pullEvents());
    }

    @Test
    void restoredOrderKeepsWorking() {
        RepairOrder restored = RepairOrder.restore(TestOrders.inProgress().snapshot());

        restored.items().forEach(item -> {
            restored.changeWorkItem(item.id(), WorkItemAction.START, MECHANIC, NOW);
            restored.changeWorkItem(item.id(), WorkItemAction.FINISH, MECHANIC, NOW);
        });

        assertEquals(OrderStatus.READY, restored.status());
    }

    @Test
    void rejectsABrokenHistory() {
        RepairOrder.Snapshot snapshot = TestOrders.accepted().snapshot();
        var broken = new RepairOrder.Snapshot(
                snapshot.id(),
                snapshot.number(),
                snapshot.customerId(),
                snapshot.subjectId(),
                snapshot.complaint(),
                null,
                null,
                List.of(),
                List.of(
                        StatusChange.initial(OrderStatus.ACCEPTED, FRONT_DESK, NOW),
                        new StatusChange<>(OrderStatus.APPROVAL, OrderStatus.IN_PROGRESS, FRONT_DESK, NOW, null)),
                3);

        assertThrows(DomainException.class, () -> RepairOrder.restore(broken));
    }

    @Test
    void rejectsAWorkItemWithoutHistory() {
        RepairOrder order = TestOrders.awaitingApproval();
        RepairOrder.Snapshot snapshot = order.snapshot();
        WorkItem.Snapshot item = snapshot.items().getFirst();
        var broken = new RepairOrder.Snapshot(
                snapshot.id(),
                snapshot.number(),
                snapshot.customerId(),
                snapshot.subjectId(),
                snapshot.complaint(),
                snapshot.diagnosis(),
                snapshot.approval(),
                List.of(new WorkItem.Snapshot(item.id(), item.serviceTypeId(), item.labour(), item.parts(), List.of())),
                snapshot.history(),
                snapshot.version());

        assertThrows(DomainException.class, () -> RepairOrder.restore(broken));
    }

    @Test
    void keepsTheStoredVersion() {
        RepairOrder.Snapshot snapshot = TestOrders.accepted().snapshot();
        var stored = new RepairOrder.Snapshot(
                snapshot.id(),
                snapshot.number(),
                snapshot.customerId(),
                snapshot.subjectId(),
                snapshot.complaint(),
                snapshot.diagnosis(),
                snapshot.approval(),
                snapshot.items(),
                snapshot.history(),
                5);

        assertEquals(5L, RepairOrder.restore(stored).version());
    }
}
