package com.twister.workflow.print;

import static com.twister.workflow.print.PrintedNames.joined;

import com.twister.domain.access.Permission;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.reference.Reference;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.Vehicle;
import com.twister.domain.vehicle.VehicleId;
import com.twister.domain.workshop.Workshop;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.StatusEntry;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.UseCase;
import com.twister.workflow.vehicle.VehicleDao;
import com.twister.workflow.workshop.WorkshopSettings;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gathers the receipt of the completed work from the order read side, the vehicle and the workshop, outside the order
 * package for the reason {@link ShowIntakeDocumentsHandler} gives.
 */
@UseCase
public class ShowWorkReceiptHandler {

    private final OrderQueries orders;
    private final VehicleDao vehicles;
    private final WorkshopSettings workshop;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public ShowWorkReceiptHandler(
            OrderQueries orders,
            VehicleDao vehicles,
            WorkshopSettings workshop,
            CurrentActor actor,
            AccessPolicy access,
            Clock clock) {
        this.orders = orders;
        this.vehicles = vehicles;
        this.workshop = workshop;
        this.actor = actor;
        this.access = access;
        this.clock = clock;
    }

    /**
     * @throws com.twister.workflow.access.AccessDeniedException if the current user may not view orders
     * @throws NotFoundException if there is no such order
     * @throws DomainException {@code print.work.notFinished} unless the order is ready or handed over
     */
    @Transactional(readOnly = true)
    public WorkReceipt handle(ShowWorkReceipt query) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        OrderCard card = orders.details(query.orderId(), LocalDate.now(clock))
                .orElseThrow(() -> new NotFoundException("order", query.orderId()));
        BoardRow order = card.order();
        if (!WorkReceipt.availableFor(order.status())) {
            throw new DomainException("print.work.notFinished");
        }
        Optional<Vehicle> vehicle = vehicles.findById(VehicleId.of(order.subjectId()));
        Workshop settings = workshop.load();
        return new WorkReceipt(
                settings.details(),
                settings.paperFormat(),
                settings.currency(),
                order.number(),
                LocalDateTime.now(clock),
                local(order.acceptedAt()),
                handedOverAt(card),
                joined(order.customerSurname(), order.customerName(), order.customerPatronymic()),
                order.customerPhone(),
                vehicle.map(Vehicle::name).orElse(null),
                vehicle.map(Vehicle::type).map(Reference::getName).orElse(null),
                vehicle.map(Vehicle::brand).map(Reference::getName).orElse(null),
                vehicle.map(Vehicle::model).orElse(null),
                vehicle.map(Vehicle::colour).orElse(null),
                vehicle.map(Vehicle::serialNumber).orElse(null),
                order.complaint(),
                finished(card.items()),
                card.diagnosis() == null || card.diagnosis().fee().equals(Money.ZERO)
                        ? null
                        : card.diagnosis().fee(),
                order.balance());
    }

    private LocalDateTime handedOverAt(OrderCard card) {
        return card.history().stream()
                .filter(entry -> entry.to() == OrderStatus.HANDED_OVER)
                .map(StatusEntry::at)
                .map(this::local)
                .findFirst()
                .orElse(null);
    }

    private LocalDateTime local(Instant at) {
        return LocalDateTime.ofInstant(at, clock.getZone());
    }

    private static List<WorkReceipt.Job> finished(List<OrderCard.Item> items) {
        return items.stream()
                .filter(item -> item.status() == WorkItemStatus.DONE)
                .map(item -> new WorkReceipt.Job(item.serviceTypeName(), item.labour(), item.parts()))
                .toList();
    }
}
