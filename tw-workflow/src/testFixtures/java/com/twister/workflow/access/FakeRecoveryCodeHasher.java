package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.RecoveryCodeHash;

public class FakeRecoveryCodeHasher implements RecoveryCodeHasher {

    @Override
    public RecoveryCodeHash hash(RecoveryCode code) {
        return new RecoveryCodeHash("{fake}" + code.value());
    }

    @Override
    public boolean matches(RecoveryCode code, RecoveryCodeHash hash) {
        return hash(code).equals(hash);
    }
}
