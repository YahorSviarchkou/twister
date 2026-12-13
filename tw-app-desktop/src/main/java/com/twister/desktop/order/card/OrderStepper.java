package com.twister.desktop.order.card;

import com.twister.desktop.order.card.OrderSteps.OrderStep;
import com.twister.desktop.order.card.OrderSteps.State;
import com.twister.desktop.shared.ui.StatusLook;
import com.twister.domain.order.OrderStatus;
import com.twister.fx.javafx.i18n.FxMessages;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

final class OrderStepper extends HBox {

    private final FxMessages messages;
    private final DateTimeFormatter times;

    OrderStepper(FxMessages messages, DateTimeFormatter times) {
        this.messages = messages;
        this.times = times;
        setAccessibleText(messages.get("orderCard.steps"));
        getStyleClass().add("tw-stepper");
    }

    void show(List<OrderStep> steps, String cancellationNote) {
        getChildren()
                .setAll(steps.stream()
                        .map(step -> stepNode(step, cancellationNote))
                        .toList());
    }

    private VBox stepNode(OrderStep step, String cancellationNote) {
        var look = StatusLook.of(step.state() == State.CANCELLED ? OrderStatus.CANCELLED : step.step());
        var icon = switch (step.state()) {
            case DONE -> Feather.CHECK;
            case SKIPPED -> Feather.SKIP_FORWARD;
            case CURRENT, FUTURE, CANCELLED -> look.icon();
        };

        var bar = new Region();
        bar.getStyleClass().add("tw-step-bar");
        var label = wrappingLabel(stepName(step.step()), "tw-step-label");
        label.setGraphic(new FontIcon(icon));

        var node = new VBox(bar, label);
        node.getStyleClass()
                .addAll(
                        "tw-step",
                        "tw-step-" + step.state().name().toLowerCase(Locale.ROOT),
                        look.family().styleClass());
        // Give each step the same share of the row, regardless of its text's preferred width.
        node.setPrefWidth(0);
        node.setMinWidth(0);
        node.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(node, Priority.ALWAYS);

        String accessible = label.getText() + ", " + stateName(step.state());
        String time = step.at() == null ? null : times.format(step.at());
        if (step.waitingForParts()) {
            var waiting = wrappingLabel(messages.get("order.status.WAITING_FOR_PARTS"), "tw-step-waiting");
            waiting.setGraphic(new FontIcon(Feather.PACKAGE));
            node.getChildren().add(waiting);
            accessible += ", " + waiting.getText();
        }
        if (step.state() == State.SKIPPED) {
            node.getChildren().add(wrappingLabel(messages.get("orderCard.step.skipped"), "tw-step-date"));
        } else if (time != null) {
            String date = step.state() == State.CURRENT ? messages.get("orderCard.step.since", time) : time;
            node.getChildren().add(wrappingLabel(date, "tw-step-date"));
            String details = step.byName() == null ? time : time + " · " + step.byName();
            if (step.state() == State.CANCELLED && cancellationNote != null && !cancellationNote.isBlank()) {
                details += "\n" + cancellationNote;
            }
            Tooltip.install(node, new Tooltip(details));
            accessible += ", " + time;
        }
        node.setAccessibleText(accessible);
        return node;
    }

    private static Label wrappingLabel(String text, String styleClass) {
        var label = new Label(text);
        label.getStyleClass().add(styleClass);
        label.setWrapText(true);
        label.setTextOverrun(OverrunStyle.CLIP);
        label.setMinHeight(USE_PREF_SIZE);
        return label;
    }

    private String stepName(OrderStatus step) {
        return switch (step) {
            case ACCEPTED -> messages.get("orderCard.step.ACCEPTED");
            case DIAGNOSIS -> messages.get("orderCard.step.DIAGNOSIS");
            case APPROVAL -> messages.get("orderCard.step.APPROVAL");
            case IN_PROGRESS -> messages.get("orderCard.step.IN_PROGRESS");
            case READY -> messages.get("orderCard.step.READY");
            case HANDED_OVER -> messages.get("orderCard.step.HANDED_OVER");
            default -> throw new IllegalArgumentException("No step for order status " + step);
        };
    }

    private String stateName(State state) {
        return switch (state) {
            case DONE -> messages.get("orderCard.step.state.DONE");
            case CURRENT -> messages.get("orderCard.step.state.CURRENT");
            case FUTURE -> messages.get("orderCard.step.state.FUTURE");
            case SKIPPED -> messages.get("orderCard.step.state.SKIPPED");
            case CANCELLED -> messages.get("orderCard.step.state.CANCELLED");
        };
    }
}
