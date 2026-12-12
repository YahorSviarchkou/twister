package com.twister.desktop.access;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.workflow.access.AccessTestWorkflow;
import org.junit.jupiter.api.Test;

class SignInModeStateTest {

    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final AccessTestWorkflow workflow = new AccessTestWorkflow(session);
    private final HeldBackground held = new HeldBackground();
    private final SignInModeState modes = new SignInModeState(workflow.showSignInMode, session, held);

    @Test
    void aReadThatFinishesAfterASwitchDoesNotUndoIt() {
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        session.signIn(workflow.person("Ivan", "1357", Role.OWNER).toActor());
        workflow.accessSettings.save(new AccessSettings(SignInMode.PIN, 1));
        modes.changed(SignInMode.PIN, 2);

        // The read started at sign-in, but it is answered only now, with what it saw then.
        workflow.accessSettings.save(new AccessSettings(SignInMode.NAME_PICK, 2));
        modes.update(new AccessSettings(SignInMode.NAME_PICK, 1));

        assertThat(modes.mode()).isEqualTo(SignInMode.PIN);
        held.finishAll();
        assertThat(modes.mode()).as("a newer stored version wins").isEqualTo(SignInMode.NAME_PICK);
        assertThat(modes.version()).isEqualTo(3);
    }
}
