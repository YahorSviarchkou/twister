package com.twister.persistence.access;

import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.access.AccessSettingsContract;
import com.twister.workflow.access.AccessSettingsStore;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcAccessSettingsTest extends AccessSettingsContract {

    @Autowired
    private AccessSettingsStore settings;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void emptyTables() {
        SqliteTables.clear(dataSource);
    }

    @Override
    protected AccessSettingsStore settings() {
        return settings;
    }
}
