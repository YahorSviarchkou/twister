package com.twister.workflow.workshop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.workflow.access.AccessDeniedException;
import com.twister.workflow.access.AccessTestWorkflow;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The workshop use cases against every role (tw-docs/adr/0010): everybody may read the workshop, only the owner may
 * change it. A denied change stores nothing.
 */
class WorkshopPermissionMatrixTest {

    private static final Actor OWNER = new Actor(UserId.newId(), "Owner", Set.of(Role.OWNER));

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final WorkshopTestWorkflow workflow = new WorkshopTestWorkflow(session);
    private Workshop stored;

    /** Tries the use case on the workshop the owner set up. */
    enum UseCase {
        SHOW_WORKSHOP(false, test -> test.workflow.show.handle(new ShowWorkshop())),
        CHANGE_WORKSHOP(
                true,
                test -> test.workflow.change.handle(new ChangeWorkshop(
                        "Other",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        PaperFormat.ROLL_80,
                        null,
                        test.stored.version())));

        private final boolean changes;
        private final Consumer<WorkshopPermissionMatrixTest> action;

        UseCase(boolean changes, Consumer<WorkshopPermissionMatrixTest> action) {
            this.changes = changes;
            this.action = action;
        }
    }

    static Stream<Arguments> matrix() {
        List<Arguments> rows = new ArrayList<>();
        for (UseCase useCase : UseCase.values()) {
            rows.add(Arguments.of(useCase, Set.of(Role.OWNER), true));
            rows.add(Arguments.of(useCase, Set.of(Role.FRONT_DESK), !useCase.changes));
            rows.add(Arguments.of(useCase, Set.of(Role.MECHANIC), !useCase.changes));
            rows.add(Arguments.of(useCase, Set.of(Role.FRONT_DESK, Role.MECHANIC), !useCase.changes));
        }
        return rows.stream();
    }

    @BeforeEach
    void ownerSetsTheWorkshopUp() {
        session.actor = OWNER;
        stored = workflow.change.handle(
                new ChangeWorkshop("Spica", null, null, null, null, null, null, null, PaperFormat.A4, null, 0));
    }

    @ParameterizedTest(name = "{0} by {1}: allowed {2}")
    @MethodSource("matrix")
    void actionIsAllowedOnlyForItsRoles(UseCase useCase, Set<Role> roles, boolean allowed) {
        session.actor = new Actor(UserId.newId(), "Someone", roles);

        if (allowed) {
            assertThatCode(() -> useCase.action.accept(this)).doesNotThrowAnyException();
        } else {
            assertThatThrownBy(() -> useCase.action.accept(this)).isInstanceOf(AccessDeniedException.class);
            assertThat(workflow.settings.load()).isEqualTo(stored);
        }
    }
}
