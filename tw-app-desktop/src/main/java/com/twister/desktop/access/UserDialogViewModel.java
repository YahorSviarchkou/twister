package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.CreateUser;
import com.twister.workflow.access.CreateUserHandler;
import com.twister.workflow.access.UpdateUser;
import com.twister.workflow.access.UpdateUserHandler;
import com.twister.workflow.access.UserSummary;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Adds a person or changes the name and roles of one. A new person gets a first PIN here. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class UserDialogViewModel {

    private final CreateUserHandler create;
    private final UpdateUserHandler update;
    private final Background background;

    private final StringProperty name = new SimpleStringProperty("");
    private final Map<Role, BooleanProperty> roles = new EnumMap<>(Role.class);
    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty pinRepeat = new SimpleStringProperty("");
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private UserSummary editing;

    public UserDialogViewModel(CreateUserHandler create, UpdateUserHandler update, Background background) {
        this.create = create;
        this.update = update;
        this.background = background;
        for (Role role : Role.values()) {
            roles.put(role, new SimpleBooleanProperty());
        }
    }

    /** Edits this person instead of adding a new one. */
    public void edit(UserSummary user) {
        editing = user;
        name.set(user.displayName());
        roles.forEach((role, chosen) -> chosen.set(user.roles().contains(role)));
    }

    public boolean isNew() {
        return editing == null;
    }

    public void save() {
        Set<Role> chosen = EnumSet.noneOf(Role.class);
        roles.forEach((role, on) -> {
            if (on.get()) {
                chosen.add(role);
            }
        });
        Runnable action;
        if (isNew()) {
            if (!pin.get().equals(pinRepeat.get())) {
                errorKey.set("pin.mismatch");
                return;
            }
            CreateUser command;
            try {
                command = new CreateUser(name.get(), chosen, new Pin(pin.get()));
            } catch (DomainException e) {
                errorKey.set(e.messageKey());
                return;
            }
            action = () -> create.handle(command);
        } else {
            var command = new UpdateUser(editing.userId(), name.get(), chosen);
            action = () -> update.handle(command);
        }
        background.run(
                () -> {
                    action.run();
                    return null;
                },
                done -> {
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> errorKey.set(refused.messageKey()));
    }

    public StringProperty nameProperty() {
        return name;
    }

    public BooleanProperty roleProperty(Role role) {
        return roles.get(role);
    }

    public StringProperty pinProperty() {
        return pin;
    }

    public StringProperty pinRepeatProperty() {
        return pinRepeat;
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public StringProperty errorKeyProperty() {
        return errorKey;
    }

    /** Becomes true once the person is stored; the dialog closes then. */
    public ReadOnlyBooleanProperty savedProperty() {
        return saved.getReadOnlyProperty();
    }
}
