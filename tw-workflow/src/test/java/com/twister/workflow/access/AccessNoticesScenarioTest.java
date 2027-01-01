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
        var issued = (RecoveryCodeIssue.Issued) workflow.issueCode.handle(new IssueRecoveryCode(subject, PIN));
        workflow.clock.advance(Duration.ofMinutes(1));
        workflow.recover.handle(new RecoverWithCode(subject, issued.code().value(), NEW_PIN));
        var recovery = new AccessNotice(
                workflow.accessEvents.lastSeq(), RECOVERED_WITH_CODE, "Ivan", "Ivan", workflow.clock.instant(), false);
        workflow.clock.advance(Duration.ofMinutes(1));
        signInAs(anna);
        workflow.resetPin.handle(new ResetPin(subject, PIN, PIN));
        var reset = new AccessNotice(
                workflow.accessEvents.lastSeq(), OWNER_PIN_RESET, "Ivan", "Anna", workflow.clock.instant(), false);

        // Anna reset the PIN herself, so only the recovery is news to her.
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).containsExactly(recovery);
        workflow.acknowledgeNotices.handle(new AcknowledgeAccessNotices(anna, recovery.seq()));
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();

        signInAs(oleg);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).containsExactly(recovery, reset);
        // Ivan recovered himself, but has to hear that somebody else reset his PIN.
        signInAs(subject);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices()))
                .containsExactly(new AccessNotice(reset.seq(), OWNER_PIN_RESET, "Ivan", "Anna", reset.at(), true));
        workflow.acknowledgeNotices.handle(new AcknowledgeAccessNotices(subject, reset.seq()));
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();
        signInAs(staff);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();
        assertThatThrownBy(() -> workflow.acknowledgeNotices.handle(new AcknowledgeAccessNotices(staff, reset.seq())))
                .isInstanceOfSatisfying(
                        DomainException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("access.recovery.notOwner"));
    }

    @Test
    void noticesFollowTheOrderOfEventsEvenWhenTheClockGoesBack() {
        FirstOwner first = setup();
        UserId anna = create("Anna", Role.OWNER);
        workflow.clock.advance(Duration.ofHours(-2));
        workflow.recover.handle(
                new RecoverWithCode(first.actor().userId(), first.code().value(), NEW_PIN));

        signInAs(anna);

        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices()))
                .singleElement()
                .satisfies(notice -> assertThat(notice.kind()).isEqualTo(RECOVERED_WITH_CODE));
    }

    @Test
    void onlyTheSignedInOwnerAcknowledgesTheirOwnNotices() {
        FirstOwner first = setup();
        UserId anna = create("Anna", Role.OWNER);
        workflow.recover.handle(
                new RecoverWithCode(first.actor().userId(), first.code().value(), NEW_PIN));
        signInAs(anna);

        assertThatThrownBy(() -> workflow.acknowledgeNotices.handle(
                        new AcknowledgeAccessNotices(first.actor().userId(), workflow.accessEvents.lastSeq())))
                .isInstanceOf(NotSignedInException.class);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).hasSize(1);
    }

    @Test
    void becomingAnActiveOwnerStartsReadingAtTheCurrentTime() {
        FirstOwner first = setup();
        UserId subject = first.actor().userId();
        UserId promoted = create("Promoted", Role.FRONT_DESK);
        UserId returning = create("Returning", Role.OWNER);
        workflow.deactivate.handle(new DeactivateUser(returning, PIN));
        workflow.clock.advance(Duration.ofHours(1));
        workflow.recover.handle(new RecoverWithCode(subject, first.code().value(), NEW_PIN));
        workflow.clock.advance(Duration.ofHours(1));

        UserId hired = workflow.createUser.handle(new CreateUser("Hired", Set.of(Role.OWNER), PIN, NEW_PIN));
        assertReadsFromNow(hired);
        workflow.updateUser.handle(
                new UpdateUser(promoted, workflow.versionOf(promoted), "Promoted", Set.of(Role.OWNER), NEW_PIN));
        assertReadsFromNow(promoted);
        workflow.reactivate.handle(new ReactivateUser(returning, NEW_PIN));
        assertReadsFromNow(returning);

        for (UserId owner : Set.of(hired, promoted, returning)) {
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
        assertThat(workflow.accessEvents.seenUpTo(legacy.id())).isEmpty();
    }

    @Test
    void anOwnerWhoReturnsLearnsThatTheirPinWasResetMeanwhile() {
        FirstOwner first = setup();
        UserId anna = create("Anna", Role.OWNER);
        workflow.deactivate.handle(new DeactivateUser(anna, PIN));
        workflow.resetPin.handle(new ResetPin(anna, NEW_PIN, PIN));
        var reset = workflow.accessEvents.latest(anna, OWNER_PIN_RESET).orElseThrow();
        workflow.reactivate.handle(new ReactivateUser(anna, PIN));

        signInAs(anna);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices()))
                .containsExactly(new AccessNotice(reset.seq(), OWNER_PIN_RESET, "Anna", "Ivan", reset.at(), true));
        workflow.acknowledgeNotices.handle(new AcknowledgeAccessNotices(anna, reset.seq()));

        workflow.session.actor = first.actor();
        workflow.deactivate.handle(new DeactivateUser(anna, PIN));
        workflow.reactivate.handle(new ReactivateUser(anna, PIN));
        signInAs(anna);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices()))
                .as("read before")
                .isEmpty();
    }

    private void assertReadsFromNow(UserId owner) {
        assertThat(workflow.accessEvents.seenUpTo(owner)).contains(workflow.accessEvents.lastSeq());
    }

    private FirstOwner setup() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        workflow.session.actor = first.actor();
        return first;
    }

    private UserId create(String name, Role role) {
        return workflow.createUser.handle(new CreateUser(name, Set.of(role), PIN, role == Role.OWNER ? PIN : null));
    }

    private void signInAs(UserId user) {
        workflow.signedInAs(workflow.users.get(user));
    }
}
