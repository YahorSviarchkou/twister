package com.twister.workflow.print;

import com.twister.domain.access.Permission;
import com.twister.domain.reference.Reference;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gathers the intake documents from the order read side, the vehicle and the workshop. It lives outside the order
 * package, which must not know vehicles (tw-docs/adr/0005), because the receipt names the vehicle's type, brand and
 * model. Anyone who may view orders may print them again.
 */
@UseCase
public class ShowIntakeDocumentsHandler {

    private final OrderQueries orders;
    private final VehicleDao vehicles;
    private final WorkshopSettings workshop;
    private final CurrentActor actor;
    private final AccessPolicy access;
    private final Clock clock;

    public ShowIntakeDocumentsHandler(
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
     */
    @Transactional(readOnly = true)
    public IntakeDocuments handle(ShowIntakeDocuments query) {
        access.require(actor.current(), Permission.ORDER_VIEW);
        OrderCard card = orders.details(query.orderId(), LocalDate.now(clock))
                .orElseThrow(() -> new NotFoundException("order", query.orderId()));
        BoardRow order = card.order();
        Optional<Vehicle> vehicle = vehicles.findById(VehicleId.of(order.subjectId()));
        Workshop settings = workshop.load();
        return new IntakeDocuments(
                settings.details(),
                settings.paperFormat(),
                order.number(),
                LocalDateTime.ofInstant(order.acceptedAt(), clock.getZone()),
                card.history().stream()
                        .filter(entry -> entry.from() == null)
                        .map(StatusEntry::byName)
                        .filter(Objects::nonNull)
                        .findFirst()
                        .orElse(null),
                query.reprint() ? LocalDateTime.now(clock) : null,
                joined(order.customerSurname(), order.customerName(), order.customerPatronymic()),
                joined(order.customerSurname(), initial(order.customerName()), initial(order.customerPatronymic())),
                order.customerPhone(),
                vehicle.map(Vehicle::name).orElse(null),
                vehicle.map(Vehicle::type).map(Reference::getName).orElse(null),
                vehicle.map(Vehicle::brand).map(Reference::getName).orElse(null),
                vehicle.map(Vehicle::model).orElse(null),
                order.complaint(),
                card.intake(),
                order.dueDate());
    }

    // TODO(tw-60): the tag puts the surname first, as the receipt does; English-speaking workshops may want
    //  "A. Petrova".
    private static String initial(String name) {
        if (name == null) {
            return null;
        }
        String first = name.substring(0, name.offsetByCodePoints(0, 1));
        return first.toUpperCase(Locale.ROOT) + ".";
    }

    private static String joined(String... parts) {
        return Stream.of(parts).filter(Objects::nonNull).collect(Collectors.joining(" "));
    }
}
