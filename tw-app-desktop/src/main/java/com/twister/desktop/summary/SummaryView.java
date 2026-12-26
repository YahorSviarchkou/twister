package com.twister.desktop.summary;

import com.twister.desktop.backup.BackupNoticeView;
import com.twister.desktop.order.OrdersPreset;
import com.twister.desktop.order.OrdersView;
import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.shared.ui.ColumnsPane;
import com.twister.desktop.shared.ui.StatusFamily;
import com.twister.desktop.shared.ui.StatusLook;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.order.DueFilter;
import com.twister.workflow.order.OrderCounts;
import com.twister.workflow.order.Summary;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.EnumMap;
import java.util.Map;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.feather.Feather;

/**
 * The first screen: how many orders are overdue, due today and in each status, and the first orders to look after; see
 * {@link SummaryViewModel}. The tiles and links lead to the orders table with the matching {@link OrdersPreset}.
 */
@FxView
public class SummaryView {

    private static final Duration DAY_CHECK = Duration.minutes(1);
    private static final PseudoClass OVERDUE = PseudoClass.getPseudoClass("overdue");

    private final SummaryViewModel model;
    private final Navigator navigator;
    private final Notifier notifier;
    private final FxMessages messages;
    private final ViewLoader views;
    private final NumberFormat numbers;

    @FXML
    private VBox root;

    @FXML
    private ColumnsPane tiles;

    @FXML
    private ColumnsPane lists;

    private SummaryTile overdue;
    private SummaryTile dueToday;
    private final Map<OrderStatus, SummaryTile> byStatus = new EnumMap<>(OrderStatus.class);
    private SummaryList due;
    private SummaryList waiting;

    public SummaryView(
            SummaryViewModel model, Navigator navigator, Notifier notifier, FxMessages messages, ViewLoader views) {
        this.model = model;
        this.navigator = navigator;
        this.notifier = notifier;
        this.messages = messages;
        this.views = views;
        this.numbers = NumberFormat.getIntegerInstance(messages.locale());
    }

    @FXML
    void initialize() {
        // Under the title.
        root.getChildren().add(1, views.load(BackupNoticeView.class).root());
        addTiles();
        addLists();
        model.summaryProperty().addListener((observable, before, summary) -> show(summary));
        model.errorKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.error(key);
            }
        });
        var dayCheck = new Timeline(new KeyFrame(DAY_CHECK, event -> model.checkDay()));
        dayCheck.setCycleCount(Animation.INDEFINITE);
        // In a scene means on the screen: the shell and the navigator swap screens in and out of the window.
        root.sceneProperty().addListener((observable, before, scene) -> {
            if (scene == null) {
                dayCheck.stop();
                model.hidden();
            } else {
                model.shown();
                dayCheck.play();
            }
        });
    }

    // Built once, before the first answer: a refresh only changes their numbers, so it takes no focus away.
    private void addTiles() {
        overdue = tile(OrdersPreset.of(DueFilter.OVERDUE), Feather.ALERT_TRIANGLE, StatusFamily.NEUTRAL);
        dueToday = tile(OrdersPreset.of(DueFilter.TODAY), Feather.CALENDAR, StatusFamily.NEUTRAL);
        // Counts of nothing still have every status the summary counts, in its order.
        new OrderCounts(Map.of(), 0, 0).byStatus().keySet().forEach(status -> {
            StatusLook look = StatusLook.of(status);
            byStatus.put(status, tile(OrdersPreset.of(status), look.icon(), look.family()));
        });
    }

    private SummaryTile tile(OrdersPreset preset, Ikon icon, StatusFamily family) {
        var tile = new SummaryTile(preset, icon, family, messages, numbers);
        tile.setOnAction(event -> openOrders(preset));
        tiles.getChildren().add(tile);
        return tile;
    }

    private void addLists() {
        var dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(messages.locale());
        due = new SummaryList(
                OrdersPreset.of(DueFilter.TODAY_OR_OVERDUE),
                messages.get("summary.list.due.empty"),
                true,
                messages,
                dates,
                this::openOrders,
                this::openOrder);
        waiting = new SummaryList(
                OrdersPreset.of(OrderStatus.WAITING_FOR_PARTS),
                messages.get("summary.list.waiting.empty"),
                false,
                messages,
                dates,
                this::openOrders,
                this::openOrder);
        lists.getChildren().addAll(due, waiting);
    }

    private void show(Summary summary) {
        OrderCounts counts = summary.counts();
        overdue.show(counts.overdue());
        overdue.pseudoClassStateChanged(OVERDUE, counts.overdue() > 0);
        dueToday.show(counts.dueToday());
        byStatus.forEach((status, tile) -> tile.show(counts.byStatus().get(status)));
        due.show(summary.due(), model.moreDue());
        waiting.show(summary.waiting(), model.moreWaiting());
    }

    private void openOrders(OrdersPreset preset) {
        navigator.switchTo(OrdersView.class, orders -> orders.show(preset));
    }

    // Opened over the summary, so Back on the card returns here, where the summary is read again.
    private void openOrder(OrderId id) {
        navigator.open(OrderCardView.class, card -> card.show(id));
    }
}
