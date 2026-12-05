package com.twister.workflow.shared;

import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.OrderStatusChanged;
import com.twister.domain.shared.DomainEvent;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

class SpringDomainEventPublisherTest {

    @Test
    void publishesEveryEventInOrder() {
        ApplicationEventPublisher spring = mock(ApplicationEventPublisher.class);
        OrderId id = OrderId.newId();
        DomainEvent first =
                new OrderStatusChanged(id, OrderStatus.ACCEPTED, OrderStatus.DIAGNOSIS, null, Instant.EPOCH);
        DomainEvent second =
                new OrderStatusChanged(id, OrderStatus.DIAGNOSIS, OrderStatus.CANCELLED, null, Instant.EPOCH);

        new SpringDomainEventPublisher(spring).publish(List.of(first, second));

        var order = inOrder(spring);
        order.verify(spring).publishEvent(first);
        order.verify(spring).publishEvent(second);
    }
}
