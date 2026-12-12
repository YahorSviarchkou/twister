package com.twister.workflow.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.Actor;
import com.twister.domain.access.Pin;
import com.twister.domain.access.Role;
import com.twister.domain.shared.DomainException;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** On the first start the workshop has no accounts, and the owner sets up their own. */
class FirstRunScenarioTest {

    private final AccessTestWorkflow workflow = new AccessTestWorkflow();

    @Test
    void ownerSetsUpTheirAccountAndCanSignInWithIt() {
        assertThat(workflow.choices.handle(new SignInChoices()).people()).isEmpty();

        FirstOwner first = workflow.setUpFirstOwner.handle(new SetUpFirstOwner(" Ivan ", new Pin("1357")));
        Actor owner = first.actor();

        assertThat(owner.displayName()).isEqualTo("Ivan");
        assertThat(owner.roles()).containsExactly(Role.OWNER);
        assertThat(workflow.choices.handle(new SignInChoices()).people())
                .containsExactly(new UserTile(owner.userId(), "Ivan", true, true, Optional.empty()));
        assertThat(workflow.signIn.handle(new SignIn(owner.userId(), new Pin("1357"))))
                .isEqualTo(new SignInResult.SignedIn(owner, true, true));
        assertThat(workflow.users.get(owner.userId()).recoveryCode())
                .contains(workflow.recoveryHasher.hash(first.code()));
        assertThat(workflow.accessEvents.seenUpTo(owner.userId())).contains(workflow.accessEvents.lastSeq());
        assertThat(workflow.accessEvents.latest(owner.userId(), AccessEventKind.RECOVERY_CODE_ISSUED))
                .hasValueSatisfying(event -> {
                    assertThat(event.actor()).isEqualTo(owner.userId());
                    assertThat(event.at()).isEqualTo(AccessTestWorkflow.NOW);
                });
    }

    @Test
    void nobodyCanSetUpAnotherOwnerLater() {
        workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Ivan", new Pin("1357")));

        assertThatThrownBy(() -> workflow.setUpFirstOwner.handle(new SetUpFirstOwner("Mallory", new Pin("0000"))))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.messageKey()).isEqualTo("access.setup.done"));
        assertThat(workflow.users.all()).hasSize(1);
    }

    @Test
    void ownerNeedsAName() {
        assertThatThrownBy(() -> workflow.setUpFirstOwner.handle(new SetUpFirstOwner(" ", new Pin("1357"))))
                .isInstanceOfSatisfying(
                        DomainException.class, e -> assertThat(e.messageKey()).isEqualTo("access.user.name.missing"));
        assertThat(workflow.users.all()).isEmpty();
    }
}
