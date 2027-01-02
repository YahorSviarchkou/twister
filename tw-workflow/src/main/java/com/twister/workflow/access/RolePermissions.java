package com.twister.workflow.access;

import static com.twister.domain.access.Permission.CUSTOMER_MANAGE;
import static com.twister.domain.access.Permission.CUSTOMER_VIEW;
import static com.twister.domain.access.Permission.ORDER_ACCEPT;
import static com.twister.domain.access.Permission.ORDER_APPROVE_ESTIMATE;
import static com.twister.domain.access.Permission.ORDER_CANCEL;
import static com.twister.domain.access.Permission.ORDER_DIAGNOSE;
import static com.twister.domain.access.Permission.ORDER_HAND_OVER;
import static com.twister.domain.access.Permission.ORDER_RETURN_TO_DIAGNOSIS;
import static com.twister.domain.access.Permission.ORDER_TAKE_PAYMENT;
import static com.twister.domain.access.Permission.ORDER_VIEW;
import static com.twister.domain.access.Permission.REFERENCES_VIEW;
import static com.twister.domain.access.Permission.WORK_ITEM_CHANGE;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Permission;
import com.twister.domain.access.Role;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * The fixed permissions of each role (tw-docs/adr/0010). A person with several roles may do what any of them may:
 * everybody sees the orders and looks up prices and spares, the front desk takes and hands over bikes, takes the
 * payments, talks to the customer and keeps the customer records, the mechanic diagnoses and repairs, the owner does everything and alone
 * manages the staff, the price list, the spares and the workshop's details. Reading the workshop's details needs no
 * permission, only a signed-in person.
 */
public class RolePermissions implements AccessPolicy {

    private final Map<Role, Set<Permission>> permissions = new EnumMap<>(Role.class);

    public RolePermissions() {
        permissions.put(Role.OWNER, EnumSet.allOf(Permission.class));
        permissions.put(
                Role.FRONT_DESK,
                EnumSet.of(
                        ORDER_VIEW,
                        ORDER_ACCEPT,
                        ORDER_APPROVE_ESTIMATE,
                        ORDER_RETURN_TO_DIAGNOSIS,
                        ORDER_CANCEL,
                        ORDER_HAND_OVER,
                        ORDER_TAKE_PAYMENT,
                        CUSTOMER_VIEW,
                        CUSTOMER_MANAGE,
                        REFERENCES_VIEW));
        permissions.put(
                Role.MECHANIC,
                EnumSet.of(
                        ORDER_VIEW,
                        ORDER_DIAGNOSE,
                        ORDER_RETURN_TO_DIAGNOSIS,
                        WORK_ITEM_CHANGE,
                        CUSTOMER_VIEW,
                        REFERENCES_VIEW));
    }

    @Override
    public boolean allows(Actor actor, Permission permission) {
        return actor.roles().stream().anyMatch(role -> permissions.get(role).contains(permission));
    }
}
