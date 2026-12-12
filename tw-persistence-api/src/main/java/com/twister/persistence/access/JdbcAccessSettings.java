package com.twister.persistence.access;

import com.twister.domain.access.AccessSettings;
import com.twister.domain.access.SignInMode;
import com.twister.workflow.access.AccessSettingsStore;
import com.twister.workflow.shared.StaleDataException;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

public class JdbcAccessSettings implements AccessSettingsStore {

    private final JdbcClient jdbc;

    public JdbcAccessSettings(DataSource dataSource) {
        jdbc = JdbcClient.create(dataSource);
    }

    @Override
    @Transactional(readOnly = true)
    public AccessSettings load() {
        return jdbc.sql("SELECT sign_in_mode, version FROM access_settings WHERE id = 1")
                .query((row, number) ->
                        new AccessSettings(SignInMode.valueOf(row.getString("sign_in_mode")), row.getLong("version")))
                .optional()
                .orElseGet(AccessSettings::defaults);
    }

    @Override
    @Transactional
    public void save(AccessSettings settings) {
        int written = settings.version() == 0
                ? jdbc.sql("""
                        INSERT INTO access_settings (id, sign_in_mode, version) VALUES (1, :mode, 1)
                        ON CONFLICT (id) DO NOTHING
                        """).param("mode", settings.mode().name()).update()
                : jdbc.sql("""
                        UPDATE access_settings SET sign_in_mode = :mode, version = version + 1
                        WHERE id = 1 AND version = :version
                        """)
                        .param("mode", settings.mode().name())
                        .param("version", settings.version())
                        .update();
        if (written == 0) {
            throw new StaleDataException("access.settings", 1);
        }
    }
}
