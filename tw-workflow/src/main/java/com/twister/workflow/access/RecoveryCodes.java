package com.twister.workflow.access;

import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserAccount;
import java.util.random.RandomGenerator;

class RecoveryCodes {

    private final RecoveryCodeHasher hasher;
    private final RandomGenerator random;

    RecoveryCodes(RecoveryCodeHasher hasher, RandomGenerator random) {
        this.hasher = hasher;
        this.random = random;
    }

    RecoveryCode issue(UserAccount owner) {
        RecoveryCode code;
        do {
            code = RecoveryCode.random(random);
        } while (matches(owner, code));
        owner.issueRecoveryCode(hasher.hash(code));
        return code;
    }

    boolean matches(UserAccount owner, RecoveryCode code) {
        return owner.recoveryCode().filter(hash -> hasher.matches(code, hash)).isPresent();
    }
}
