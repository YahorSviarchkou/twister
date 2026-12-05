package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import java.util.Set;

/** The owner adds a person with their roles and a first PIN, which the person can change later. */
public record CreateUser(String displayName, Set<Role> roles, Pin pin) {}
