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
import java.util.Set;

/** The access use cases wired by hand over in-memory ports, with a clock the test moves and a session it sets. */
class AccessTestWorkflow {

    static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");

    final InMemoryUserAccounts users = new InMemoryUserAccounts();
    final FakePinHasher hasher = new FakePinHasher();
    final MovingClock clock = new MovingClock();
    final Session session = new Session();
    final SignInAttempts attempts = new SignInAttempts(clock);

    final SetUpFirstOwnerHandler setUpFirstOwner = new SetUpFirstOwnerHandler(users, hasher);
    final SignInHandler signIn = new SignInHandler(users, hasher, attempts);
    final SignInChoicesHandler choices = new SignInChoicesHandler(users);
    final ChangeOwnPinHandler changeOwnPin = new ChangeOwnPinHandler(users, hasher, session);

    final UserChanges userChanges = new UserChanges(users, session, new RolePermissions());
    final ListUsersHandler listUsers = new ListUsersHandler(users, userChanges);
    final CreateUserHandler createUser = new CreateUserHandler(userChanges, hasher);
    final UpdateUserHandler updateUser = new UpdateUserHandler(userChanges);
    final ResetPinHandler resetPin = new ResetPinHandler(userChanges, hasher);
    final DeactivateUserHandler deactivate = new DeactivateUserHandler(userChanges);
    final ReactivateUserHandler reactivate = new ReactivateUserHandler(userChanges);

    /** Stores a new active account and returns it as saved. */
    UserAccount person(String name, String pin, Role... roles) {
        var account = UserAccount.create(UserId.newId(), name, Set.of(roles), hasher.hash(new Pin(pin)));
        users.save(account);
        return users.get(account.id());
    }

    /** Signs the person in as the session of the app would. */
    void signedInAs(UserAccount account) {
        session.actor = users.get(account.id()).toActor();
    }

    static final class Session implements CurrentActor {

        Actor actor;

        @Override
        public Actor current() {
            if (actor == null) {
                throw new NotSignedInException();
            }
            return actor;
        }
    }

    static final class MovingClock extends Clock {

        private Instant now = NOW;

        void advance(Duration duration) {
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
