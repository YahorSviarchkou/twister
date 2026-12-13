package com.twister.desktop.order.card;

import com.twister.desktop.order.card.OrderSteps.OrderStep;
import com.twister.desktop.order.card.OrderSteps.State;
import com.twister.desktop.shared.ui.StatusLook;
import com.twister.domain.order.OrderStatus;
import com.twister.fx.javafx.i18n.FxMessages;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;

final class OrderStepper extends GridPane {

    private final FxMessages messages;
    private final DateTimeFormatter times;

    OrderStepper(FxMessages messages, DateTimeFormatter times) {
        this.messages = messages;
        this.times = times;
        setAccessibleText(messages.get("orderCard.steps"));
        getStyleClass().add("tw-stepper");
    }

    void show(List<OrderStep> steps, String cancellationNote) {
        getChildren().clear();
        getColumnConstraints().clear();
        for (int column = 0; column < steps.size(); column++) {
            // Percentage columns give every step the same share and let the grid measure the wrapped texts at that
            // width; a box of zero-width children measured them at zero and reported a height of hundreds of pixels.
            var constraints = new ColumnConstraints();
            constraints.setPercentWidth(100.0 / steps.size());
            constraints.setHgrow(Priority.ALWAYS);
            constraints.setFillWidth(true);
            getColumnConstraints().add(constraints);
            add(stepNode(steps.get(column), cancellationNote), column, 0);
        }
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
        node.setMinWidth(0);
        node.setMaxWidth(Double.MAX_VALUE);

        // The step's own label carries what a screen reader says: Windows UI Automation skips plain containers.
        var accessible = new ArrayList<>(List.of(label.getText(), stateName(step.state())));
        String time = step.at() == null ? null : times.format(step.at());
        if (step.waitingForParts()) {
            var waiting = wrappingLabel(messages.get("order.status.WAITING_FOR_PARTS"), "tw-step-waiting");
            waiting.setGraphic(new FontIcon(Feather.PACKAGE));
            node.getChildren().add(waiting);
            accessible.add(waiting.getText());
        }
        if (step.state() == State.SKIPPED) {
            node.getChildren().add(wrappingLabel(messages.get("orderCard.step.skipped"), "tw-step-date"));
        } else if (time != null) {
            String date = step.state() == State.CURRENT ? messages.get("orderCard.step.since", time) : time;
            node.getChildren().add(wrappingLabel(date, "tw-step-date"));
            accessible.add(date);
            String details = time;
            if (step.byName() != null) {
                details += " · " + step.byName();
                accessible.add(step.byName());
            }
            if (step.state() == State.CANCELLED && cancellationNote != null && !cancellationNote.isBlank()) {
                details += "\n" + cancellationNote;
                accessible.add(cancellationNote);
            }
            Tooltip.install(node, new Tooltip(details));
        }
        label.setAccessibleText(String.join(", ", accessible));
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
