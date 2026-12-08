package com.twister.persistence.shared;

import com.twister.workflow.shared.TextFolding;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.sqlite.Function;
import org.sqlite.SQLiteConnection;

/**
 * Hands out connections that know the {@value SearchFolding#FUNCTION} function. SQLite keeps functions per connection,
 * and the pool has no hook for a new connection that runs Java, so the function is added the first time each physical
 * connection is handed out; later checkouts of the same connection only find it in {@link #registered}. Connections
 * to other databases pass through untouched.
 */
public class SearchFunctionDataSource extends DelegatingDataSource {

    // Weak, so that a connection the pool has closed is forgotten.
    private final Set<SQLiteConnection> registered =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    public SearchFunctionDataSource(DataSource target) {
        super(target);
    }

    @Override
    public Connection getConnection() throws SQLException {
        return withFunctions(super.getConnection());
    }

    @Override
    public Connection getConnection(String username, String password) throws SQLException {
        return withFunctions(super.getConnection(username, password));
    }

    private Connection withFunctions(Connection connection) throws SQLException {
        if (!connection.isWrapperFor(SQLiteConnection.class)) {
            return connection;
        }
        // The pool hands a connection to one thread at a time, so no other thread registers on it meanwhile.
        SQLiteConnection physical = connection.unwrap(SQLiteConnection.class);
        if (registered.add(physical)) {
            try {
                Function.create(physical, SearchFolding.FUNCTION, new Fold(), 1, Function.FLAG_DETERMINISTIC);
            } catch (SQLException e) {
                registered.remove(physical);
                connection.close();
                throw e;
            }
        }
        return connection;
    }

    /** {@link TextFolding#fold} in SQL. An instance belongs to one connection, as SQLite binds it to that one. */
    private static final class Fold extends Function {

        @Override
        protected void xFunc() throws SQLException {
            String text = value_text(0);
            if (text == null) {
                result();
            } else {
                result(TextFolding.fold(text));
            }
        }
    }
}
