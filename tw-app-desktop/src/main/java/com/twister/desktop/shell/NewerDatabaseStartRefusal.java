package com.twister.desktop.shell;

import com.twister.fx.javafx.StartRefusedException;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.shared.NewerDatabaseException;
import com.twister.workflow.shared.NewerDatabaseRefusal;
import org.springframework.stereotype.Component;

/**
 * Tells the user to update the app instead of opening a database from a newer version (tw-docs/adr/0009). Unlike
 * the refusals before the context, it is translated by the context's own messages, which exist by the time the
 * database is checked.
 */
@Component
class NewerDatabaseStartRefusal implements NewerDatabaseRefusal {

    static final String MESSAGE = "startup.newerDatabase";

    private final FxMessages messages;

    NewerDatabaseStartRefusal(FxMessages messages) {
        this.messages = messages;
    }

    @Override
    public RuntimeException refuse(NewerDatabaseException newer) {
        var refused = new StartRefusedException(
                messages.get("shell.title"), messages.get(MESSAGE, newer.databaseVersion(), newer.knownVersion()));
        refused.initCause(newer);
        return refused;
    }
}
