package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.OrderCard;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

class ItemPartsTest {

    @Test
    void listsEachPartOnItsOwnLineAndNothingForAnItemWithoutParts() {
        var source = new StaticMessageSource();
        source.addMessage("orderCard.part", Locale.US, "{0} × {1}, {2} each");
        source.addMessage("orderCard.unknown", Locale.US, "Unknown");
        var messages = new FxMessages(source, Locale.US);

        String text = ItemParts.text(
                item(List.of(
                        new OrderCard.Part(1, "Chain", 2, new Money(1_600_00), new Money(3_200_00)),
                        new OrderCard.Part(2, null, 1, new Money(3_50), new Money(3_50)))),
                messages);

        assertThat(text).isEqualTo("Chain × 2, 1,600.00 each\nUnknown × 1, 3.50 each");
        assertThat(ItemParts.text(item(List.of()), messages)).isEmpty();
    }

    private static OrderCard.Item item(List<OrderCard.Part> parts) {
        return new OrderCard.Item(
                WorkItemId.newId(),
                1,
                "Chain replacement",
                WorkItemStatus.CREATED,
                new Money(10_00),
                parts,
                new Money(10_00),
                null,
                List.of(),
                Set.of());
    }
}
