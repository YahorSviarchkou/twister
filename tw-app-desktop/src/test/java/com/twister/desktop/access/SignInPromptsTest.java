package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessEventKind;
import com.twister.workflow.access.AccessNotice;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.access.CreateUser;
import com.twister.workflow.access.FirstOwner;
import com.twister.workflow.access.PendingAccessNotices;
import com.twister.workflow.access.RecoverWithCode;
import com.twister.workflow.access.SetUpFirstOwner;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SignInPromptsTest {

    private static final Pin PIN = new Pin("1357");

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInPrompts prompts = new SignInPrompts(
            workflow.issueCode, workflow.pendingNotices, workflow.acknowledgeNotices, session, new DirectBackground());
    private final RecordingWindows windows = new RecordingWindows();

    @Test
    void aNewCodeIsShownBeforeTheAppOpensAndOnlyOnce() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        prompts.showCode(first.actor().userId(), first.code());
        session.signIn(first.actor());

        assertThat(prompts.showsCodeFirst(first.actor())).isTrue();
        prompts.run(first.actor(), session.generation(), windows, () -> windows.shown.add("enter"));

        assertThat(windows.shown).containsExactly("code " + first.code().formatted(), "enter");
        assertThat(prompts.showsCodeFirst(first.actor())).isFalse();
    }

    @Test
    void theAppStaysClosedIfTheSessionWasLockedWhileTheCodeWasShown() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        prompts.showCode(first.actor().userId(), first.code());
        session.signIn(first.actor());
        windows.onCode = session::lock;

        prompts.run(first.actor(), session.generation(), windows, () -> windows.shown.add("enter"));

        assertThat(windows.shown).containsExactly("code " + first.code().formatted());
    }

    @Test
    void aCodeIsNotShownOnceTheSessionOfItsSignInHasPassed() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        prompts.showCode(first.actor().userId(), first.code());
        session.signIn(first.actor());
        long generation = session.generation();
        session.lock();
        session.signIn(first.actor());

        prompts.run(first.actor(), generation, windows, () -> windows.shown.add("enter"));

        assertThat(windows.shown).isEmpty();
    }

    @Test
    void aLateNewCodeIsNotShownAfterALock() {
        var held = new HeldBackground();
        var slowPrompts = new SignInPrompts(
                workflow.issueCode, workflow.pendingNotices, workflow.acknowledgeNotices, session, held);
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        slowPrompts.offerCode(first.actor().userId(), PIN);
        session.signIn(first.actor());
        windows.acceptOffer = true;
        slowPrompts.run(first.actor(), session.generation(), windows, () -> {});

        session.lock();
        session.signIn(first.actor());
        held.finishAll();

        assertThat(windows.shown).containsExactly("offer");
        assertThat(workflow.users.get(first.actor().userId()).recoveryCode())
                .as("the queued request did not run")
                .contains(workflow.recoveryHasher.hash(first.code()));
    }

    @Test
    void whatWasLeftForSomeoneElseIsNotShown() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        session.signIn(first.actor());
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.OWNER), PIN, PIN));
        prompts.showCode(anna, first.code());

        assertThat(prompts.showsCodeFirst(first.actor())).isFalse();
        prompts.run(first.actor(), session.generation(), windows, () -> windows.shown.add("enter"));

        assertThat(windows.shown).containsExactly("enter");
    }

    @Test
    void anOwnerWithoutACodeCreatesOneWithThePinJustTyped() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        prompts.offerCode(first.actor().userId(), PIN);
        session.signIn(first.actor());
        windows.acceptOffer = true;

        prompts.run(first.actor(), session.generation(), windows, () -> windows.shown.add("enter"));

        assertThat(windows.shown).hasSize(3).startsWith("enter", "offer");
        assertThat(windows.shown.get(2))
                .startsWith("code ")
                .isNotEqualTo("code " + first.code().formatted());
        String issued = windows.shown.get(2).substring("code ".length());
        assertThat(workflow.recoveryHasher.matches(
                        RecoveryCode.parse(issued),
                        workflow.users
                                .get(first.actor().userId())
                                .recoveryCode()
                                .orElseThrow()))
                .isTrue();
    }

    @Test
    void laterIssuesNoCodeAndTheOfferIsNotRepeatedInThisSession() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        prompts.offerCode(first.actor().userId(), PIN);
        session.signIn(first.actor());

        prompts.run(first.actor(), session.generation(), windows, () -> {});
        prompts.run(first.actor(), session.generation(), windows, () -> {});

        assertThat(windows.shown).containsExactly("offer");
    }

    @Test
    void anOwnerSeesWhatOthersDidAndAcknowledgesUpToTheNewestShown() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        session.signIn(first.actor());
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.OWNER), PIN, PIN));
        workflow.clock.advance(Duration.ofMinutes(1));
        workflow.recover.handle(
                new RecoverWithCode(first.actor().userId(), first.code().value(), new Pin("2468")));
        Actor annaSignedIn = workflow.users.get(anna).toActor();
        session.signIn(annaSignedIn);
        windows.acknowledge = true;

        prompts.run(annaSignedIn, session.generation(), windows, () -> {});

        assertThat(windows.notices)
                .containsExactly(new AccessNotice(
                        workflow.accessEvents.lastSeq(),
                        AccessEventKind.RECOVERED_WITH_CODE,
                        "Ivan",
                        "Ivan",
                        workflow.clock.instant(),
                        false));
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).isEmpty();
    }

    @Test
    void closingTheNoticesWithoutOkShowsThemAgainNextTime() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        session.signIn(first.actor());
        UserId anna = workflow.createUser.handle(new CreateUser("Anna", Set.of(Role.OWNER), PIN, PIN));
        workflow.clock.advance(Duration.ofMinutes(1));
        workflow.recover.handle(
                new RecoverWithCode(first.actor().userId(), first.code().value(), new Pin("2468")));
        Actor annaSignedIn = workflow.users.get(anna).toActor();
        session.signIn(annaSignedIn);

        prompts.run(annaSignedIn, session.generation(), windows, () -> {});

        assertThat(windows.notices).hasSize(1);
        assertThat(workflow.pendingNotices.handle(new PendingAccessNotices())).hasSize(1);
    }

    @Test
    void otherPeopleGetNoPrompts() {
        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", PIN));
        session.signIn(first.actor());
        UserId oleg = workflow.createUser.handle(new CreateUser("Oleg", Set.of(Role.MECHANIC), PIN));
        Actor olegSignedIn = workflow.users.get(oleg).toActor();
        session.signIn(olegSignedIn);
        prompts.offerCode(oleg, PIN);

        prompts.run(olegSignedIn, session.generation(), windows, () -> windows.shown.add("enter"));

        assertThat(windows.shown).containsExactly("enter");
    }

    private static final class RecordingWindows implements SignInPrompts.Windows {

        final List<String> shown = new ArrayList<>();
        final List<AccessNotice> notices = new ArrayList<>();
        boolean acceptOffer;
        boolean acknowledge;
        Runnable onCode = () -> {};

        @Override
        public void code(UserId owner, RecoveryCode code) {
            shown.add("code " + code.formatted());
            onCode.run();
        }

        @Override
        public boolean offerCode() {
            shown.add("offer");
            return acceptOffer;
        }

        @Override
        public boolean notices(List<AccessNotice> shownNotices) {
            notices.addAll(shownNotices);
            return acknowledge;
        }

        @Override
        public void error(String key) {
            shown.add("error " + key);
        }
    }
}
