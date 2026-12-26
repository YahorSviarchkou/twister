package com.twister.desktop.backup;

import com.twister.desktop.shared.Background;
import com.twister.workflow.backup.DatabaseCopy;
import com.twister.workflow.backup.ListDatabaseCopies;
import com.twister.workflow.backup.ListDatabaseCopiesHandler;
import com.twister.workflow.backup.PrepareRestore;
import com.twister.workflow.backup.PrepareRestoreHandler;
import java.nio.file.Path;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Scope;
import org.springframework.stereotype.Component;

/** Choosing the copy that replaces the database at the next start. */
@Component
@Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
public class RestoreViewModel {

    private final ListDatabaseCopiesHandler list;
    private final PrepareRestoreHandler prepare;
    private final Background background;

    private final ObservableList<DatabaseCopy> copies = FXCollections.observableArrayList();
    private final ReadOnlyBooleanWrapper busy = new ReadOnlyBooleanWrapper();
    private final ReadOnlyBooleanWrapper prepared = new ReadOnlyBooleanWrapper();
    private final ReadOnlyStringWrapper errorKey = new ReadOnlyStringWrapper();

    public RestoreViewModel(ListDatabaseCopiesHandler list, PrepareRestoreHandler prepare, Background background) {
        this.list = list;
        this.prepare = prepare;
        this.background = background;
    }

    public void load() {
        background.run(
                () -> list.handle(new ListDatabaseCopies()),
                copies::setAll,
                refused -> errorKey.set(refused.messageKey()));
    }

    public void restore(Path file) {
        if (busy.get()) {
            return;
        }
        busy.set(true);
        errorKey.set(null);
        background.run(
                () -> {
                    prepare.handle(new PrepareRestore(file));
                    return null;
                },
                done -> {
                    busy.set(false);
                    prepared.set(true);
                },
                refused -> {
                    busy.set(false);
                    errorKey.set(refused.messageKey());
                },
                () -> busy.set(false));
    }

    /** The newest first. */
    public ObservableList<DatabaseCopy> copies() {
        return copies;
    }

    public ReadOnlyBooleanProperty busyProperty() {
        return busy.getReadOnlyProperty();
    }

    /** Whether the next start restores the chosen copy, so the app has to close now. */
    public ReadOnlyBooleanProperty preparedProperty() {
        return prepared.getReadOnlyProperty();
    }

    /** The message key of the last problem, {@code null} if there is none. */
    public ReadOnlyStringProperty errorKeyProperty() {
        return errorKey.getReadOnlyProperty();
    }
}
