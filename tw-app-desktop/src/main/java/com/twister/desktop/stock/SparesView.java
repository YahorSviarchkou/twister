package com.twister.desktop.stock;

import com.twister.desktop.shared.EmptyList;
import com.twister.desktop.shared.ui.NumberColumns;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.stock.SpareChoice;
import com.twister.workflow.stock.SpareRow;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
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
    private Button retire;

    @FXML
    private CheckBox showRetired;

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
    private TableColumn<SpareRow, Money> priceColumn;

    @FXML
    private TableColumn<SpareRow, Integer> stockColumn;

    @FXML
    void initialize() {
        nameColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(nameOf(row.getValue())));
        typeColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(nameOf(row.getValue().type())));
        brandColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(nameOf(row.getValue().brand())));
        NumberColumns.money(priceColumn, SpareRow::price, messages.locale());
        NumberColumns.count(stockColumn, SpareRow::stockQuantity, messages.locale());
        NumberColumns.sortable(table, model.spares());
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
        retire.visibleProperty().bind(model.mayManageProperty());
        retire.managedProperty().bind(retire.visibleProperty());
        retire.disableProperty().bind(model.nothingSelected().or(model.busyProperty()));
        retire.textProperty()
                .bind(model.selectedProperty()
                        .map(SpareRow::retired)
                        .orElse(false)
                        .map(retired -> messages.get(retired ? "spares.restore" : "spares.retire")));
        showRetired.selectedProperty().bindBidirectional(model.withRetiredProperty());
        showRetired.visibleProperty().bind(model.mayManageProperty());
        showRetired.managedProperty().bind(showRetired.visibleProperty());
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
        dialogs.showModal(SpareDialog.class, "spareDialog.title.new", controller -> {}, this::closed);
    }

    @FXML
    void retire() {
        model.retireOrRestore();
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
        dialogs.showModal(
                SpareDialog.class, "spareDialog.title.edit", controller -> controller.edit(spare), this::editClosed);
    }

    private void closed(SpareDialog dialog) {
        if (dialog.saved()) {
            model.saved();
        }
    }

    private void editClosed(SpareDialog dialog) {
        if (dialog.saved()) {
            model.saved();
        } else {
            model.changeGivenUp();
        }
    }

    private static String nameOf(SpareChoice choice) {
        return choice == null ? "" : choice.name();
    }

    private String nameOf(SpareRow spare) {
        return spare.retired() ? messages.get("spares.retiredName", spare.name()) : spare.name();
    }
}
