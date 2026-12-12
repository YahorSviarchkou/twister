package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.PinHash;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * BCrypt hashes with the {@code {bcrypt}} prefix, so that a later algorithm can be added next to it and old hashes
 * still match (tw-docs/adr/0010).
 */
public class BCryptPinHasher implements PinHasher {

    private static final String BCRYPT = "bcrypt";

    private final PasswordEncoder encoder = encoder();

    static PasswordEncoder encoder() {
        return new DelegatingPasswordEncoder(BCRYPT, Map.of(BCRYPT, new BCryptPasswordEncoder()));
    }

    @Override
    public PinHash hash(Pin pin) {
        return new PinHash(encoder.encode(pin.digits()));
    }

    @Override
    public PinHash hashRandom() {
        return new PinHash(encoder.encode(UUID.randomUUID().toString()));
    }

    @Override
    public boolean matches(Pin pin, PinHash hash) {
        return encoder.matches(pin.digits(), hash.value());
    }
}
