package com.twister.workflow.order;

import com.twister.domain.order.SubjectId;
import java.util.Collection;
import java.util.Map;

/**
 * How the vertical names the subjects of orders, for the board and the order card. The package of the vertical
 * implements it, so order code never depends on what a subject is (see tw-docs/adr/0005).
 */
public interface SubjectNames {

    /** The display name of each of these subjects that is registered; unknown ones are left out. */
    Map<SubjectId, String> namesOf(Collection<SubjectId> subjects);
}
