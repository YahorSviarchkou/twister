package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.DeactivateUser;
import com.twister.workflow.access.DeactivateUserHandler;
import com.twister.workflow.access.ListUsers;
import com.twister.workflow.access.ListUsersHandler;
import com.twister.workflow.access.ReactivateUser;
import com.twister.workflow.access.ReactivateUserHandler;
import com.twister.workflow.access.UserSummary;
import com.twister.workflow.order.PersonAction;
import com.twister.workflow.order.ShowPersonActivity;
import com.twister.workflow.order.ShowPersonActivityHandler;
import java.util.List;
import java.util.Objects;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** The staff list of the owner: who works here, with which roles, and who has left; and whether PIN sign-in is off. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class UsersViewModel {

    private final ListUsersHandler list;
    private final DeactivateUserHandler deactivate;
    private final ReactivateUserHandler reactivate;
    private final ShowPersonActivityHandler showActivity;
    private final DesktopSession session;
    private final SignInModeState modes;
    private final Background background;

    private final ObservableList<UserSummary> users = FXCollections.observableArrayList();
    private final ObjectProperty<UserSummary> selected = new SimpleObjectProperty<>();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final StringProperty doneKey = new SimpleStringProperty();
    // Only the last read is shown.
    private long reads;
    private final ObservableList<PersonAction> activity = FXCollections.observableArrayList();
    private UserId activityOf;
    private long activityReads;
    // Kept here: a binding nobody holds stops telling its listeners once it is collected.
    private final BooleanBinding pinSignInOff;

    public UsersViewModel(
            ListUsersHandler list,
            DeactivateUserHandler deactivate,
            ReactivateUserHandler reactivate,
            ShowPersonActivityHandler showActivity,
            DesktopSession session,
            SignInModeState modes,
            Background background) {
        this.list = list;
        this.deactivate = deactivate;
        this.reactivate = reactivate;
        this.showActivity = showActivity;
        this.session = session;
        this.modes = modes;
        this.background = background;
        pinSignInOff = modes.modeProperty().isEqualTo(SignInMode.NAME_PICK);
        selected.addListener((observable, before, now) -> {
            UserId person = now == null ? null : now.userId();
            if (!Objects.equals(person, activityOf)) {
                // Never the actions of one person under the name of another, not even while they are read.
                activity.clear();
                activityOf = person;
                loadActivity();
            }
        });
    }

    /** Reads what the selected person did lately again, for example when the screen comes back from an order. */
    public void loadActivity() {
        long read = ++activityReads;
        UserId person = activityOf;
        if (person == null) {
            return;
        }
        background.run(
                () -> showActivity.handle(new ShowPersonActivity(person)),
                loaded -> {
                    if (read == activityReads) {
                        activity.setAll(loaded);
                    }
                },
                refused -> {
                    if (read == activityReads) {
                        errorKey.set(refused.messageKey());
                    }
                });
    }

    /** What was recorded under the name of the selected person, newest first. */
    public ObservableList<PersonAction> activity() {
        return activity;
    }

    public void load() {
        modes.refresh();
        errorKey.set(null);
        long read = ++reads;
        background.run(
                () -> list.handle(new ListUsers()),
                loaded -> {
                    if (read == reads) {
                        show(loaded);
                    }
                },
                refused -> {
                    if (read == reads) {
                        errorKey.set(refused.messageKey());
                    }
                });
    }

    public void deactivateSelected() {
        UserSummary user = selected.get();
        if (user != null && user.active()) {
            change(() -> deactivate.handle(new DeactivateUser(user.userId())));
        }
    }

    public void reactivateSelected() {
        UserSummary user = selected.get();
        if (user != null && !user.active()) {
            change(() -> reactivate.handle(new ReactivateUser(user.userId())));
        }
    }

    /** After a dialog saved a person: tells so and shows the list as stored. */
    public void saved() {
        doneKey.set(null);
        doneKey.set("users.saved");
        load();
    }

    private void change(Runnable action) {
        errorKey.set(null);
        background.run(
                () -> {
                    action.run();
                    return null;
                },
                done -> saved(),
                refused -> errorKey.set(refused.messageKey()));
    }

    private void show(List<UserSummary> loaded) {
        UserSummary before = selected.get();
        users.setAll(loaded);
        selected.set(
                before == null
                        ? null
                        : loaded.stream()
                                .filter(user -> user.userId().equals(before.userId()))
                                .findFirst()
                                .orElse(null));
    }

    public ObservableList<UserSummary> users() {
        return users;
    }

    public ObjectProperty<UserSummary> selectedProperty() {
        return selected;
    }

    public BooleanBinding nothingSelected() {
        return selected.isNull();
    }

    public BooleanBinding selectedIsActive() {
        return Bindings.createBooleanBinding(
                () -> selected.get() != null && selected.get().active(), selected);
    }

    /** Whether the selected person is an owner, also one who has left: changing them needs the PIN of the one who does. */
    public boolean selectedIsOwner() {
        return selected.get() != null && selected.get().roles().contains(Role.OWNER);
    }

    /**
     * Whether the PIN of the selected person may be reset: not one's own, which changes with the current PIN and keeps
     * the recovery code.
     */
    public BooleanBinding mayResetSelectedPin() {
        return Bindings.createBooleanBinding(
                () -> selected.get() != null
                        && session.signedIn()
                                .filter(actor ->
                                        actor.userId().equals(selected.get().userId()))
                                .isEmpty(),
                selected,
                session.actorProperty());
    }

    /**
     * Whether people sign in by picking their name: the screen says so for as long as it lasts and leads to the
     * setting, which {@link SignInSettingsViewModel} shows (tw-docs/adr/0010).
     */
    public BooleanBinding pinSignInOff() {
        return pinSignInOff;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** The message key of the last success, set again for each one. */
    public StringProperty doneKeyProperty() {
        return doneKey;
    }
}
