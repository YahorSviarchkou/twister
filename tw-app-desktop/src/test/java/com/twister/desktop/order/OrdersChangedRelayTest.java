package com.twister.desktop.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.order.OrderId;
import com.twister.workflow.order.OrdersChanged;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class OrdersChangedRelayTest {

    private final List<Runnable> fxThread = new ArrayList<>();
    private final OrdersChangedRelay relay = new OrdersChangedRelay(fxThread::add);
    private final List<Set<OrderId>> received = new ArrayList<>();
    private final Consumer<Set<OrderId>> screen = received::add;

    @Test
    void ordersThatChangeBeforeTheFxThreadComesGoOutTogether() {
        relay.subscribe(screen);
        OrderId first = OrderId.newId();
        OrderId second = OrderId.newId();

        relay.on(new OrdersChanged(Set.of(first)));
        relay.on(new OrdersChanged(Set.of(second)));
        relay.on(new OrdersChanged(Set.of(first)));

        assertThat(fxThread).hasSize(1);
        fxThread.removeFirst().run();
        assertThat(received).containsExactly(Set.of(first, second));

        relay.on(new OrdersChanged(Set.of(second)));
        fxThread.removeFirst().run();
        assertThat(received).containsExactly(Set.of(first, second), Set.of(second));
    }

    @Test
    void withoutScreensNothingGoesToTheFxThread() {
        relay.on(new OrdersChanged(Set.of(OrderId.newId())));

        relay.subscribe(screen);
        relay.unsubscribe(screen);
        relay.on(new OrdersChanged(Set.of(OrderId.newId())));

        assertThat(fxThread).isEmpty();
    }
}
