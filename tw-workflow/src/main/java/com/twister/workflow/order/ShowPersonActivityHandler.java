package com.twister.workflow.order;

import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.shared.UseCase;
import java.util.List;
import lombok.RequiredArgsConstructor;

@UseCase
@RequiredArgsConstructor
public class ShowPersonActivityHandler {

    /** The most entries shown; older ones are on the order cards. */
    public static final int LIMIT = 50;

    private final OrderQueries queries;
    private final CurrentActor actor;
    private final AccessPolicy access;

    /**
     * @return at most {@link #LIMIT} entries
     * @throws com.twister.workflow.access.AccessDeniedException for anyone who may not manage the staff
     */
    public List<PersonAction> handle(ShowPersonActivity query) {
        access.require(actor.current(), Permission.USERS_MANAGE);
        return queries.recentBy(query.person(), LIMIT);
    }
}
