package com.twister.desktop.backup;

import com.twister.desktop.shared.Background;
import com.twister.domain.access.Permission;
import com.twister.workflow.access.AccessPolicy;
import com.twister.workflow.access.NotSignedInException;
import com.twister.workflow.backup.BackupStatus;
import com.twister.workflow.backup.ChangeBackupFolder;
import com.twister.workflow.backup.ChangeBackupFolderHandler;
import com.twister.workflow.backup.CopyDatabaseNow;
import com.twister.workflow.backup.CopyDatabaseNowHandler;
import com.twister.workflow.backup.ShowBackups;
import com.twister.workflow.backup.ShowBackupsHandler;
import com.twister.workflow.shared.CurrentActor;
import java.nio.file.Path;
import java.time.Clock;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/**
 * Where the copies of the database go, for the owner: the settings section shows both places and changes the second
 * one, the summary only warns once copying has not worked for two days (tw-docs/adr/0009).
 */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class BackupSettingsViewModel {

    private final ShowBackupsHandler show;
    private final CopyDatabaseNowHandler copyNow;
    private final ChangeBackupFolderHandler changeFolder;
    private final AccessPolicy access;
    private final CurrentActor actor;
    private final Clock clock;
    private final Background background;

    private final ReadOnlyObjectWrapper<BackupStatus> status = new ReadOnlyObjectWrapper<>();
    private final ReadOnlyBooleanWrapper shown = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper overdue = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyStringWrapper errorKey = new ReadOnlyStringWrapper();
    private final ReadOnlyStringWrapper doneKey = new ReadOnlyStringWrapper();
    // An answer to an older request is dropped: someone else may have signed in since.
    private int latest;

    public BackupSettingsViewModel(
            ShowBackupsHandler show,
            CopyDatabaseNowHandler copyNow,
            ChangeBackupFolderHandler changeFolder,
            AccessPolicy access,
            CurrentActor actor,
            Clock clock,
            Background background) {
        this.show = show;
        this.copyNow = copyNow;
        this.changeFolder = changeFolder;
        this.access = access;
        this.actor = actor;
        this.clock = clock;
        this.background = background;
    }

    /** Reads the status for a person who may see it; for the others nothing is shown. */
    public void load() {
        if (!allowed()) {
            latest++;
            busy.set(false);
            shown.set(false);
            overdue.set(false);
            return;
        }
        run(() -> show.handle(new ShowBackups()), read -> null);
    }

    public void copyNow() {
        run(
                () -> copyNow.handle(new CopyDatabaseNow()),
                made -> made.main().failingSince() != null
                                || made.second() != null && made.second().failingSince() != null
                        ? null
                        : "backups.copied");
        // A failure is told by the state of the place, which stays; a message would only repeat it.
    }

    /** @param folder {@code null} to stop using the second folder */
    public void useSecondFolder(Path folder) {
        run(
                () -> changeFolder.handle(new ChangeBackupFolder(folder)),
                changed -> folder == null ? "backups.second.stopped" : "backups.second.used");
    }

    private void run(Supplier<BackupStatus> work, Function<BackupStatus, String> done) {
        if (busy.get()) {
            return;
        }
        int request = ++latest;
        busy.set(true);
        errorKey.set(null);
        doneKey.set(null);
        background.run(
                work,
                read -> answered(request, () -> {
                    show(read);
                    doneKey.set(done.apply(read));
                }),
                refused -> answered(request, () -> errorKey.set(refused.messageKey())),
                () -> answered(request, () -> {}));
    }

    private void answered(int request, Runnable show) {
        if (request == latest) {
            busy.set(false);
            show.run();
        }
    }

    private void show(BackupStatus read) {
        status.set(read);
        shown.set(read.main() != null);
        overdue.set(read.overdue(clock.instant()));
    }

    // Nobody signed in: the screen loads behind the lock.
    private boolean allowed() {
        try {
            return access.allows(actor.current(), Permission.WORKSHOP_MANAGE);
        } catch (NotSignedInException locked) {
            return false;
        }
    }

    /** What was last read, {@code null} before that. */
    public ReadOnlyObjectProperty<BackupStatus> statusProperty() {
        return status.getReadOnlyProperty();
    }

    /** Whether there is something to show: the person may see it and the app makes copies. */
    public ReadOnlyBooleanProperty shownProperty() {
        return shown.getReadOnlyProperty();
    }

    /** Whether the owner has to act: a place has had no good copy for two days. */
    public ReadOnlyBooleanProperty overdueProperty() {
        return overdue.getReadOnlyProperty();
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public ReadOnlyStringProperty errorKeyProperty() {
        return errorKey.getReadOnlyProperty();
    }

    /** The message key of the last success, set again for each one. */
    public ReadOnlyStringProperty doneKeyProperty() {
        return doneKey.getReadOnlyProperty();
    }
}
