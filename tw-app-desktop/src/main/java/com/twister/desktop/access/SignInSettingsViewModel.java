package com.twister.desktop.access;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Permission;
import com.twister.domain.access.SignInMode;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import javafx.beans.binding.BooleanBinding;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * The sign-in section of the settings: how people sign in at this PC and the owner's switch to the other mode
 * (tw-docs/adr/0010). Shown only to whoever manages the staff, as the mode decides who can act under which name.
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class SignInSettingsViewModel {

    private final SignInModeState modes;
    private final AccessPolicy access;
    private final CurrentActor actor;
    private final Background background;
    private final ReadOnlyBooleanWrapper allowed = new ReadOnlyBooleanWrapper();
    // Kept here: a binding nobody holds stops telling its listeners once it is collected.
    private final BooleanBinding pinSignInOff;

    public SignInSettingsViewModel(
            SignInModeState modes, AccessPolicy access, CurrentActor actor, Background background) {
        this.modes = modes;
        this.access = access;
        this.actor = actor;
        this.background = background;
        pinSignInOff = modes.modeProperty().isEqualTo(SignInMode.NAME_PICK);
    }

    /** Works out whether the person may switch the mode and reads the stored mode again. */
    public void load() {
        background.run(
                () -> access.allows(actor.current(), Permission.USERS_MANAGE),
                allowed::set,
                refused -> allowed.set(false));
        modes.refresh();
    }

    /** Whether the section is shown: the person manages the staff. */
    public ReadOnlyBooleanProperty allowedProperty() {
        return allowed.getReadOnlyProperty();
    }

    /** Whether people sign in by picking their name: the section warns for as long as it lasts. */
    public BooleanBinding pinSignInOff() {
        return pinSignInOff;
    }

    /** The mode the owner's switch leads to from the current one. */
    public SignInMode switchTarget() {
        return modes.mode() == SignInMode.PIN ? SignInMode.NAME_PICK : SignInMode.PIN;
    }
}
