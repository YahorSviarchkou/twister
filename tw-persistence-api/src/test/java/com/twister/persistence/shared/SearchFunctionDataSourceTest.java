package com.twister.persistence.shared;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.persistence.SqliteJpaTest;
import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.sqlite.SQLiteConnection;

/** Without a test transaction, so that each connection comes from the pool. */
@SqliteJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SearchFunctionDataSourceTest {

    @Autowired
    private DataSource dataSource;

    @Test
    void everyPooledConnectionFoldsText() throws SQLException {
        try (Connection first = dataSource.getConnection();
                Connection second = dataSource.getConnection()) {
            assertThat(first.unwrap(SQLiteConnection.class)).isNotSameAs(second.unwrap(SQLiteConnection.class));
            assertThat(fold(first, "'ЁЖИК Petrov'")).isEqualTo("ежик petrov");
            assertThat(fold(second, "'ЁЖИК Petrov'")).isEqualTo("ежик petrov");
        }
    }

    @Test
    void connectionTakenAgainStillFoldsText() throws SQLException {
        for (int checkout = 0; checkout < 3; checkout++) {
            try (Connection connection = dataSource.getConnection()) {
                assertThat(fold(connection, "'Королёв'")).isEqualTo("королев");
            }
        }
    }

    @Test
    void nullStaysNull() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(fold(connection, "NULL")).isNull();
        }
    }

    private static String fold(Connection connection, String literal) throws SQLException {
        try (var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT " + SearchFolding.FUNCTION + "(" + literal + ")")) {
            rows.next();
            return rows.getString(1);
        }
    }
}
