package com.twister.workflow.access;

import com.twister.domain.access.UserId;

/** A person picked their name at the sign-in screen in name-pick mode. */
public record SignInByName(UserId userId) {

    /**
     * @param settingsVersion the version of the settings the sign-in was admitted under: a screen drops the result once
     *     it knows of a newer one, as the mode may have changed meanwhile
     */
    public record Result(SignInResult.SignedIn signedIn, long settingsVersion) {}
}
