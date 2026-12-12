package com.twister.workflow.access;

import com.twister.domain.access.SignInMode;
import java.util.List;

/** The mode and people the sign-in screen offers. */
public record SignInChoices() {

    public record Result(SignInMode mode, List<UserTile> people) {

        public Result {
            people = List.copyOf(people);
        }
    }
}
