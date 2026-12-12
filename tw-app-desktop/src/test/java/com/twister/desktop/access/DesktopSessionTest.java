package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.NotSignedInException;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DesktopSessionTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);

    @Test
    void useCasesFailWhileLocked() {
        assertThatThrownBy(session::current).isInstanceOf(NotSignedInException.class);

        var anna = new Actor(UserId.newId(), "Anna", Set.of(Role.FRONT_DESK));
        session.signIn(anna);
        assertThat(session.current()).isEqualTo(anna);
        assertThat(session.actorProperty().get()).isEqualTo(anna);

        session.lock();
        assertThat(session.signedIn()).isEmpty();
        assertThat(session.actorProperty().get()).isNull();
        assertThatThrownBy(session::current).isInstanceOf(NotSignedInException.class);
    }

    @Test
    void aFirstPinCountsOnlyForThePersonWhoSetIt() {
        var oleg = new Actor(UserId.newId(), "Oleg", Set.of(Role.MECHANIC));
        session.signInByName(oleg, false);
        assertThat(session.hasPin()).isFalse();
        long olegs = session.generation();

        session.pinSet(olegs);
        assertThat(session.hasPin()).isTrue();
        assertThat(session.signedInByName()).isTrue();
        assertThat(session.isCurrent(olegs)).as("the same session goes on").isTrue();

        session.lock();
        assertThat(session.hasPin()).isFalse();
        session.signInByName(oleg, false);
        session.pinSet(olegs);
        assertThat(session.hasPin()).as("set in a session that has ended").isFalse();

        session.signIn(oleg);
        assertThat(session.hasPin()).isTrue();
    }
}
