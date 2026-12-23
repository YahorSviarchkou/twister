package com.twister.desktop.order;

import com.twister.domain.order.OrderId;
import com.twister.workflow.order.OrdersChanged;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javafx.application.Platform;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Passes {@link OrdersChanged} from the committing thread to the screens that show orders, on the FX thread. One use
 * case announces each of its events separately, so the orders that change before the FX thread gets to them go out
 * together in one call.
 */
@Component
public class OrdersChangedRelay {

    private final Consumer<Runnable> onFxThread;
    private final Set<Consumer<Set<OrderId>>> listeners = new LinkedHashSet<>();
    // Guarded by this; null while no delivery is scheduled.
    private Set<OrderId> pending;

    public OrdersChangedRelay() {
        this(Platform::runLater);
    }

    /** For view model tests, which run without the FX toolkit; some are in other packages. */
    public OrdersChangedRelay(Consumer<Runnable> onFxThread) {
        this.onFxThread = onFxThread;
    }

    /** Hands changed orders to {@code listener} on the FX thread until {@link #unsubscribe}. */
    public synchronized void subscribe(Consumer<Set<OrderId>> listener) {
        listeners.add(listener);
    }

    public synchronized void unsubscribe(Consumer<Set<OrderId>> listener) {
        listeners.remove(listener);
    }

    @EventListener
    public void on(OrdersChanged event) {
        synchronized (this) {
            // Nobody to tell also means no screen, and maybe no FX toolkit at all, as in the context tests.
            if (listeners.isEmpty()) {
                return;
            }
            if (pending != null) {
                pending.addAll(event.orders());
                return;
            }
            pending = new HashSet<>(event.orders());
        }
        onFxThread.accept(this::deliver);
    }

    private void deliver() {
        Set<OrderId> changed;
        List<Consumer<Set<OrderId>>> targets;
        synchronized (this) {
            changed = Set.copyOf(pending);
            pending = null;
            targets = List.copyOf(listeners);
        }
        targets.forEach(listener -> listener.accept(changed));
    }
}
