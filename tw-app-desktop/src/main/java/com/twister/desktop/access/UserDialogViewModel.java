package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.ui.FormFields;
import com.twister.desktop.shared.ui.FormFields.RequiredField;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.shared.DomainException;
import com.twister.workflow.access.CreateUser;
import com.twister.workflow.access.CreateUserHandler;
import com.twister.workflow.access.UpdateUser;
import com.twister.workflow.access.UpdateUserHandler;
import com.twister.workflow.access.UserSummary;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javafx.beans.binding.Bindings;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.beans.value.ObservableValue;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Adds a person or changes the name and roles of one. A new person gets a first PIN here; in name-pick mode one who is
 * not an owner may have none (tw-docs/adr/0010).
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class UserDialogViewModel {

    private final CreateUserHandler create;
    private final UpdateUserHandler update;
    private final SignInModeState modes;
    private final Background background;

    private final StringProperty name = new SimpleStringProperty("");
    private final Map<Role, BooleanProperty> roles = new EnumMap<>(Role.class);
    private final StringProperty pin = new SimpleStringProperty("");
    private final StringProperty pinRepeat = new SimpleStringProperty("");
    private final StringProperty ownerPin = new SimpleStringProperty("");
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final StringProperty errorKey = new SimpleStringProperty();
    private final ReadOnlyBooleanWrapper saved = new ReadOnlyBooleanWrapper();
    private final BooleanBinding pinOptional;
    private final ObjectProperty<UserSummary> editing = new SimpleObjectProperty<>();
    private final BooleanBinding newPerson = editing.isNull();
    private final BooleanBinding pinRequired;
    private final BooleanBinding ownerPinRequired;
    private final ObservableValue<List<String>> missingFields;

    public UserDialogViewModel(
            CreateUserHandler create, UpdateUserHandler update, SignInModeState modes, Background background) {
        this.create = create;
        this.update = update;
        this.modes = modes;
        this.background = background;
        for (Role role : Role.values()) {
            roles.put(role, new SimpleBooleanProperty());
        }
        pinOptional = Bindings.createBooleanBinding(
                () -> modes.mode() == SignInMode.NAME_PICK
                        && !roles.get(Role.OWNER).get(),
                modes.modeProperty(),
                roles.get(Role.OWNER));
        pinRequired = newPerson.and(pinOptional.not());
        ownerPinRequired = Bindings.createBooleanBinding(
                () -> roles.get(Role.OWNER).get()
                        != (editing.get() != null && editing.get().roles().contains(Role.OWNER)),
                roles.get(Role.OWNER),
                editing);
        var rolesMissing = Bindings.createBooleanBinding(
                () -> roles.values().stream().noneMatch(BooleanProperty::get),
                roles.values().toArray(BooleanProperty[]::new));
        missingFields = FormFields.missingFields(
                new RequiredField("userDialog.name", name.map(String::isBlank).orElse(true)),
                new RequiredField("userDialog.roles", rolesMissing),
                new RequiredField("userDialog.required.pin", missing(pin, pinRequired)),
                new RequiredField("userDialog.required.pinRepeat", missing(pinRepeat, pinRequired)),
                new RequiredField("userDialog.required.ownerPin", missing(ownerPin, ownerPinRequired)));
    }

    private static BooleanBinding missing(StringProperty entry, BooleanBinding required) {
        return Bindings.createBooleanBinding(
                () -> required.get() && (entry.get() == null || entry.get().isBlank()), required, entry);
    }

    /** Edits this person instead of adding a new one. */
    public void edit(UserSummary user) {
        editing.set(user);
        name.set(user.displayName());
        roles.forEach((role, chosen) -> chosen.set(user.roles().contains(role)));
    }

    public boolean isNew() {
        return newPerson.get();
    }

    /** Whether a new person is being added rather than an existing one edited. */
    public BooleanBinding newPersonProperty() {
        return newPerson;
    }

    public void save() {
        if (busy.get() || saved.get()) {
            return;
        }
        Set<Role> chosen = EnumSet.noneOf(Role.class);
        roles.forEach((role, on) -> {
            if (on.get()) {
                chosen.add(role);
            }
        });
        Pin confirmation;
        try {
            // A blank one is left to the use case, which explains what is missing.
            confirmation = ownerPinRequired.get() && !ownerPin.get().isBlank() ? new Pin(ownerPin.get()) : null;
        } catch (DomainException malformed) {
            errorKey.set("access.ownerPin.wrong");
            return;
        }
        Runnable action;
        if (isNew()) {
            if (!pin.get().equals(pinRepeat.get())) {
                errorKey.set("pin.mismatch");
                return;
            }
            CreateUser command;
            try {
                // Without digits in name-pick mode the person has no PIN; for an owner the use case refuses that.
                Pin first = pin.get().isEmpty() && modes.mode() == SignInMode.NAME_PICK ? null : new Pin(pin.get());
                command = new CreateUser(name.get(), chosen, first, confirmation);
            } catch (DomainException e) {
                errorKey.set(e.messageKey());
                return;
            }
            action = () -> create.handle(command);
        } else {
            var command = new UpdateUser(editing.get().userId(), name.get(), chosen, confirmation);
            action = () -> update.handle(command);
        }
        busy.set(true);
        background.run(
                () -> {
                    action.run();
                    return null;
                },
                done -> {
                    busy.set(false);
                    errorKey.set(null);
                    saved.set(true);
                },
                refused -> {
                    busy.set(false);
                    ownerPin.set("");
                    // The first PIN is only on view for a new person; for others the Staff screen sets one.
                    errorKey.set(
                            !isNew() && refused.messageKey().equals("access.owner.pinRequired")
                                    ? "userDialog.ownerNeedsPin"
                                    : refused.messageKey());
                },
                () -> busy.set(false));
    }

    /** Whether a change is being stored: a second click must not store it, or count a wrong PIN, twice. */
    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    public StringProperty nameProperty() {
        return name;
    }

    public BooleanProperty roleProperty(Role role) {
        return roles.get(role);
    }

    /** Whether the new person may go without a PIN: name-pick mode, and not an owner. */
    public BooleanBinding pinOptional() {
        return pinOptional;
    }

    public BooleanBinding pinRequired() {
        return pinRequired;
    }

    public ObservableValue<List<String>> missingFieldsProperty() {
        return missingFields;
    }

    public StringProperty pinProperty() {
        return pin;
    }

    public StringProperty pinRepeatProperty() {
        return pinRepeat;
    }

    /** The PIN of the signed-in owner, who confirms with it that somebody becomes an owner or stops being one. */
    public StringProperty ownerPinProperty() {
        return ownerPin;
    }

    public BooleanBinding ownerPinRequired() {
        return ownerPinRequired;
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
