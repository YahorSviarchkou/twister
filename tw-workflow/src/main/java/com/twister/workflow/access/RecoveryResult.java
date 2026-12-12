package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.RecoveryCode;
import java.time.Instant;

public sealed interface RecoveryResult {

    record Recovered(Actor actor, RecoveryCode newCode) implements RecoveryResult {}

    record WrongCode() implements RecoveryResult {}

    record Locked(Instant until) implements RecoveryResult {}
}
