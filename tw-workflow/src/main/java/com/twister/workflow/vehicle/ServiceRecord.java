package com.twister.workflow.vehicle;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.workflow.order.OrderCard;
import java.time.Instant;
import java.util.List;

/**
 * One order in a vehicle's service book, flat for a list.
 *
 * @param handedOverAt when the customer took the vehicle back, {@code null} while it was not handed over
 * @param findings what the mechanic found, {@code null} before the diagnosis
 * @param total the work items that are not cancelled, without the diagnosis fee, as the order's estimate
 * @param jobs the work items in the order they were added, cancelled ones included
 */
public record ServiceRecord(
        OrderId order,
        OrderNumber number,
        OrderStatus status,
        Instant acceptedAt,
        Instant handedOverAt,
        String complaint,
        String findings,
        Money total,
        List<Job> jobs) {

    public ServiceRecord {
        jobs = List.copyOf(jobs);
    }

    /**
     * One work item.
     *
     * @param service the name of the service in the price list, {@code null} if it is unknown
     * @param total labour plus all parts
     */
    public record Job(String service, WorkItemStatus status, Money labour, List<OrderCard.Part> parts, Money total) {

        public Job {
            parts = List.copyOf(parts);
        }
    }
}
