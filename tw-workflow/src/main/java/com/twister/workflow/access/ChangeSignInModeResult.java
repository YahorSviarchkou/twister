package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.SignInMode;
import java.time.Instant;
import java.util.Optional;

public sealed interface ChangeSignInModeResult {

    /** @param settingsVersion the version of the stored settings with this mode, to tell older reads from newer */
    record Changed(SignInMode mode, Optional<RecoveryCode> recoveryCode, long settingsVersion)
            implements ChangeSignInModeResult {}

    record WrongPin() implements ChangeSignInModeResult {}

    record Locked(Instant until) implements ChangeSignInModeResult {}
}
