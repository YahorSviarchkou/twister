package com.twister.persistence.workshop;

import com.twister.persistence.SqliteJpaTest;
import com.twister.persistence.SqliteTables;
import com.twister.workflow.workshop.WorkshopSettings;
import com.twister.workflow.workshop.WorkshopSettingsContract;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The storage adapter keeps the contract the scenarios rely on. Without a test transaction, so reads go to the file. */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcWorkshopSettingsTest extends WorkshopSettingsContract {

    @Autowired
    private WorkshopSettings settings;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void emptyTables() {
        SqliteTables.clear(dataSource);
    }

    @Override
    protected WorkshopSettings settings() {
        return settings;
    }
}
