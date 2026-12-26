package com.twister.desktop.backup;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.shared.Background;
import com.twister.desktop.shared.DirectBackground;
import com.twister.desktop.shared.FailingBackground;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.workflow.access.AccessTestWorkflow;
import com.twister.workflow.backup.BackupTestWorkflow;
import com.twister.workflow.backup.DatabaseCopy;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RestoreViewModelTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final DatabaseCopy COPY = new DatabaseCopy(Path.of("copy.db"), NOW);

    private final AccessTestWorkflow.Session session = new AccessTestWorkflow.Session();
    private final BackupTestWorkflow workflow = new BackupTestWorkflow(session, Clock.fixed(NOW, ZoneOffset.UTC));
    private final RestoreViewModel model = modelOn(new DirectBackground());

    @BeforeEach
    void ownerIsSignedIn() {
        session.actor = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));
        workflow.restores.copies.add(COPY);
    }

    @Test
    void theChosenCopyWaitsForTheNextStart() {
        model.load();
        assertThat(model.copies()).containsExactly(COPY);

        model.restore(COPY.file());

        assertThat(model.preparedProperty().get()).isTrue();
        assertThat(workflow.restores.prepared).isEqualTo(COPY.file());
    }

    @Test
    void aRefusedFileSaysWhyAndAnotherCanBeChosen() {
        Path damaged = Path.of("damaged.db");
        workflow.restores.damaged.add(damaged);

        model.restore(damaged);

        assertThat(model.errorKeyProperty().get()).isEqualTo("backup.restore.damaged");
        assertThat(model.preparedProperty().get()).isFalse();

        model.restore(COPY.file());

        assertThat(model.errorKeyProperty().get()).isNull();
        assertThat(model.preparedProperty().get()).isTrue();
    }

    @Test
    void afterAnUnexpectedFailureTheButtonWorksAgain() {
        var broken = modelOn(new FailingBackground());

        broken.restore(COPY.file());

        assertThat(broken.busyProperty().get()).isFalse();
        assertThat(broken.preparedProperty().get()).isFalse();
    }

    private RestoreViewModel modelOn(Background background) {
        return new RestoreViewModel(workflow.copies, workflow.prepareRestore, background);
    }
}
