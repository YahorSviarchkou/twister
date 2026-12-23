package com.twister.desktop.stock;

import com.twister.desktop.shared.EmptyList;
import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.stock.SpareChoice;
import com.twister.workflow.stock.SpareRow;
import java.text.NumberFormat;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import lombok.RequiredArgsConstructor;

/** The spares with their stock; see {@link SparesViewModel}. */
@FxView
@RequiredArgsConstructor
public class SparesView {

    private final SparesViewModel model;
    private final Dialogs dialogs;
    private final Notifier notifier;
    private final FxMessages messages;

    @FXML
    private TextField search;

    @FXML
    private Button add;

    @FXML
    private Button edit;

    @FXML
    private TableView<SpareRow> table;

    @FXML
    private Label emptyText;

    @FXML
    private Label emptyHint;

    @FXML
    private Button emptyAdd;

    @FXML
    private Button emptyClear;

    @FXML
    private TableColumn<SpareRow, String> nameColumn;

    @FXML
    private TableColumn<SpareRow, String> typeColumn;

    @FXML
    private TableColumn<SpareRow, String> brandColumn;

    @FXML
    private TableColumn<SpareRow, String> priceColumn;

    @FXML
    private TableColumn<SpareRow, String> stockColumn;

    @FXML
    void initialize() {
        var counts = NumberFormat.getIntegerInstance(messages.locale());
        nameColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(row.getValue().name()));
        typeColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(nameOf(row.getValue().type())));
        brandColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(nameOf(row.getValue().brand())));
        priceColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                row.getValue().price() == null
                        ? ""
                        : MoneyFormat.format(row.getValue().price(), messages.locale())));
        priceColumn.getStyleClass().addAll("tw-num", "tw-money");
        stockColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(counts.format(row.getValue().stockQuantity())));
        stockColumn.getStyleClass().addAll("tw-num", "tw-count");
        table.setItems(model.spares());
        table.setRowFactory(view -> {
            var row = new TableRow<SpareRow>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2
                        && !row.isEmpty()
                        && model.mayManageProperty().get()) {
                    edit();
                }
            });
            return row;
        });
        var selection = table.getSelectionModel();
        selection
                .selectedItemProperty()
                .addListener(
                        (observable, before, now) -> model.selectedProperty().set(now));
        // The list is replaced after each search and change; the model picks the same spare again.
        model.selectedProperty().addListener((observable, before, now) -> {
            if (now == null) {
                selection.clearSelection();
            } else {
                selection.select(now);
            }
        });
        search.textProperty().bindBidirectional(model.queryProperty());
        add.visibleProperty().bind(model.mayManageProperty());
        add.managedProperty().bind(add.visibleProperty());
        edit.visibleProperty().bind(model.mayManageProperty());
        edit.managedProperty().bind(edit.visibleProperty());
        edit.disableProperty().bind(model.nothingSelected());
        model.emptyProperty().addListener((observable, before, now) -> showEmpty(now));
        model.mayManageProperty()
                .addListener((observable, before, now) ->
                        showEmpty(model.emptyProperty().get()));
        showEmpty(model.emptyProperty().get());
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
        model.load();
    }

    @FXML
    void add() {
        var dialog = dialogs.showModal(SpareDialog.class, "spareDialog.title.new", controller -> {});
        if (dialog.saved()) {
            model.saved();
        }
    }

    @FXML
    void clearSearch() {
        model.clearSearch();
    }

    // The placeholder says why the list is empty and offers the one step that changes it.
    private void showEmpty(EmptyList empty) {
        boolean nothingYet = empty != null && empty.reason() == EmptyList.Reason.NOTHING_YET;
        boolean notFound = empty != null && empty.reason() == EmptyList.Reason.NOT_FOUND;
        emptyText.setText(
                nothingYet
                        ? messages.get("spares.empty")
                        : notFound ? messages.get("list.empty.notFound", empty.query()) : "");
        boolean mayManage = model.mayManageProperty().get();
        show(emptyAdd, nothingYet && mayManage);
        show(emptyHint, nothingYet && !mayManage);
        show(emptyClear, notFound);
    }

    private static void show(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    @FXML
    void edit() {
        SpareRow spare = model.selectedProperty().get();
        var dialog =
                dialogs.showModal(SpareDialog.class, "spareDialog.title.edit", controller -> controller.edit(spare));
        if (dialog.saved()) {
            model.saved();
        }
    }

    private static String nameOf(SpareChoice choice) {
        return choice == null ? "" : choice.name();
    }
}
