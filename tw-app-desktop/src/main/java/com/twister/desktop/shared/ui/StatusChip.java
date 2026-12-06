package com.twister.desktop.shared.ui;

import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import com.twister.fx.javafx.i18n.FxMessages;
import java.util.Arrays;
import javafx.scene.control.Label;
import org.kordamp.ikonli.javafx.FontIcon;

/** A status as a chip: the colour of its {@link StatusFamily}, an icon and the text in the selected language. */
public class StatusChip extends Label {

    private static final String STYLE_CLASS = "tw-status-chip";

    private final FxMessages messages;
    private final FontIcon icon = new FontIcon();

    public StatusChip(FxMessages messages) {
        this.messages = messages;
        getStyleClass().add(STYLE_CLASS);
        setGraphic(icon);
        setVisible(false);
    }

    /** Shows the status, nothing for {@code null}. */
    public void show(OrderStatus status) {
        show(status == null ? null : StatusLook.of(status));
    }

    /** Shows the status of a work item, nothing for {@code null}. */
    public void show(WorkItemStatus status) {
        show(status == null ? null : StatusLook.of(status));
    }

    private void show(StatusLook look) {
        getStyleClass()
                .removeAll(Arrays.stream(StatusFamily.values())
                        .map(StatusFamily::styleClass)
                        .toList());
        setVisible(look != null);
        if (look == null) {
            setText("");
            return;
        }
        getStyleClass().add(look.family().styleClass());
        icon.setIconCode(look.icon());
        setText(messages.get(look.messageKey()));
    }
}
