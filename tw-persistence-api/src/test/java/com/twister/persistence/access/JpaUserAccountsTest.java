package com.twister.persistence.access;

import com.twister.persistence.SqliteJpaTest;
import com.twister.workflow.access.UserAccounts;
import com.twister.workflow.access.UserAccountsContract;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The storage adapter keeps the contract the scenarios rely on. Without a test transaction, so every read goes to the
 * file and not to the persistence context; Spring would not apply one to the inherited test methods anyway.
 */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JpaUserAccountsTest extends UserAccountsContract {

    @Autowired
    private UserAccounts accounts;

    @Autowired
    private DataSource dataSource;

    @BeforeEach
    void emptyTables() {
        var jdbc = new JdbcTemplate(dataSource);
        jdbc.update("DELETE FROM user_account_roles");
        jdbc.update("DELETE FROM user_accounts");
    }

    @Override
    protected UserAccounts accounts() {
        return accounts;
    }
}
