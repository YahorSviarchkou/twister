package com.twister.workflow.vehicle;

import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderStatus;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.order.BoardFilter;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.ShowCustomerOrdersHandler;
import com.twister.workflow.order.StatusEntry;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * The vehicle side owns the service book (tw-docs/adr/0005): it reads the orders through the order read side, which
 * knows the vehicle only as the subject of its orders. It needs {@link Permission#ORDER_VIEW}, as it shows what the
 * orders hold; every role has it, like {@link Permission#CUSTOMER_VIEW}.
 */
@UseCase
public class ShowServiceBookHandler {

    private final VehicleDao vehicles;
    private final OrderQueries orders;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public ShowServiceBookHandler(
            VehicleDao vehicles, OrderQueries orders, CurrentActor actor, AccessPolicy access, Clock clock) {
        this.vehicles = vehicles;
        this.orders = orders;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    /**
     * Every order of the vehicle in any status, newest first.
     *
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view orders
     * @throws NotFoundException if the vehicle is not registered
     */
    // One card per order: a vehicle comes in a few times a year, and the database is on the same PC.
    @Transactional(readOnly = true)
    public List<ServiceRecord> handle(ShowServiceBook query) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        if (vehicles.findById(query.vehicle()).isEmpty()) {
            throw new NotFoundException("vehicle", query.vehicle());
        }
        LocalDate today = LocalDate.now(clock);
        return orders.board(BoardFilter.ofSubject(query.vehicle().asSubject(), today)).rows().stream()
                .sorted(ShowCustomerOrdersHandler.NEWEST_FIRST)
                .map(row -> orders.details(row.id(), today))
                .flatMap(Optional::stream)
                .map(ShowServiceBookHandler::record)
                .toList();
    }

    private static ServiceRecord record(OrderCard card) {
        BoardRow order = card.order();
        Instant handedOver = card.history().stream()
                .filter(entry -> entry.to() == OrderStatus.HANDED_OVER)
                .map(StatusEntry::at)
                .findFirst()
                .orElse(null);
        return new ServiceRecord(
                order.id(),
                order.number(),
                order.status(),
                order.acceptedAt(),
                handedOver,
                order.complaint(),
                card.diagnosis() == null ? null : card.diagnosis().findings(),
                order.estimateTotal(),
                card.items().stream()
                        .map(item -> new ServiceRecord.Job(
                                item.serviceTypeName(), item.status(), item.labour(), item.parts(), item.total()))
                        .toList());
    }
}
