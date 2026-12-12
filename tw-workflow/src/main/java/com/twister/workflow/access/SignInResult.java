package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.UserAccount;
import java.time.Instant;

/** How a sign-in ended. The app keeps the actor of {@link SignedIn} as the current staff member. */
public sealed interface SignInResult {

    record SignedIn(Actor actor, boolean recoveryCodeMissing) implements SignInResult {

        static SignedIn from(UserAccount account) {
            return new SignedIn(account.toActor(), account.isActiveOwner() && !account.hasSavedRecoveryCode());
        }
    }

    record PinNotSet() implements SignInResult {}

    /** The PIN is wrong, or the person is no longer active: the screen does not tell which. */
    record WrongPin() implements SignInResult {}

    /** Too many failed attempts; the person can try again at {@code until}. */
    record Locked(Instant until) implements SignInResult {}
}
