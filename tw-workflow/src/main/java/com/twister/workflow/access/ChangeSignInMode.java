package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import java.util.Objects;

public record ChangeSignInMode(UserId owner, SignInMode mode, Pin pin) {

    public ChangeSignInMode {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(pin, "pin");
    }
}
