package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.RecoveryCodeHash;

public interface RecoveryCodeHasher {

    RecoveryCodeHash hash(RecoveryCode code);

    boolean matches(RecoveryCode code, RecoveryCodeHash hash);
}
