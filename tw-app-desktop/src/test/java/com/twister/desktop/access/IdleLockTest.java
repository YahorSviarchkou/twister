package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.DirectBackground;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.workflow.access.AccessTestWorkflow;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class IdleLockTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final SignInModeState modes = new SignInModeState(workflow.showSignInMode, session, new DirectBackground());
    private final IdleLock lock = new IdleLock(session, modes, null, new AccessProperties(Duration.ofMinutes(10)));

    @Test
    void locksAfterIdleTimeOnlyInPinMode() {
        var anna = workflow.person("Anna", "2468", Role.FRONT_DESK);
        assertThat(lock.due()).as("nobody signed in").isFalse();

        session.signIn(anna.toActor());
        assertThat(lock.due()).isTrue();

        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        session.lock();
        session.signIn(anna.toActor());
        assertThat(lock.due()).as("the mode is read again at sign-in").isFalse();
    }

    @Test
    void followsTheModeTheOwnerSwitchesTo() {
        session.signIn(workflow.person("Ivan", "1357", Role.OWNER).toActor());

        modes.changed(SignInMode.NAME_PICK, 1);

        assertThat(lock.due()).isFalse();
    }
}
