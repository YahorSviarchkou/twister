package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.PinHash;

/** Turns PINs into hashes that can be stored and checked, never back into PINs. */
public interface PinHasher {

    /** A new hash; hashing the same PIN twice gives different values. */
    PinHash hash(Pin pin);

    /** A placeholder hash for an account without a PIN. */
    PinHash hashRandom();

    /** Whether the PIN is the one the hash was made from. */
    boolean matches(Pin pin, PinHash hash);
}
