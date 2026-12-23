package com.twister.desktop.summary;

import com.twister.desktop.order.OrdersPreset;
import com.twister.desktop.shared.ui.StatusFamily;
import com.twister.fx.javafx.i18n.FxMessages;
import java.text.NumberFormat;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;

/** How many orders a preset has, under its name; the button leads to them. */
final class SummaryTile extends Button {

    private final String name;
    private final FxMessages messages;
    private final NumberFormat numbers;
    private final Label count = new Label();

    SummaryTile(OrdersPreset preset, Ikon icon, StatusFamily family, FxMessages messages, NumberFormat numbers) {
        this.name = messages.get(preset.nameKey());
        this.messages = messages;
        this.numbers = numbers;
        getStyleClass().addAll("tw-tile", family.styleClass());
        setAccessibleText(name);
        count.setText(messages.get("summary.count.unknown"));
        var value = new HBox(new FontIcon(icon), count);
        value.getStyleClass().add("tw-tile-count");
        // All of it as the graphic: a button centres its text and graphic on each other.
        var content = new VBox(new Label(name), value);
        content.getStyleClass().add("tw-tile-content");
        setGraphic(content);
        // The name decides how narrow a tile gets, so a long translation is never cut.
        setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    }

    void show(int orders) {
        String number = numbers.format(orders);
        count.setText(number);
        setAccessibleText(messages.get("summary.tile.accessible", name, number));
    }
}
