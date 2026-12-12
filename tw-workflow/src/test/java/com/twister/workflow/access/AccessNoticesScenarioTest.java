package com.twister.workflow.access;

import static com.twister.workflow.access.AccessEventKind.OWNER_PIN_RESET;
import static com.twister.workflow.access.AccessEventKind.RECOVERED_WITH_CODE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AccessNoticesScenarioTest {

    private static final Pin PIN = new Pin("1357");
    private static final Pin NEW_PIN = new Pin("2468");

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();

    @Test
    void ownersSeeOtherPeoplesRecoveriesAndResetsUntilTheyAcknowledgeThem() {
        FirstOwner first = setup();
        UserId subject = first.actor().userId();
        UserId anna = create("Anna", Role.OWNER);
        UserId oleg = create("Oleg", Role.OWNER);
        UserId staff = create("Staff", Role.MECHANIC);
        workflow.clock.advance(Duration.ofMinutes(1));
        var issued = (RecoveryCodeIssue.Issued) workflow.issueCode.handle(new IssueRecoveryCode(PIN));
        workflow.clock.advance(Duration.ofMinutes(1));
        workflow.recover.handle(new RecoverWithCode(subject, issued.code().value(), NEW_PIN));
        var recovery = new AccessNotice(RECOVERED_WITH_CODE, "Ivan", "Ivan", workflow.clock.instant());
        workflow.clock.advance(Duration.ofMinutes(1));
        signInAs(anna);
        workflow.resetPin.handle(new ResetPin(subject, PIN));
        var reset = new AccessNotice(OWNER_PIN_RESET, "Ivan", "Anna", workflow.clock.instant());

        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).containsExactly(recovery, reset);
        workflow.acknowledgeNotices.handle(new AcknowledgeAccessNotices(recovery.at()));
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).containsExactly(reset);
        workflow.acknowledgeNotices.handle(new AcknowledgeAccessNotices(reset.at()));
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();

        signInAs(oleg);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).containsExactly(recovery, reset);
        signInAs(subject);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();
        signInAs(staff);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();
        assertThatThrownBy(() -> workflow.acknowledgeNotices.handle(new AcknowledgeAccessNotices(reset.at())))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("access.recovery.notOwner"));
    }

    @Test
    void becomingAnActiveOwnerStartsReadingAtTheCurrentTime() {
        FirstOwner first = setup();
        UserId subject = first.actor().userId();
        UserId promoted = create("Promoted", Role.FRONT_DESK);
        UserId returning = create("Returning", Role.OWNER);
        workflow.deactivate.handle(new DeactivateUser(returning));
        workflow.clock.advance(Duration.ofHours(1));
        workflow.recover.handle(new RecoverWithCode(subject, first.code().value(), NEW_PIN));
        workflow.clock.advance(Duration.ofHours(1));

        UserId hired = create("Hired", Role.OWNER);
        workflow.updateUser.handle(new UpdateUser(promoted, "Promoted", Set.of(Role.OWNER)));
        workflow.reactivate.handle(new ReactivateUser(returning));

        for (UserId owner : Set.of(hired, promoted, returning)) {
            assertThat(workflow.accessEvents.seenUntil(owner)).contains(workflow.clock.instant());
            signInAs(owner);
            assertThat(workflow.pendingNotices.handle(new PendingAccessNotices()))
                    .isEmpty();
        }
    }

    @Test
    void aLegacyOwnerWithNoReadPositionGetsNoNoticesAndTheQueryDoesNotSetOne() {
        FirstOwner first = setup();
        var legacy = workflow.person("Legacy", "1357", Role.OWNER);
        workflow.clock.advance(Duration.ofHours(1));
        workflow.recover.handle(
                new RecoverWithCode(first.actor().userId(), first.code().value(), NEW_PIN));

        workflow.signedInAs(legacy);

        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();
        assertThat(workflow.accessEvents.seenUntil(legacy.id())).isEmpty();
    }

    private FirstOwner setup() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        workflow.session.actor = first.actor();
        return first;
    }

    private UserId create(String name, Role role) {
        return workflow.createUser.handle(new CreateUser(name, Set.of(role), PIN));
    }

    private void signInAs(UserId user) {
        workflow.signedInAs(workflow.users.get(user));
    }
}
