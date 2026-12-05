package com.twister.workflow.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.domain.access.Pin;
import com.twister.domain.access.PinHash;
import org.junit.jupiter.api.Test;

class BCryptPinHasherTest {

    private final BCryptPinHasher hasher = new BCryptPinHasher();

    @Test
    void storesTheAlgorithmWithTheHashAndNotThePin() {
        PinHash hash = hasher.hash(new Pin("2468"));

        assertThat(hash.value()).startsWith("{bcrypt}$2").doesNotContain("2468");
        assertThat(hasher.matches(new Pin("2468"), hash)).isTrue();
        assertThat(hasher.matches(new Pin("2469"), hash)).isFalse();
    }

    @Test
    void theSamePinHashesDifferentlyEachTime() {
        assertThat(hasher.hash(new Pin("2468"))).isNotEqualTo(hasher.hash(new Pin("2468")));
    }
}
