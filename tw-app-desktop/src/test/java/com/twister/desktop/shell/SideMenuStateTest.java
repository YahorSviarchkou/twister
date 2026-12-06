package com.twister.desktop.shell;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SideMenuStateTest {

    @TempDir
    Path folder;

    @Test
    void theNextLaunchFindsTheMenuAsItWasLeft() {
        Path file = folder.resolve("data/shell-state.properties");
        assertThat(new SideMenuState(file).isCollapsed()).as("first launch").isFalse();

        new SideMenuState(file).toggle();
        assertThat(new SideMenuState(file).isCollapsed()).isTrue();

        new SideMenuState(file).toggle();
        assertThat(new SideMenuState(file).isCollapsed()).isFalse();
    }

    // A newer version may keep more in the file; going back to this one must not wipe it.
    @Test
    void keepsTheOtherValuesOfTheFile() throws IOException {
        Path file = folder.resolve("shell-state.properties");
        Files.writeString(file, "other=kept\n");

        new SideMenuState(file).toggle();

        assertThat(Files.readString(file)).contains("other=kept").contains("menu.collapsed=true");
    }

    @Test
    void aDamagedFileStartsExpanded() throws IOException {
        Path file = folder.resolve("shell-state.properties");
        Files.writeString(file, "menu.collapsed=\\u00");

        var state = new SideMenuState(file);

        assertThat(state.isCollapsed()).isFalse();
        state.toggle();
        assertThat(new SideMenuState(file).isCollapsed()).isTrue();
    }
}
