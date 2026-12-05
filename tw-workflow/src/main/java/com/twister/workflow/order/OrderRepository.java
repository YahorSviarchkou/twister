package com.twister.workflow.order;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.RepairOrder;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.time.Year;
import java.util.Optional;

/** Storage of repair orders, each saved whole with its work items (see {@link RepairOrder.Snapshot}). */
public interface OrderRepository {

    /** The order with this id, if it exists. */
    Optional<RepairOrder> find(OrderId id);

    /**
     * The order with this id.
     *
     * @throws NotFoundException if there is none
     */
    default RepairOrder get(OrderId id) {
        return find(id).orElseThrow(() -> new NotFoundException("order", id));
    }

    /**
     * Saves the order if nobody saved it since it was loaded (optimistic locking).
     *
     * <p>{@link RepairOrder#version()} {@code 0} means a new order: no order with its id may be stored yet. Any other
     * version must equal the stored one. A successful save increases the stored version by one; the saved object
     * keeps its old version, so a second save of it fails and the next change starts from {@link #find}.
     *
     * @throws StaleDataException if a new order's id is already stored, or the stored version differs from
     *     {@link RepairOrder#version()}
     */
    void save(RepairOrder order);

    /** The next order number of the year; numbers restart at 1 every year. */
    OrderNumber nextNumber(Year year);
}
