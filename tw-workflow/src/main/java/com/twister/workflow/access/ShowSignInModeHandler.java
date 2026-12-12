package com.twister.workflow.access;

import com.twister.domain.access.SignInMode;
import com.twister.workflow.shared.UseCase;

@UseCase
public class ShowSignInModeHandler {

    private final AccessSettingsStore settings;

    ShowSignInModeHandler(AccessSettingsStore settings) {
        this.settings = settings;
    }

    public SignInMode handle(ShowSignInMode query) {
        return settings.load().mode();
    }
}
