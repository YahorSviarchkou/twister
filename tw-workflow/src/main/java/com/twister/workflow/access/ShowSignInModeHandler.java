package com.twister.workflow.access;

import com.twister.domain.access.AccessSettings;
import com.twister.workflow.shared.UseCase;
import org.springframework.transaction.annotation.Transactional;

@UseCase
public class ShowSignInModeHandler {

    private final AccessSettingsStore settings;

    ShowSignInModeHandler(AccessSettingsStore settings) {
        this.settings = settings;
    }

    /** The mode with the version of the stored settings, to tell older reads from newer. */
    @Transactional(readOnly = true)
    public AccessSettings handle(ShowSignInMode query) {
        return settings.load();
    }
}
