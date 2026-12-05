package com.twister.workflow.order.support;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.shared.CurrentActor;
import java.util.EnumSet;
import java.util.Set;

/**
 * The signed-in staff member, switched by the test like people take turns at the desk and the stand. Starts as an
 * owner who holds every role, so tests that are not about permissions may do anything.
 */
public class SwitchableActor implements CurrentActor {

    public static final Actor OWNER = new Actor(UserId.newId(), "Owner", EnumSet.allOf(Role.class));
    public static final Actor FRONT_DESK = new Actor(UserId.newId(), "Front desk", Set.of(Role.FRONT_DESK));
    public static final Actor MECHANIC = new Actor(UserId.newId(), "Mechanic", Set.of(Role.MECHANIC));

    private Actor current = OWNER;

    @Override
    public Actor current() {
        return current;
    }

    public void switchTo(Actor actor) {
        current = actor;
    }
}
