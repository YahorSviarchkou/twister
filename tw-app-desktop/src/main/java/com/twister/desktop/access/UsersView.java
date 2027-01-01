package com.twister.desktop.access;

import com.twister.desktop.workshop.WorkshopView;
import com.twister.domain.access.Role;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserSummary;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import lombok.RequiredArgsConstructor;

/**
 * The staff screen of the owner; see {@link UsersViewModel}. While PIN sign-in is off, a line above the list says so
 * and leads to the setting, as it decides who can act under which name (tw-docs/adr/0010).
 */
@FxView
@RequiredArgsConstructor
public class UsersView {

    private final UsersViewModel model;
    private final Dialogs dialogs;
    private final Navigator navigator;
    private final Notifier notifier;
    private final FxMessages messages;

    @FXML
    private HBox pinOffNotice;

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
        pinOffNotice.visibleProperty().bind(model.pinSignInOff());
        pinOffNotice.managedProperty().bind(pinOffNotice.visibleProperty());
        model.load();
    }

    @FXML
    void openSettings() {
        navigator.switchTo(WorkshopView.class, WorkshopView::showSignIn);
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
        } else {
            // It may have been refused because the list is old.
            model.load();
        }
    }

    @FXML
    void resetPin() {
        UserSummary user = model.selectedProperty().get();
        var dialog =
                dialogs.showModal(ChangePinDialog.class, "users.resetPin", controller -> controller.resetFor(user));
        if (dialog.saved()) {
            model.saved();
        }
    }

    @FXML
    void deactivate() {
        if (model.selectedIsOwner()) {
            changeOwner();
        } else if (dialogs.confirm(
                "users.deactivate.confirm", "users.deactivate.confirm.do", "users.deactivate.confirm.leave")) {
            model.deactivateSelected();
        }
    }

    @FXML
    void reactivate() {
        if (model.selectedIsOwner()) {
            changeOwner();
        } else {
            model.reactivateSelected();
        }
    }

    private void changeOwner() {
        UserSummary owner = model.selectedProperty().get();
        var dialog = dialogs.showModal(
                OwnerChangeDialog.class, "ownerChange.title", controller -> controller.prepare(owner));
        if (dialog.saved()) {
            model.saved();
        }
    }

    private String roles(UserSummary user) {
        return user.roles().stream()
                .sorted()
                .map(Role::name)
                .map(role -> messages.get("access.role." + role))
                .collect(Collectors.joining(", "));
    }
}
