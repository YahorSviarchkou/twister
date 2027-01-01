package com.twister.desktop.order;

import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.Operation;
import com.twister.desktop.shared.OrderOpener;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.workflow.order.FindOrder;
import com.twister.workflow.order.FindOrderHandler;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;

/** Finds the order and shows its card; a scanner that sends the number twice opens it once. */
@Component
class OrderByNumber implements OrderOpener {

    private final FindOrderHandler find;
    private final Navigator navigator;
    private final Operation finding;

    OrderByNumber(FindOrderHandler find, Navigator navigator, Background background) {
        this.find = find;
        this.navigator = navigator;
        finding = new Operation(background);
    }

    @Override
    public void open(String number, Consumer<Boolean> onDone, Consumer<String> onRefused) {
        finding.run(
                () -> find.handle(new FindOrder(number)),
                found -> {
                    onDone.accept(found.isPresent());
                    found.ifPresent(id -> navigator.open(OrderCardView.class, card -> card.show(id)));
                },
                refused -> onRefused.accept(refused.messageKey()));
    }
}
