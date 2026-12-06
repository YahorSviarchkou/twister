package com.twister.desktop.order;

import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.order.BoardRow;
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
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The orders table; see {@link OrdersViewModel}. "New order" goes through the {@link IntakeStarter} bean, if the app
 * has one.
 */
@FxView
public class OrdersView {

    private static final Duration SEARCH_DELAY = Duration.millis(250);
    private static final PseudoClass OVERDUE = PseudoClass.getPseudoClass("overdue");

    private final OrdersViewModel model;
    private final IntakeStarter intake;
    private final Navigator navigator;
    private final Dialogs dialogs;
    private final Notifier notifier;
    private final FxMessages messages;
    private final DateTimeFormatter dates;

    @FXML
    private VBox root;

    @FXML
    private Button newOrder;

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
    private TableColumn<BoardRow, BoardRow> phoneColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> subjectColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> dueColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> estimateColumn;

    @FXML
    private TableColumn<BoardRow, BoardRow> acceptedColumn;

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
    }

    @FXML
    void initialize() {
        model.setIntakeStarter(intake);
        newOrder.visibleProperty().bind(model.mayStartOrderProperty());
        newOrder.managedProperty().bind(newOrder.visibleProperty());
        Map.of(
                        activeGroup, StatusGroup.ACTIVE,
                        readyGroup, StatusGroup.READY,
                        handedOverGroup, StatusGroup.HANDED_OVER,
                        cancelledGroup, StatusGroup.CANCELLED)
                .forEach((toggle, group) -> toggle.selectedProperty().bindBidirectional(model.groupProperty(group)));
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

    @FXML
    void newOrder() {
        model.startOrder();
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
        var dialog = dialogs.showModal(
                CancelOrderDialog.class, "cancelDialog.title", controller -> controller.forOrder(row.number()));
        dialog.reason().ifPresent(reason -> model.cancel(row, reason));
    }

    private void searchAsYouType() {
        var pause = new PauseTransition(SEARCH_DELAY);
        pause.setOnFinished(event -> model.search(search.getText()));
        search.textProperty().addListener((observable, before, now) -> pause.playFromStart());
        search.setOnAction(event -> {
            pause.stop();
            model.search(search.getText());
        });
    }

    private void columns() {
        text(numberColumn, row -> row.number().toString(), "tw-num");
        statusColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        statusColumn.setCellFactory(column -> new TableCell<>() {
            private final StatusChip chip = new StatusChip(messages);

            @Override
            protected void updateItem(BoardRow row, boolean empty) {
                super.updateItem(row, empty);
                chip.show(empty || row == null ? null : row.status());
                setGraphic(empty || row == null ? null : chip);
            }
        });
        text(customerColumn, OrdersViewModel::customerName);
        // TODO(tw-66): phones are shown as stored (+375291234567); format them by the selected locale's
        // conventions, for example with libphonenumber.
        text(phoneColumn, BoardRow::customerPhone, "tw-num");
        text(subjectColumn, BoardRow::subjectName);
        dueColumn.setCellValueFactory(row -> new ReadOnlyObjectWrapper<>(row.getValue()));
        dueColumn.setCellFactory(column -> dueCell());
        text(estimateColumn, row -> MoneyFormat.format(row.estimateTotal(), messages.locale()), "tw-num", "tw-money");
        text(acceptedColumn, row -> dates.format(row.acceptedAt()), "tw-num");
    }

    private TableCell<BoardRow, BoardRow> dueCell() {
        var cell = new TableCell<BoardRow, BoardRow>() {
            private final FontIcon warning = new FontIcon(Feather.ALERT_TRIANGLE);
            private final Tooltip overdue = new Tooltip(messages.get("orders.overdue"));

            @Override
            protected void updateItem(BoardRow row, boolean empty) {
                super.updateItem(row, empty);
                boolean late = !empty && row != null && row.overdue();
                setText(empty || row == null ? null : dates.format(row.dueDate()));
                setGraphic(late ? warning : null);
                setTooltip(late ? overdue : null);
            }
        };
        cell.getStyleClass().addAll("tw-num", "tw-due-cell");
        cell.setContentDisplay(ContentDisplay.RIGHT);
        return cell;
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
