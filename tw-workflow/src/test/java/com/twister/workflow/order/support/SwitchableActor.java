package com.twister.workflow.order.support;

import com.twister.domain.access.Actor;
import com.twister.domain.access.UserId;
import com.twister.workflow.shared.CurrentActor;
import java.util.UUID;

/** The signed-in staff member, switched by the test like people take turns at the desk and the stand. */
public class SwitchableActor implements CurrentActor {

    public static final Actor FRONT_DESK = new Actor(new UserId(UUID.randomUUID()), "Front desk");
    public static final Actor MECHANIC = new Actor(new UserId(UUID.randomUUID()), "Mechanic");

    private Actor current = FRONT_DESK;

    @Override
    public Actor current() {
        return current;
    }

    public void switchTo(Actor actor) {
        current = actor;
    }
}
