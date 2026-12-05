package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.shared.NotFoundException;
import com.twister.workflow.shared.StaleDataException;
import java.time.Instant;
import java.time.Year;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The {@link OrderRepository} contract. Every implementation extends this class, so the in-memory fake the scenarios
 * run on and the storage adapter behave the same.
 */
public abstract class OrderRepositoryContract {

    private static final UserId BY = new UserId(UUID.randomUUID());
    private static final Instant AT = Instant.parse("2026-12-05T10:00:00Z");

    /** A new, empty repository for each test. */
    protected abstract OrderRepository repository();

    @Test
    void savedOrderIsFoundAsSaved() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);

        orders.save(order);

        RepairOrder found = orders.get(order.id());
        assertThat(found.snapshot().history()).isEqualTo(order.snapshot().history());
        assertThat(found.number()).isEqualTo(order.number());
        assertThat(found.version()).isEqualTo(1);
    }

    @Test
    void unknownOrderIsNotFound() {
        OrderRepository orders = repository();
        OrderId unknown = OrderId.newId();

        assertThat(orders.find(unknown)).isEmpty();
        assertThatThrownBy(() -> orders.get(unknown))
                .isInstanceOf(NotFoundException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.notFound"));
    }

    @Test
    void everySaveIncreasesTheStoredVersion() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        orders.save(order);

        RepairOrder loaded = orders.get(order.id());
        loaded.startDiagnosis(BY, AT);
        orders.save(loaded);

        RepairOrder reloaded = orders.get(order.id());
        assertThat(reloaded.version()).isEqualTo(2);
        assertThat(reloaded.status()).isEqualTo(OrderStatus.DIAGNOSIS);
    }

    @Test
    void orderChangedBySomeoneElseSinceLoadingIsNotOverwritten() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        orders.save(order);
        RepairOrder loadedEarlier = orders.get(order.id());
        RepairOrder loadedLater = orders.get(order.id());
        loadedLater.startDiagnosis(BY, AT);
        orders.save(loadedLater);

        loadedEarlier.cancel("Customer took the bike back", BY, AT);

        assertThatThrownBy(() -> orders.save(loadedEarlier))
                .isInstanceOf(StaleDataException.class)
                .satisfies(e -> assertThat(((DomainException) e).messageKey()).isEqualTo("order.stale"));
        assertThat(orders.get(order.id()).status()).isEqualTo(OrderStatus.DIAGNOSIS);
    }

    @Test
    void newOrderCannotReplaceAStoredOne() {
        OrderRepository orders = repository();
        RepairOrder order = newOrder(orders);
        orders.save(order);

        assertThatThrownBy(() -> orders.save(order)).isInstanceOf(StaleDataException.class);
        assertThat(orders.get(order.id()).version()).isEqualTo(1);
    }

    @Test
    void numbersCountUpWithinAYearAndRestartInTheNext() {
        OrderRepository orders = repository();

        assertThat(orders.nextNumber(Year.of(2026))).isEqualTo(new OrderNumber(2026, 1));
        assertThat(orders.nextNumber(Year.of(2026))).isEqualTo(new OrderNumber(2026, 2));
        assertThat(orders.nextNumber(Year.of(2027))).isEqualTo(new OrderNumber(2027, 1));
    }

    private static RepairOrder newOrder(OrderRepository orders) {
        return RepairOrder.accept(
                orders.nextNumber(Year.of(2026)),
                new CustomerId(UUID.randomUUID()),
                new SubjectId(UUID.randomUUID()),
                "Squeaky brakes",
                BY,
                AT);
    }
}
