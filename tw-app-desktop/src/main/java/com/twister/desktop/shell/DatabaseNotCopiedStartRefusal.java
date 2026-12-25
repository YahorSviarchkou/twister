package com.twister.desktop.shell;

import com.twister.fx.javafx.StartRefusedException;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.shared.DatabaseNotCopiedException;
import com.twister.workflow.shared.DatabaseNotCopiedRefusal;
import org.springframework.stereotype.Component;

/** Tells the user why an update did not touch the database: there was no copy to go back to (tw-docs/adr/0009). */
@Component
class DatabaseNotCopiedStartRefusal implements DatabaseNotCopiedRefusal {

    static final String MESSAGE = "startup.databaseNotCopied";

    private final FxMessages messages;

    DatabaseNotCopiedStartRefusal(FxMessages messages) {
        this.messages = messages;
    }

    @Override
    public RuntimeException refuse(DatabaseNotCopiedException failure) {
        return new StartRefusedException(
                messages.get("shell.title"),
                messages.get(MESSAGE, failure.directory().toString()),
                failure);
    }
}
