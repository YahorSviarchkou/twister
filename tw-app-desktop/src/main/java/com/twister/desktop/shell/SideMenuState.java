package com.twister.desktop.shell;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import javafx.beans.property.ReadOnlyBooleanProperty;
import javafx.beans.property.ReadOnlyBooleanWrapper;
import lombok.extern.slf4j.Slf4j;

/**
 * Whether the side menu is collapsed to its icons, remembered on this PC between launches in a properties file of the
 * data folder, next to the window state. One for the app: the shell shows it, and Ctrl+B toggles it from any screen.
 * A damaged or unwritable file costs the remembered state, never the start.
 */
@Slf4j
public class SideMenuState {

    private static final String COLLAPSED = "menu.collapsed";

    private final Path file;
    private final ReadOnlyBooleanWrapper collapsed = new ReadOnlyBooleanWrapper();

    /** @param file where the state is kept, {@code null} to keep it only while the app runs */
    public SideMenuState(Path file) {
        this.file = file;
        collapsed.set(Boolean.parseBoolean(load().getProperty(COLLAPSED)));
    }

    public ReadOnlyBooleanProperty collapsedProperty() {
        return collapsed.getReadOnlyProperty();
    }

    public boolean isCollapsed() {
        return collapsed.get();
    }

    /** Collapses an expanded menu or expands a collapsed one, and remembers it. Call it on the FX thread. */
    public void toggle() {
        collapsed.set(!collapsed.get());
        store();
    }

    private Properties load() {
        var values = new Properties();
        if (file == null) {
            return values;
        }
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            values.load(in);
        } catch (NoSuchFileException e) {
            log.debug("No shell state in {} yet", file);
        } catch (IOException | IllegalArgumentException e) {
            log.warn("Ignoring the unreadable shell state file {}", file, e);
            return new Properties();
        }
        return values;
    }

    private void store() {
        if (file == null) {
            return;
        }
        var values = load();
        values.setProperty(COLLAPSED, Boolean.toString(collapsed.get()));
        Path target = file.toAbsolutePath();
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            try (Writer out = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                values.store(out, "Shell state");
            }
            // Replaced whole, so that a crash while writing cannot leave half a file.
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            log.warn("Cannot save the shell state to {}", target, e);
        }
    }
}
