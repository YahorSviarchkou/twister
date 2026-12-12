package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import java.util.Objects;

/**
 * The owner switches the sign-in mode after typing their PIN. Switching to {@link SignInMode#NAME_PICK} while someone
 * else works here needs {@code confirmedWarning}: the owner read that anyone could then sign in under any name.
 */
public record ChangeSignInMode(UserId owner, SignInMode mode, Pin pin, boolean confirmedWarning) {

    public ChangeSignInMode {
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(pin, "pin");
    }
}
