package com.twister.desktop.access;

import com.twister.domain.access.Role;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserSummary;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import lombok.RequiredArgsConstructor;

/** The staff screen of the owner; see {@link UsersViewModel}. */
@FxView
@RequiredArgsConstructor
public class UsersView {

    private final UsersViewModel model;
    private final Dialogs dialogs;
    private final Notifier notifier;
    private final FxMessages messages;

    @FXML
    private TableView<UserSummary> table;

    @FXML
    private TableColumn<UserSummary, String> nameColumn;

    @FXML
    private TableColumn<UserSummary, String> rolesColumn;

    @FXML
    private TableColumn<UserSummary, String> statusColumn;

    @FXML
    private Button edit;

    @FXML
    private Button resetPin;

    @FXML
    private Button deactivate;

    @FXML
    private Button reactivate;

    @FXML
    void initialize() {
        nameColumn.setCellValueFactory(
                row -> new ReadOnlyStringWrapper(row.getValue().displayName()));
        rolesColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(roles(row.getValue())));
        statusColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(
                messages.get(row.getValue().active() ? "users.status.active" : "users.status.inactive")));
        table.setItems(model.users());
        var selection = table.getSelectionModel();
        selection
                .selectedItemProperty()
                .addListener(
                        (observable, before, now) -> model.selectedProperty().set(now));
        // The list is replaced after each change; the model picks the same person again.
        model.selectedProperty().addListener((observable, before, now) -> {
            if (now == null) {
                selection.clearSelection();
            } else {
                selection.select(now);
            }
        });
        edit.disableProperty().bind(model.nothingSelected());
        resetPin.disableProperty().bind(model.mayResetSelectedPin().not());
        deactivate.disableProperty().bind(model.selectedIsActive().not());
        reactivate.disableProperty().bind(model.nothingSelected().or(model.selectedIsActive()));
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
        var dialog = dialogs.showModal(UserDialog.class, "userDialog.title.new", controller -> {});
        if (dialog.saved()) {
            model.saved();
        }
    }

    @FXML
    void edit() {
        UserSummary user = model.selectedProperty().get();
        var dialog = dialogs.showModal(UserDialog.class, "userDialog.title.edit", controller -> controller.edit(user));
        if (dialog.saved()) {
            model.saved();
        }
    }

    @FXML
    void resetPin() {
        UserSummary user = model.selectedProperty().get();
        var dialog = dialogs.showModal(
                ChangePinDialog.class, "users.resetPin", controller -> controller.resetFor(user.userId()));
        if (dialog.saved()) {
            model.saved();
        }
    }

    @FXML
    void deactivate() {
        if (dialogs.confirm("users.deactivate.confirm")) {
            model.deactivateSelected();
        }
    }

    @FXML
    void reactivate() {
        model.reactivateSelected();
    }

    private String roles(UserSummary user) {
        return user.roles().stream()
                .sorted()
                .map(Role::name)
                .map(role -> messages.get("access.role." + role))
                .collect(Collectors.joining(", "));
    }
}
