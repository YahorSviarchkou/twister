package com.twister.workflow.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.SignInMode;
import com.twister.workflow.shared.StaleDataException;
import org.junit.jupiter.api.Test;

public abstract class AccessSettingsContract {

    protected abstract AccessSettingsStore settings();

    @Test
    void anEmptyStoreDefaultsToPin() {
        assertThat(settings().load()).isEqualTo(new AccessSettings(SignInMode.PIN, 0));
    }

    @Test
    void aSaveAdvancesTheVersionAndStaleSavesChangeNothing() {
        AccessSettingsStore store = settings();
        store.save(new AccessSettings(SignInMode.NAME_PICK, 0));
        assertThat(store.load()).isEqualTo(new AccessSettings(SignInMode.NAME_PICK, 1));

        assertStaleSave(store, 0);
        assertThat(store.load()).isEqualTo(new AccessSettings(SignInMode.NAME_PICK, 1));

        store.save(new AccessSettings(SignInMode.PIN, 1));
        assertStaleSave(store, 1);
        assertStaleSave(store, 3);
        assertThat(store.load()).isEqualTo(new AccessSettings(SignInMode.PIN, 2));
    }

    private static void assertStaleSave(AccessSettingsStore store, long version) {
        assertThatThrownBy(() -> store.save(new AccessSettings(SignInMode.NAME_PICK, version)))
                .isInstanceOfSatisfying(
                        StaleDataException.class,
                        error -> assertThat(error.messageKey()).isEqualTo("access.settings.stale"));
    }
}
