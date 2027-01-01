package com.twister.desktop.order;

import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.OrderOpener;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.View;
import com.twister.workflow.order.FindOrder;
import com.twister.workflow.order.FindOrderHandler;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/**
 * Finds the order and shows its card. The last number asked for wins, and the same one sent twice, as scanners do,
 * opens one card. An answer that comes after the person left the screen or signed out is dropped.
 */
@Component
class OrderByNumber implements OrderOpener {

    private final FindOrderHandler find;
    private final Navigator navigator;
    private final DesktopSession session;
    private final Background background;
    // The lookup that runs, null when none does.
    private Lookup current;

    OrderByNumber(FindOrderHandler find, Navigator navigator, DesktopSession session, Background background) {
        this.find = find;
        this.navigator = navigator;
        this.session = session;
        this.background = background;
    }

    @Override
    public void open(String number, Consumer<Boolean> onDone, Consumer<String> onRefused) {
        String wanted = number.strip();
        var asked = new Lookup(
                wanted, session.generation(), navigator.currentProperty().get());
        if (asked.equals(current)) {
            return;
        }
        current = asked;
        background.run(
                () -> find.handle(new FindOrder(wanted)),
                found -> {
                    if (finish(asked)) {
                        onDone.accept(found.isPresent());
                        found.ifPresent(this::show);
                    }
                },
                refused -> {
                    if (finish(asked)) {
                        onRefused.accept(refused.messageKey());
                    }
                },
                () -> finish(asked));
    }

    /** Whether the answer is still wanted here. */
    private boolean finish(Lookup asked) {
        // By identity: the same number may have been asked for again meanwhile.
        if (current != asked) {
            return false;
        }
        current = null;
        return session.isCurrent(asked.generation())
                && navigator.currentProperty().get() == asked.screen();
    }

    private void show(OrderId id) {
        View<?> screen = navigator.currentProperty().get();
        if (screen != null && screen.controller() instanceof OrderCardView card && card.shows(id)) {
            return;
        }
        navigator.open(OrderCardView.class, card -> card.show(id));
    }

    private record Lookup(String number, long generation, View<?> screen) {}
}
