package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import java.time.Instant;

public sealed interface RecoveryCodeIssue {

    record Issued(RecoveryCode code) implements RecoveryCodeIssue {}

    record WrongPin() implements RecoveryCodeIssue {}

    record Locked(Instant until) implements RecoveryCodeIssue {}
}
