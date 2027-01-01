package com.twister.workflow.access;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserAccount;
import com.twister.domain.access.UserId;
import com.twister.workflow.shared.CurrentActor;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Random;
import java.util.Set;

/**
 * The access use cases wired by hand over in-memory ports, with a clock the test moves. The signed-in person comes
 * from {@link #session}, or from the app's own {@link CurrentActor} when one is given.
 */
public class AccessTestWorkflow {

    public static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    public final InMemoryUserAccounts users = new InMemoryUserAccounts();
    public final FakePinHasher hasher = new FakePinHasher();
    public final FakeRecoveryCodeHasher recoveryHasher = new FakeRecoveryCodeHasher();
    public final InMemoryAccessEvents accessEvents = new InMemoryAccessEvents();
    public final InMemoryAccessSettings accessSettings = new InMemoryAccessSettings();
    public final MovingClock clock = new MovingClock();
    public final Session session = new Session();
    public final SignInAttempts attempts = new SignInAttempts(clock);

    public final SetUpFirstOwnerHandler setUpFirstOwner;
    public final SignInHandler signIn;
    public final SignInChoicesHandler choices;
    public final ShowSignInModeHandler showSignInMode;
    public final ChangeSignInModeHandler changeSignInMode;
    public final SignInByNameHandler signInByName;
    public final SetOwnPinHandler setOwnPin;
    public final PeopleWithoutPinHandler peopleWithoutPin;
    public final ChangeOwnPinHandler changeOwnPin;
    public final SetMissingOwnPinHandler setMissingOwnPin;
    public final ListUsersHandler listUsers;
    public final CreateUserHandler createUser;
    public final UpdateUserHandler updateUser;
    public final ResetPinHandler resetPin;
    public final DeactivateUserHandler deactivate;
    public final ReactivateUserHandler reactivate;
    public final IssueRecoveryCodeHandler issueCode;
    public final RecoverWithCodeHandler recover;
    public final ConfirmRecoveryCodeSavedHandler confirmCode;
    public final PendingAccessNoticesHandler pendingNotices;
    public final AcknowledgeAccessNoticesHandler acknowledgeNotices;

    public AccessTestWorkflow() {
        this(null);
    }

    /** With the app's own session, for example the one of the desktop. */
    public AccessTestWorkflow(CurrentActor appSession) {
        CurrentActor actor = appSession == null ? session : appSession;
        var codes = new RecoveryCodes(recoveryHasher, new Random(41));
        setUpFirstOwner = new SetUpFirstOwnerHandler(users, hasher, codes, accessEvents, clock);
        signIn = new SignInHandler(users, hasher, attempts, accessSettings);
        choices = new SignInChoicesHandler(users, accessEvents, clock, accessSettings);
        showSignInMode = new ShowSignInModeHandler(accessSettings);
        var access = new RolePermissions();
        changeSignInMode = new ChangeSignInModeHandler(
                actor, access, users, hasher, attempts, codes, accessSettings, accessEvents, clock);
        signInByName = new SignInByNameHandler(accessSettings, users);
        setOwnPin = new SetOwnPinHandler(accessSettings, users, hasher);
        changeOwnPin = new ChangeOwnPinHandler(users, hasher, actor, attempts);
        setMissingOwnPin = new SetMissingOwnPinHandler(users, hasher, actor);
        var userChanges = new UserChanges(users, actor, access, accessEvents, hasher, attempts, clock);
        peopleWithoutPin = new PeopleWithoutPinHandler(users, userChanges);
        listUsers = new ListUsersHandler(users, userChanges);
        createUser = new CreateUserHandler(userChanges, hasher, accessSettings);
        updateUser = new UpdateUserHandler(userChanges, accessSettings);
        resetPin = new ResetPinHandler(userChanges, users, hasher);
        deactivate = new DeactivateUserHandler(userChanges);
        reactivate = new ReactivateUserHandler(userChanges, accessSettings);
        issueCode = new IssueRecoveryCodeHandler(actor, users, hasher, attempts, codes, accessEvents, clock);
        recover = new RecoverWithCodeHandler(users, hasher, attempts, codes, accessEvents, clock);
        confirmCode = new ConfirmRecoveryCodeSavedHandler(actor, users, codes);
        pendingNotices = new PendingAccessNoticesHandler(actor, users, accessEvents);
        acknowledgeNotices = new AcknowledgeAccessNoticesHandler(actor, users, accessEvents);
    }

    /** Stores a new active account and returns it as saved. */
    public UserAccount person(String name, String pin, Role... roles) {
        var account = UserAccount.create(UserId.newId(), name, Set.of(roles), hasher.hash(new Pin(pin)));
        users.save(account);
        return users.get(account.id());
    }

    /** Signs the person in to {@link #session}. */
    /** The version the staff list shows for the person now. */
    public long versionOf(UserId id) {
        return users.get(id).version();
    }

    public void signedInAs(UserAccount account) {
        session.actor = users.get(account.id()).toActor();
    }

    /** The signed-in person, set by the test. */
    public static final class Session implements CurrentActor {

        public Actor actor;

        @Override
        public Actor current() {
            if (actor == null) {
                throw new NotSignedInException();
            }
            return actor;
        }
    }

    /** A clock that stands still until the test moves it. */
    public static final class MovingClock extends Clock {

        private Instant now = NOW;

        public void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
