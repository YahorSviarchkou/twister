package com.twister.desktop.summary;

import com.twister.desktop.order.OrdersPreset;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.BoardRow;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** The first orders of a preset in a card named after it, with a link to all of them when there are more. */
final class SummaryList extends VBox {

    private final Hyperlink all;
    private final Label nothing;
    // Kept and filled again rather than replaced, so that a refresh does not take the focus from a row.
    private final List<SummaryRow> rows;

    SummaryList(
            OrdersPreset preset,
            String emptyText,
            boolean withStatus,
            FxMessages messages,
            DateTimeFormatter dates,
            Consumer<OrdersPreset> openAll,
            Consumer<OrderId> open) {
        getStyleClass().add("tw-summary-list");
        var title = new Label(messages.get(preset.nameKey()));
        title.getStyleClass().add("tw-summary-list-title");
        title.setWrapText(true);
        title.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(title, Priority.ALWAYS);
        all = new Hyperlink(messages.get("summary.list.showAll"));
        all.setAccessibleText(messages.get("summary.list.showAll.accessible", all.getText(), title.getText()));
        all.setMinWidth(USE_PREF_SIZE);
        all.setOnAction(event -> openAll.accept(preset));
        var head = new HBox(title, all);
        head.getStyleClass().add("tw-summary-list-head");
        nothing = new Label(emptyText);
        nothing.getStyleClass().add("tw-muted");
        nothing.setWrapText(true);
        rows = IntStream.range(0, SummaryViewModel.ROWS)
                .mapToObj(index -> new SummaryRow(messages, dates, withStatus, open))
                .toList();
        getChildren().addAll(head, nothing);
        getChildren().addAll(rows);
        display(all, false);
        display(nothing, false);
        rows.forEach(row -> display(row, false));
    }

    void show(List<BoardRow> orders, boolean more) {
        display(all, more);
        display(nothing, orders.isEmpty());
        for (int i = 0; i < rows.size(); i++) {
            boolean used = i < orders.size();
            if (used) {
                rows.get(i).show(orders.get(i));
            }
            display(rows.get(i), used);
        }
    }

    private static void display(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }
}
