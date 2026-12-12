package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.RecoveryCodeHash;
import org.springframework.security.crypto.password.PasswordEncoder;

public class BCryptRecoveryCodeHasher implements RecoveryCodeHasher {

    private final PasswordEncoder encoder = BCryptPinHasher.encoder();

    @Override
    public RecoveryCodeHash hash(RecoveryCode code) {
        return new RecoveryCodeHash(encoder.encode(code.value()));
    }

    @Override
    public boolean matches(RecoveryCode code, RecoveryCodeHash hash) {
        return encoder.matches(code.value(), hash.value());
    }
}
