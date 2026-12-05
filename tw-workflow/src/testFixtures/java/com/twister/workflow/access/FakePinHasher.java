package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.PinHash;

/** Readable hashes, so tests run fast and can see which PIN is stored. Never for production. */
public class FakePinHasher implements PinHasher {

    private static final String PREFIX = "{fake}";

    @Override
    public PinHash hash(Pin pin) {
        return new PinHash(PREFIX + pin.digits());
    }

    @Override
    public boolean matches(Pin pin, PinHash hash) {
        return hash.value().equals(PREFIX + pin.digits());
    }
}
