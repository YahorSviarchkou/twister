package com.twister.desktop.access;

import com.twister.desktop.order.OrdersChangedRelay;
import com.twister.desktop.shared.OrderOpener;
import com.twister.desktop.workshop.WorkshopView;
import com.twister.domain.access.Role;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserSummary;
import com.twister.workflow.order.PersonAction;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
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
    private final OrderOpener orders;
    private final OrdersChangedRelay relay;
    private final Consumer<Set<OrderId>> ordersChanged = changed -> reloadActivity();
    private final Clock clock;

    @FXML
    private VBox root;

    @FXML
    private VBox details;

    @FXML
    private Label personName;

    @FXML
    private Label personRoles;

    @FXML
    private Label personStatus;

    @FXML
    private Label personPin;

    @FXML
    private ListView<PersonAction> activity;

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
        statusColumn.setCellValueFactory(row -> new ReadOnlyStringWrapper(status(row.getValue())));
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
        details.visibleProperty().bind(model.nothingSelected().not());
        details.managedProperty().bind(details.visibleProperty());
        model.selectedProperty().addListener((observable, before, now) -> showDetails(now));
        activity.setItems(model.activity());
        activity.setCellFactory(list -> new ActionCell());
        activity.setOnKeyPressed(key -> {
            if (key.getCode() == KeyCode.ENTER) {
                openOrder(activity.getSelectionModel().getSelectedItem());
                key.consume();
            }
        });
        root.sceneProperty().addListener((observable, before, scene) -> {
            if (scene == null) {
                relay.unsubscribe(ordersChanged);
            } else if (before == null) {
                // A change started on the order card may still be on its way when this screen is back.
                relay.subscribe(ordersChanged);
                model.loadActivity();
            }
        });
        model.load();
    }

    private void reloadActivity() {
        model.loadActivity();
    }

    private void showDetails(UserSummary user) {
        if (user == null) {
            return;
        }
        personName.setText(user.displayName());
        personRoles.setText(roles(user));
        personStatus.setText(status(user));
        personPin.setText(messages.get(user.hasPin() ? "users.pin.set" : "users.pin.none"));
    }

    private String status(UserSummary user) {
        return messages.get(user.active() ? "users.status.active" : "users.status.inactive");
    }

    private void openOrder(PersonAction action) {
        if (action != null) {
            orders.open(action.number().toString(), opened -> {}, notifier::error);
        }
    }

    /** One action: what was done, on which order and when, and the note, if any. */
    private final class ActionCell extends ListCell<PersonAction> {

        private final PersonActionText texts = new PersonActionText(messages);
        private final DateTimeFormatter times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(clock.getZone());
        private final Label what = wrapped();
        private final Label where = wrapped("tw-muted");
        private final Label note = wrapped("tw-muted");
        private final VBox content = new VBox(2, what, where, note);

        ActionCell() {
            // The list's width decides the cell's, so that long texts wrap.
            setPrefWidth(0);
            setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            content.prefWidthProperty().bind(widthProperty().subtract(snappedLeftInset() + snappedRightInset()));
            setOnMouseClicked(click -> {
                if (click.getButton() == MouseButton.PRIMARY && !isEmpty()) {
                    openOrder(getItem());
                }
            });
        }

        private static Label wrapped(String... styles) {
            var label = new Label();
            label.setWrapText(true);
            label.getStyleClass().addAll(styles);
            return label;
        }

        @Override
        protected void updateItem(PersonAction action, boolean empty) {
            super.updateItem(action, empty);
            setText(null);
            if (empty || action == null) {
                setGraphic(null);
                return;
            }
            what.setText(texts.line(action.what()));
            where.setText(messages.get("users.activity.where", action.number().toString(), times.format(action.at())));
            String said = texts.note(action.what());
            note.setText(said);
            note.setVisible(said != null);
            note.setManaged(said != null);
            setGraphic(content);
        }
    }

    @FXML
    void openSettings() {
        navigator.leaveFor(WorkshopView.class, WorkshopView::showSignIn);
    }

    @FXML
    void add() {
        dialogs.showModal(UserDialog.class, "userDialog.title.new", controller -> {}, closed -> {
            if (closed.saved()) {
                model.saved();
            }
        });
    }

    @FXML
    void edit() {
        UserSummary user = model.selectedProperty().get();
        dialogs.showModal(UserDialog.class, "userDialog.title.edit", controller -> controller.edit(user), closed -> {
            if (closed.saved()) {
                model.saved();
            } else {
                // The save may have been refused because the person changed since the list was read.
                model.load();
            }
        });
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
