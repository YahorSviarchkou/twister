package com.twister.desktop.summary;

import com.twister.desktop.order.OrdersViewModel;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.BoardRow;
import java.time.format.DateTimeFormatter;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.css.PseudoClass;
import javafx.scene.AccessibleAction;
import javafx.scene.AccessibleRole;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * One order of a list: a click, Enter or Space opens it. A box and not a button, because a button gives its content
 * neither the width of the row nor a height for names that wrap.
 */
final class SummaryRow extends HBox {

    private static final PseudoClass OVERDUE = PseudoClass.getPseudoClass("overdue");

    private final FxMessages messages;
    private final DateTimeFormatter dates;
    private final boolean withStatus;
    private final Consumer<OrderId> open;

    private final Label number = whole(new Label(), "tw-num");
    private final Label customer = wrapping("tw-strong");
    private final Label vehicle = wrapping("tw-muted");
    private final Label due = whole(new Label(), "tw-num", "tw-due-cell");
    private final StatusChip status;
    private final FontIcon warning = new FontIcon(Feather.ALERT_TRIANGLE);
    private final Tooltip overdueTip;
    private OrderId order;

    SummaryRow(FxMessages messages, DateTimeFormatter dates, boolean withStatus, Consumer<OrderId> open) {
        this.messages = messages;
        this.dates = dates;
        this.withStatus = withStatus;
        this.open = open;
        this.status = whole(new StatusChip(messages));
        this.overdueTip = new Tooltip(messages.get("orders.overdue"));
        getStyleClass().add("tw-summary-row");
        setFocusTraversable(true);
        setAccessibleRole(AccessibleRole.BUTTON);
        due.setContentDisplay(ContentDisplay.RIGHT);

        var names = new VBox(customer, vehicle);
        names.getStyleClass().add("tw-summary-order");
        HBox.setHgrow(names, Priority.ALWAYS);
        var state = new VBox(due);
        state.getStyleClass().add("tw-summary-state");
        if (withStatus) {
            state.getChildren().add(status);
        }
        getChildren().addAll(number, names, state);

        setOnMouseClicked(click -> {
            if (click.getButton() == MouseButton.PRIMARY) {
                openOrder();
            }
        });
        setOnKeyPressed(key -> {
            if (key.getCode() == KeyCode.ENTER || key.getCode() == KeyCode.SPACE) {
                key.consume();
                openOrder();
            }
        });
    }

    void show(BoardRow row) {
        order = row.id();
        String name = OrdersViewModel.customerName(row);
        number.setText(row.number().toString());
        customer.setText(name);
        vehicle.setText(row.subjectName());
        due.setText(dates.format(row.dueDate()));
        due.setGraphic(row.overdue() ? warning : null);
        due.setTooltip(row.overdue() ? overdueTip : null);
        status.show(row.status());
        pseudoClassStateChanged(OVERDUE, row.overdue());
        setAccessibleText(Stream.of(
                        number.getText(),
                        name,
                        row.subjectName(),
                        withStatus ? status.getText() : null,
                        due.getText(),
                        row.overdue() ? messages.get("orders.due.OVERDUE") : null)
                .filter(part -> part != null && !part.isBlank())
                .collect(Collectors.joining(", ")));
    }

    @Override
    public void executeAccessibleAction(AccessibleAction action, Object... parameters) {
        if (action == AccessibleAction.FIRE) {
            openOrder();
        } else {
            super.executeAccessibleAction(action, parameters);
        }
    }

    private void openOrder() {
        if (order != null) {
            open.accept(order);
        }
    }

    private static <L extends Label> L whole(L label, String... styles) {
        label.getStyleClass().addAll(styles);
        label.setMinWidth(USE_PREF_SIZE);
        return label;
    }

    private static Label wrapping(String style) {
        var label = new Label();
        label.getStyleClass().add(style);
        label.setWrapText(true);
        label.setMinHeight(USE_PREF_SIZE);
        return label;
    }
}
