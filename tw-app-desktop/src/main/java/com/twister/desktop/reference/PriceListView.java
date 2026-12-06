package com.twister.desktop.reference;

import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.reference.ServiceTypeRow;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import lombok.RequiredArgsConstructor;

/** The service price list; see {@link PriceListViewModel}. */
@FxView
@RequiredArgsConstructor
public class PriceListView {

    private final PriceListViewModel model;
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
    private TableView<ServiceTypeRow> table;

    @FXML
    private TableColumn<ServiceTypeRow, String> nameColumn;

    @FXML
    private TableColumn<ServiceTypeRow, String> descriptionColumn;

    @FXML
    private TableColumn<ServiceTypeRow, String> priceColumn;

    @FXML
    void initialize() {
        nameColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(row.getValue().name()));
        descriptionColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(row.getValue().description()));
        priceColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                row.getValue().price() == null
                        ? ""
                        : MoneyFormat.format(row.getValue().price(), messages.locale())));
        priceColumn.getStyleClass().addAll("tw-num", "tw-money");
        table.setItems(model.services());
        table.setRowFactory(view -> {
            var row = new TableRow<ServiceTypeRow>();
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
        // The list is replaced after each search and change; the model picks the same service again.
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
        var dialog = dialogs.showModal(ServiceTypeDialog.class, "serviceTypeDialog.title.new", controller -> {});
        if (dialog.saved()) {
            model.saved();
        }
    }

    @FXML
    void edit() {
        ServiceTypeRow service = model.selectedProperty().get();
        var dialog = dialogs.showModal(
                ServiceTypeDialog.class, "serviceTypeDialog.title.edit", controller -> controller.edit(service));
        if (dialog.saved()) {
            model.saved();
        }
    }
}
