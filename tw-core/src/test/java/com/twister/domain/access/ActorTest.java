package com.twister.domain.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ActorTest {

    @Test
    void hasAtLeastOneRole() {
        assertThrows(IllegalArgumentException.class, () -> new Actor(UserId.newId(), "Anna", Set.of()));
    }

    @Test
    void keepsTheRolesItWasCreatedWith() {
        Set<Role> roles = new HashSet<>(Set.of(Role.MECHANIC));
        var actor = new Actor(UserId.newId(), "Oleg", roles);

        roles.add(Role.OWNER);

        assertEquals(Set.of(Role.MECHANIC), actor.roles());
    }
}
