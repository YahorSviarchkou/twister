package com.twister.workflow.access;

import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import java.util.Set;

/** The owner corrects a person's name or changes their roles; the new roles apply at their next sign-in. */
public record UpdateUser(UserId userId, String displayName, Set<Role> roles) {}
