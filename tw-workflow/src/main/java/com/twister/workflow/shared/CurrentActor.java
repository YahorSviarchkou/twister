package com.twister.workflow.shared;

import com.twister.domain.access.Actor;

/** The staff member a use case acts for; recorded in status histories and approvals. */
public interface CurrentActor {

    /** The signed-in staff member. */
    Actor current();
}
