package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.UserId;

public record RecoverWithCode(UserId userId, String typedCode, Pin newPin) {

    @Override
    public String toString() {
        return "RecoverWithCode[userId=" + userId + ", typedCode=****, newPin=" + newPin + "]";
    }
}
