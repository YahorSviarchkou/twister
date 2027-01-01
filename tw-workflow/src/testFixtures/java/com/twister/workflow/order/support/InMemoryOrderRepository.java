package com.twister.workflow.order.support;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.RepairOrder;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.shared.StaleDataException;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Keeps snapshots, not objects, so every use case goes through {@link RepairOrder#restore} and the version check like
 * it will against the database.
 */
public class InMemoryOrderRepository implements OrderRepository {

    private final Map<OrderId, RepairOrder.Snapshot> stored = new HashMap<>();
    private final Map<Integer, Integer> lastSequence = new HashMap<>();
    private Consumer<RepairOrder> onSaved = order -> {};

    /** Called with every order after it is stored. */
    void whenSaved(Consumer<RepairOrder> action) {
        onSaved = action;
    }

    @Override
    public Optional<RepairOrder> find(OrderId id) {
        return Optional.ofNullable(stored.get(id)).map(RepairOrder::restore);
    }

    /** Every stored order, restored, in no particular order. */
    public List<RepairOrder> all() {
        return stored.values().stream().map(RepairOrder::restore).toList();
    }

    @Override
    public void save(RepairOrder order) {
        RepairOrder.Snapshot current = stored.get(order.id());
        long storedVersion = current == null ? 0 : current.version();
        if (order.version() != storedVersion) {
            throw new StaleDataException("order", order.id());
        }
        RepairOrder.Snapshot s = order.snapshot();
        stored.put(
                order.id(),
                new RepairOrder.Snapshot(
                        s.id(),
                        s.number(),
                        s.customerId(),
                        s.subjectId(),
                        s.complaint(),
                        s.intake(),
                        s.dueDate(),
                        s.diagnosis(),
                        s.approval(),
                        s.items(),
                        s.history(),
                        s.activities(),
                        s.payments(),
                        storedVersion + 1));
        onSaved.accept(order);
    }

    @Override
    public OrderNumber nextNumber(Year year) {
        int sequence = lastSequence.merge(year.getValue(), 1, Integer::sum);
        return new OrderNumber(year.getValue(), sequence);
    }
}
