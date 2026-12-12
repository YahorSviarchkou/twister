package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.SignInMode;
import java.time.Instant;
import java.util.Optional;

public sealed interface ChangeSignInModeResult {

    record Changed(SignInMode mode, Optional<RecoveryCode> recoveryCode) implements ChangeSignInModeResult {}

    record WrongPin() implements ChangeSignInModeResult {}

    record Locked(Instant until) implements ChangeSignInModeResult {}
}
