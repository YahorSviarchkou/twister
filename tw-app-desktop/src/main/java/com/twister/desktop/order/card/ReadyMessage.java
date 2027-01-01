package com.twister.desktop.order.card;

import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.BoardRow;

/** What the workshop writes to the customer of a ready order, to be pasted into a messenger. */
final class ReadyMessage {

    private ReadyMessage() {}

    static String of(BoardRow order, FxMessages messages) {
        String ready = order.subjectName() == null
                ? messages.get("orderCard.tell.message.unnamed", order.number().toString())
                : messages.get("orderCard.tell.message", order.number().toString(), order.subjectName());
        return order.balance().isOwed()
                ? ready + " "
                        + messages.get(
                                "orderCard.tell.message.due",
                                MoneyFormat.format(order.balance().due(), messages.locale()))
                : ready;
    }
}
