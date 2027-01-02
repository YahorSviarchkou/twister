package com.twister.desktop.order;

import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.shared.EmptyList;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.BoardRow;
import java.text.NumberFormat;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Map;
import java.util.function.Function;
import javafx.animation.PauseTransition;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The orders table; see {@link OrdersViewModel}. Another screen may open it with a filter of its own through {@link
 * #show}; the menu loads a new table, which starts without one. A new order starts from the top bar of the shell, and
 * from the empty table while there are no orders, through the {@link IntakeStarter} bean, if the app has one.
 */
@FxView
public class OrdersView {

    private static final Duration SEARCH_DELAY = Duration.millis(250);
    private static final double ALL_COLUMNS_WIDTH = 940;
    private static final PseudoClass OVERDUE = PseudoClass.getPseudoClass("overdue");

    private final OrdersViewModel model;
    private final IntakeStarter intake;
    private final Navigator navigator;
    private final Dialogs dialogs;
    private final Notifier notifier;
    private final FxMessages messages;
    private final DateTimeFormatter dates;
    private final NumberFormat counts;

    @FXML
    private VBox root;

    @FXML
    private TextField search;

    @FXML
    private ToggleButton activeGroup;

    @FXML
    private ToggleButton readyGroup;

    @FXML
    private ToggleButton handedOverGroup;

    @FXML
    private ToggleButton cancelledGroup;

    @FXML
    private ToggleButton owedFilter;

    @FXML
    private Button presetChip;

    @FXML
    private Label count;

    @FXML
    private TableView<BoardRow> table;

    @FXML
    private TableColumn<BoardRow, BoardRow> numberColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> statusColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> customerColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> subjectColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> dueColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> estimateColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> acceptedColumn;

    @FXML
    private Label emptyText;

    @FXML
    private Button emptyAction;

    @FXML
    private MenuItem cancelItem;

    @FXML
    private Button more;

    public OrdersView(
            OrdersViewModel model,
            ObjectProvider<IntakeStarter> intake,
            Navigator navigator,
            Dialogs dialogs,
            Notifier notifier,
            FxMessages messages,
            Clock clock) {
        this.model = model;
        this.intake = intake.getIfAvailable();
        this.navigator = navigator;
        this.dialogs = dialogs;
        this.notifier = notifier;
        this.messages = messages;
        // Acceptance times are shown as the workshop's calendar day, the zone use cases count due dates in.
        this.dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(clock.getZone());
        this.counts = NumberFormat.getIntegerInstance(messages.locale());
    }

    @FXML
    void initialize() {
        model.setIntakeStarter(intake);
        Map.of(
                        activeGroup, StatusGroup.ACTIVE,
                        readyGroup, StatusGroup.READY,
                        handedOverGroup, StatusGroup.HANDED_OVER,
                        cancelledGroup, StatusGroup.CANCELLED)
                .forEach((toggle, group) -> toggle.selectedProperty().bindBidirectional(model.groupProperty(group)));
        // The debts have a filter of their own, which shows that it is on and turns off by itself.
        presetChip
                .visibleProperty()
                .bind(model.presetProperty()
                        .isNotNull()
                        .and(model.presetProperty().isNotEqualTo(OrdersPreset.OWED)));
        presetChip.managedProperty().bind(presetChip.visibleProperty());
        model.presetProperty().addListener((observable, before, preset) -> {
            showPreset(preset);
            owedFilter.setSelected(OrdersPreset.OWED.equals(preset));
            showEmpty(model.emptyProperty().get());
        });
        // Among the debts the amount due matters, not what the work cost.
        model.amountsDueProperty()
                .addListener((observable, before, due) -> estimateColumn.setText(
                        messages.get(due ? "orders.column.due.amount" : "orders.column.estimate")));
        searchAsYouType();
        columns();
        table.setItems(model.rows());
        table.setRowFactory(view -> overdueRow());
        table.setOnKeyPressed(key -> {
            if (key.getCode() == KeyCode.ENTER) {
                openSelected();
                key.consume();
            }
        });
        model.rows().addListener((ListChangeListener<BoardRow>) change -> showCount());
        model.totalProperty().addListener((observable, before, now) -> showCount());
        showCount();
        more.visibleProperty().bind(model.moreAvailable());
        more.managedProperty().bind(more.visibleProperty());
        model.emptyProperty().addListener((observable, before, now) -> showEmpty(now));
        model.mayStartOrderProperty()
                .addListener((observable, before, now) ->
                        showEmpty(model.emptyProperty().get()));
        showEmpty(model.emptyProperty().get());
        // Back from the card, the table shows again and reads its rows anew.
        model.setOpener(id -> navigator.open(OrderCardView.class, card -> card.show(id)));
        model.errorKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.error(key);
            }
        });
        model.doneKeyProperty().addListener((observable, before, key) -> {
            if (key != null) {
                notifier.success(key);
            }
        });
        // In a scene means on the screen: the shell and the navigator swap screens in and out of the window.
        root.sceneProperty().addListener((observable, before, scene) -> {
            if (scene == null) {
                model.hidden();
            } else {
                model.shown();
            }
        });
    }

    /** Shows only the orders of this preset, until the user removes its chip or chooses a status group. */
    public void show(OrdersPreset preset) {
        search.clear();
        model.show(preset);
    }

    @FXML
    void toggleOwed() {
        if (owedFilter.isSelected()) {
            show(OrdersPreset.OWED);
        } else {
            model.clearPreset();
        }
    }

    @FXML
    void clearPreset() {
        model.clearPreset();
    }

    @FXML
    void showMore() {
        model.showMore();
    }

    @FXML
    void openSelected() {
        BoardRow row = table.getSelectionModel().getSelectedItem();
        if (row != null) {
            model.openOrder(row.id());
        }
    }

    @FXML
    void menuShowing() {
        BoardRow row = table.getSelectionModel().getSelectedItem();
        cancelItem.setVisible(model.mayCancel());
        cancelItem.setDisable(!model.canCancel(row));
    }

    @FXML
    void cancelSelected() {
        BoardRow row = table.getSelectionModel().getSelectedItem();
        if (!model.canCancel(row)) {
            return;
        }
        dialogs.showModal(
                OrderReasonDialog.class,
                "cancelDialog.title",
                controller -> controller.forOrder(row.number(), row.status()),
                closed -> closed.reason().ifPresent(reason -> model.cancel(row, reason)));
    }

    private void showPreset(OrdersPreset preset) {
        if (preset != null) {
            String name = messages.get(preset.nameKey());
            presetChip.setText(name);
            presetChip.setAccessibleText(messages.get("orders.preset.remove", name));
        }
    }

    // The placeholder says why the table is empty and offers the one step that changes it.
    private void showEmpty(EmptyList empty) {
        EmptyList.Reason reason = empty == null ? null : empty.reason();
        OrdersPreset preset = model.presetProperty().get();
        emptyText.setText(
                reason == null
                        ? ""
                        : switch (reason) {
                            case NOTHING_YET -> messages.get("orders.empty.none");
                            case FILTERED_OUT ->
                                preset == null
                                        ? messages.get("orders.empty.filtered")
                                        : messages.get("orders.empty.preset", messages.get(preset.nameKey()));
                            case NOT_FOUND -> messages.get("list.empty.notFound", empty.query());
                        });
        boolean offered = reason != null
                && (reason != EmptyList.Reason.NOTHING_YET
                        || model.mayStartOrderProperty().get());
        emptyAction.setVisible(offered);
        emptyAction.setManaged(offered);
        if (!offered) {
            return;
        }
        switch (reason) {
            case NOTHING_YET -> {
                emptyAction.setText(messages.get("orders.empty.newOrder"));
                emptyAction.setOnAction(event -> model.startOrder());
            }
            case FILTERED_OUT -> {
                if (preset == null) {
                    emptyAction.setText(messages.get("orders.empty.showAllStatuses"));
                    emptyAction.setOnAction(event -> model.showAllStatuses());
                } else {
                    emptyAction.setText(messages.get("orders.empty.clearPreset"));
                    emptyAction.setOnAction(event -> model.clearPreset());
                }
            }
            case NOT_FOUND -> {
                emptyAction.setText(messages.get("list.clearSearch"));
                emptyAction.setOnAction(event -> {
                    search.clear();
                    model.clearSearch();
                });
            }
        }
    }

    private void searchAsYouType() {
        var pause = new PauseTransition(SEARCH_DELAY);
        pause.setOnFinished(event -> model.search(search.getText()));
        search.textProperty().addListener((observable, before, now) -> pause.playFromStart());
        search.setOnAction(event -> {
            pause.stop();
            model.submit(search.getText());
        });
    }

    private void columns() {
        text(numberColumn, row -> row.number().toString(), "tw-num");
        statusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        statusColumn.setCellFactory(column -> statusCell());
        customerColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        // TODO(tw-66): phones are shown as stored (+375291234567); format them by the selected locale's
        // conventions, for example with libphonenumber.
        customerColumn.setCellFactory(column -> customerCell());
        text(subjectColumn, BoardRow::subjectName);
        dueColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        dueColumn.setCellFactory(column -> dueCell());
        text(
                estimateColumn,
                row -> OrdersViewModel.awaitsEstimate(row)
                        ? messages.get("orders.estimate.none")
                        : MoneyFormat.format(
                                model.amountsDueProperty().get() ? row.balance().due() : row.estimateTotal(),
                                messages.locale()),
                "tw-num",
                "tw-money");
        text(acceptedColumn, row -> dates.format(row.acceptedAt()), "tw-num");
        // The least important one gives way, so that the others fit beside the open side panel at 1100 px.
        acceptedColumn.visibleProperty().bind(table.widthProperty().greaterThanOrEqualTo(ALL_COLUMNS_WIDTH));
    }

    // The chip, and next to it a marker while extra work awaits the customer's approval.
    private TableCell<BoardRow, BoardRow> statusCell() {
        return new TableCell<>() {
            private final StatusChip chip = new StatusChip(messages);
            private final Label proposals = new Label(null, new FontIcon(Feather.MESSAGE_CIRCLE));
            private final Tooltip proposalsTip = new Tooltip();
            private final HBox box = new HBox(6, chip, proposals);
            private final Label since = new Label();
            private final VBox lines = new VBox(2, box, since);

            {
                proposals.getStyleClass().addAll("tw-proposals-marker", "tw-num");
                proposals.setTooltip(proposalsTip);
                box.setAlignment(Pos.CENTER_LEFT);
                lines.setAlignment(Pos.CENTER_LEFT);
                since.getStyleClass().addAll("tw-waiting", "tw-num");
            }

            @Override
            protected void updateItem(BoardRow row, boolean empty) {
                super.updateItem(row, empty);
                boolean shown = !empty && row != null;
                chip.show(shown ? row.status() : null);
                boolean pending = shown && row.pendingProposals() > 0;
                proposals.setVisible(pending);
                proposals.setManaged(pending);
                if (pending) {
                    String count = counts.format(row.pendingProposals());
                    proposals.setText(count);
                    proposalsTip.setText(messages.get("orders.extraWork.pending", count));
                    proposals.setAccessibleText(proposalsTip.getText());
                }
                boolean waits = shown && row.readySince() != null;
                since.setText(waits ? messages.get("orders.ready.since", dates.format(row.readySince())) : null);
                since.setVisible(waits);
                since.setManaged(waits);
                setGraphic(shown ? lines : null);
            }
        };
    }

    private TableCell<BoardRow, BoardRow> dueCell() {
        var cell = new TableCell<BoardRow, BoardRow>() {
            private final Label warning =
                    new Label(messages.get("orders.due.OVERDUE"), new FontIcon(Feather.ALERT_TRIANGLE));
            private final Tooltip overdue = new Tooltip(messages.get("orders.overdue"));
            private final Label told = new Label();

            {
                warning.getStyleClass().add("tw-due-late");
                told.getStyleClass().addAll("tw-waiting", "tw-num");
            }

            @Override
            protected void updateItem(BoardRow row, boolean empty) {
                super.updateItem(row, empty);
                boolean late = !empty && row != null && row.overdue();
                setText(empty || row == null ? null : dates.format(row.dueDate()));
                // A ready order is never late, so the two do not meet.
                boolean waits = !empty && row != null && row.readySince() != null;
                told.setText(
                        !waits
                                ? null
                                : row.toldAt() == null
                                        ? messages.get("orders.told.none")
                                        : messages.get("orders.told", dates.format(row.toldAt())));
                setGraphic(late ? warning : waits ? told : null);
                setTooltip(late ? overdue : null);
            }
        };
        cell.getStyleClass().addAll("tw-num", "tw-due-cell");
        cell.setContentDisplay(ContentDisplay.BOTTOM);
        return cell;
    }

    // The phone under the name: the desk calls from this table, and a column of its own would push the sums out.
    private static TableCell<BoardRow, BoardRow> customerCell() {
        return new TableCell<>() {
            private final Label name = new Label();
            private final Label phone = new Label();
            private final VBox lines = new VBox(name, phone);

            {
                phone.getStyleClass().addAll("tw-num", "tw-muted");
                lines.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(BoardRow row, boolean empty) {
                super.updateItem(row, empty);
                boolean shown = !empty && row != null;
                name.setText(shown ? OrdersViewModel.customerName(row) : null);
                phone.setText(shown ? row.customerPhone() : null);
                phone.setVisible(shown && row.customerPhone() != null);
                phone.setManaged(phone.isVisible());
                setGraphic(shown ? lines : null);
            }
        };
    }

    private static void text(
            TableColumn<BoardRow, BoardRow> column, Function<BoardRow, String> value, String... styles) {
        column.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        column.setCellFactory(view -> {
            var cell = new TableCell<BoardRow, BoardRow>() {
                @Override
                protected void updateItem(BoardRow row, boolean empty) {
                    super.updateItem(row, empty);
                    setText(empty || row == null ? null : value.apply(row));
                }
            };
            cell.getStyleClass().addAll(styles);
            return cell;
        });
    }

    private TableRow<BoardRow> overdueRow() {
        var row = new TableRow<BoardRow>() {
            @Override
            protected void updateItem(BoardRow item, boolean empty) {
                super.updateItem(item, empty);
                pseudoClassStateChanged(OVERDUE, !empty && item != null && item.overdue());
            }
        };
        row.setOnMouseClicked(click -> {
            if (click.getButton() == MouseButton.PRIMARY && click.getClickCount() == 2 && !row.isEmpty()) {
                model.openOrder(row.getItem().id());
            }
        });
        return row;
    }

    private void showCount() {
        count.setText(messages.get(
                "orders.count", model.rows().size(), model.totalProperty().get()));
    }
}
