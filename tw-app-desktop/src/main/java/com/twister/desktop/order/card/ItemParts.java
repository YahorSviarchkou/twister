package com.twister.desktop.order.card;

import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.OrderCard;
import java.text.NumberFormat;
import java.util.stream.Collectors;

/** An item's parts as the order card and the approval window show them: one part per line. */
final class ItemParts {

    private ItemParts() {}

    /** @return an empty text when the item has no parts */
    static String text(OrderCard.Item item, FxMessages messages) {
        NumberFormat counts = NumberFormat.getIntegerInstance(messages.locale());
        return item.parts().stream()
                .map(part -> messages.get(
                        "orderCard.part",
                        part.spareName() == null ? messages.get("orderCard.unknown") : part.spareName(),
                        counts.format(part.quantity()),
                        MoneyFormat.format(part.unitPrice(), messages.locale())))
                .collect(Collectors.joining("\n"));
    }
}
