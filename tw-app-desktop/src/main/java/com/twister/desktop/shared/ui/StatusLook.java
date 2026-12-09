package com.twister.desktop.shared.ui;

import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.feather.Feather;

/**
 * How a status is shown: always colour, icon and text together, so it reads without colour too.
 *
 * @param messageKey the key of the text
 */
public record StatusLook(StatusFamily family, Ikon icon, String messageKey) {

    /**
     * The look of an order status. The design predates the order statuses of ADR 0005, so they are mapped by the
     * meaning of the families: waiting for the customer's approval is waiting outside the workshop, like the parts.
     */
    public static StatusLook of(OrderStatus status) {
        String key = "order.status." + status.name();
        return switch (status) {
            case ACCEPTED -> new StatusLook(StatusFamily.NEUTRAL, Feather.INBOX, key);
            case DIAGNOSIS -> new StatusLook(StatusFamily.VIOLET, Feather.SEARCH, key);
            case APPROVAL -> new StatusLook(StatusFamily.AMBER, Feather.MESSAGE_CIRCLE, key);
            case IN_PROGRESS -> new StatusLook(StatusFamily.BLUE, Feather.TOOL, key);
            case WAITING_FOR_PARTS -> new StatusLook(StatusFamily.AMBER, Feather.PACKAGE, key);
            case READY -> new StatusLook(StatusFamily.GREEN, Feather.CHECK_CIRCLE, key);
            case HANDED_OVER -> new StatusLook(StatusFamily.GRAPHITE, Feather.ARCHIVE, key);
            case CANCELLED -> new StatusLook(StatusFamily.RED, Feather.X_CIRCLE, key);
        };
    }

    /**
     * The look of a work item status, in the same families as the order statuses with the same meaning: proposed extra
     * work waits for the customer like an estimate in approval, and declined work ends like cancelled work.
     */
    public static StatusLook of(WorkItemStatus status) {
        String key = "workItem.status." + status.name();
        return switch (status) {
            case CREATED -> new StatusLook(StatusFamily.NEUTRAL, Feather.CIRCLE, key);
            case WAITING_FOR_PARTS -> new StatusLook(StatusFamily.AMBER, Feather.PACKAGE, key);
            case IN_PROGRESS -> new StatusLook(StatusFamily.BLUE, Feather.TOOL, key);
            case DONE -> new StatusLook(StatusFamily.GREEN, Feather.CHECK_CIRCLE, key);
            case CANCELLED -> new StatusLook(StatusFamily.RED, Feather.X_CIRCLE, key);
            case PROPOSED -> new StatusLook(StatusFamily.AMBER, Feather.MESSAGE_CIRCLE, key);
            case DECLINED -> new StatusLook(StatusFamily.RED, Feather.THUMBS_DOWN, key);
        };
    }
}
