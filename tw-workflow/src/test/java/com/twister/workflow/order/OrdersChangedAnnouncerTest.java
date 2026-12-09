package com.twister.workflow.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.UserId;
import com.twister.domain.order.DueDateChanged;
import com.twister.domain.order.EstimateReady;
import com.twister.domain.order.ExtraWorkProposed;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.OrderStatusChanged;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.shared.DomainEvent;
import com.twister.domain.shared.Money;
import com.twister.workflow.shared.DomainEventPublisher;
import com.twister.workflow.shared.SpringDomainEventPublisher;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

/** Screens hear about a changed order only once the change is committed, through the events use cases publish. */
class OrdersChangedAnnouncerTest {

    private static final Instant AT = Instant.parse("2026-12-05T10:00:00Z");

    private final AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext(Wiring.class);
    private final DomainEventPublisher events = context.getBean(DomainEventPublisher.class);
    private final TransactionTemplate transaction =
            new TransactionTemplate(context.getBean(PlatformTransactionManager.class));
    private final Screen screen = context.getBean(Screen.class);

    @AfterEach
    void close() {
        context.close();
    }

    @Test
    void everyOrderEventAnnouncesItsOrderAfterTheCommit() {
        OrderId id = OrderId.newId();
        OrderId other = OrderId.newId();

        transaction.executeWithoutResult(status -> {
            events.publish(List.of(
                    new OrderStatusChanged(id, OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS, UserId.newId(), AT),
                    new EstimateReady(other, new Money(1_000), AT)));
            assertThat(screen.heard).as("before the commit").isEmpty();
        });

        assertThat(screen.heard).containsExactly(new OrdersChanged(Set.of(id)), new OrdersChanged(Set.of(other)));
    }

    @Test
    void pendingExtraWorkRefreshesTheOrderAfterCommitWithoutAStatusChange() {
        OrderId id = OrderId.newId();

        transaction.executeWithoutResult(status -> {
            events.publish(List.of(new ExtraWorkProposed(id, WorkItemId.newId(), new Money(800), AT)));
            assertThat(screen.heard).isEmpty();
        });

        assertThat(screen.heard).containsExactly(new OrdersChanged(Set.of(id)));
    }

    @Test
    void rolledBackChangeIsNotAnnounced() {
        transaction.executeWithoutResult(status -> {
            events.publish(List.of(new DueDateChanged(
                    OrderId.newId(), LocalDate.of(2026, 12, 9), LocalDate.of(2026, 12, 12), UserId.newId(), AT)));
            status.setRollbackOnly();
        });

        assertThat(screen.heard).isEmpty();
    }

    @Test
    void otherEventsAreNotAnnounced() {
        DomainEvent unrelated = () -> AT;

        transaction.executeWithoutResult(status -> events.publish(List.of(unrelated)));

        assertThat(screen.heard).isEmpty();
    }

    @Configuration
    @EnableTransactionManagement
    @Import({OrdersChangedAnnouncer.class, SpringDomainEventPublisher.class, Screen.class})
    static class Wiring {

        @Bean
        PlatformTransactionManager transactionManager() {
            return new NoResourceTransactionManager();
        }
    }

    /** Records what a screen would refresh. */
    static class Screen {

        final List<OrdersChanged> heard = new ArrayList<>();

        @EventListener
        void on(OrdersChanged event) {
            heard.add(event);
        }
    }

    /** Transactions with synchronisation and nothing to commit, so no database is needed. */
    static class NoResourceTransactionManager extends AbstractPlatformTransactionManager {

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {}

        @Override
        protected void doCommit(DefaultTransactionStatus status) {}

        @Override
        protected void doRollback(DefaultTransactionStatus status) {}
    }
}
