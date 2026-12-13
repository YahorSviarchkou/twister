package com.twister.workflow.access;

import com.twister.domain.access.Pin;

/**
 * The signed-in person, who has no PIN yet, sets their first one from the shell, in either sign-in mode. Unlike
 * {@link SetOwnPin} it names no account: it always acts on the signed-in person.
 */
public record SetMissingOwnPin(Pin pin) {}
