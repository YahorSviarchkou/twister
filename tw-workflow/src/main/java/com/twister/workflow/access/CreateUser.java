package com.twister.workflow.access;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import java.util.Set;

/** The owner adds a person. The PIN may be null for non-owners in name-pick mode. */
public record CreateUser(String displayName, Set<Role> roles, Pin pin) {}
