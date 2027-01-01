package com.twister.persistence.access;

import com.twister.domain.access.Role;
import com.twister.domain.access.SignInMode;
import com.twister.domain.access.UserId;
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.access.AccessEvent;
import com.twister.workflow.access.AccessEventKind;
import com.twister.workflow.access.AccessEvents;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcAccessEvents implements AccessEvents {

    private static final String COLUMNS =
            "id, seq, kind, subject_id, actor_id, at, mode_from, mode_to, roles_from," + " roles_to";

    private static final RowMapper<AccessEvent> EVENT = (row, rowNumber) -> {
        String modeFrom = row.getString("mode_from");
        Optional<AccessEvent.ModeChange> modeChange = modeFrom == null
                ? Optional.empty()
                : Optional.of(new AccessEvent.ModeChange(
                        SignInMode.valueOf(modeFrom), SignInMode.valueOf(row.getString("mode_to"))));
        return new AccessEvent(
                UUID.fromString(row.getString("id")),
                row.getLong("seq"),
                AccessEventKind.valueOf(row.getString("kind")),
                new UserId(UUID.fromString(row.getString("subject_id"))),
                new UserId(UUID.fromString(row.getString("actor_id"))),
                StoredInstants.parse(row.getString("at")),
                modeChange,
                rolesChange(row));
    };

    private static Optional<AccessEvent.RolesChange> rolesChange(ResultSet row) throws SQLException {
        String from = row.getString("roles_from");
        return from == null
                ? Optional.empty()
                : Optional.of(new AccessEvent.RolesChange(roles(from), roles(row.getString("roles_to"))));
    }

    private static Set<Role> roles(String joined) {
        return Stream.of(joined.split(","))
                .filter(name -> !name.isEmpty())
                .map(Role::valueOf)
                .collect(Collectors.toSet());
    }

    private static String joined(Set<Role> roles) {
        return roles.stream().sorted().map(Role::name).collect(Collectors.joining(","));
    }

    private final JdbcClient jdbc;

    public JdbcAccessEvents(DataSource dataSource) {
        jdbc = JdbcClient.create(dataSource);
    }

    // SQLite runs one writer at a time, so the next number is taken and stored in one statement without a race; the
    // unique constraint would refuse a duplicate anyway.
    @Override
    public AccessEvent record(AccessEvent event) {
        jdbc.sql("""
                INSERT INTO access_events
                    (id, seq, kind, subject_id, actor_id, at, mode_from, mode_to, roles_from, roles_to)
                SELECT :id, COALESCE(MAX(seq), 0) + 1, :kind, :subject, :actor, :at, :modeFrom, :modeTo,
                    :rolesFrom, :rolesTo
                FROM access_events
                """)
                .param("id", event.id().toString())
                .param("kind", event.kind().name())
                .param("subject", event.subject().value().toString())
                .param("actor", event.actor().value().toString())
                .param("at", StoredInstants.format(event.at()))
                .param(
                        "modeFrom",
                        event.modeChange().map(change -> change.from().name()).orElse(null))
                .param(
                        "modeTo",
                        event.modeChange().map(change -> change.to().name()).orElse(null))
                .param(
                        "rolesFrom",
                        event.rolesChange().map(change -> joined(change.from())).orElse(null))
                .param(
                        "rolesTo",
                        event.rolesChange().map(change -> joined(change.to())).orElse(null))
                .update();
        long seq = jdbc.sql("SELECT seq FROM access_events WHERE id = :id")
                .param("id", event.id().toString())
                .query(Long.class)
                .single();
        return event.withSeq(seq);
    }

    @Override
    public List<AccessEvent> after(long seq) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM access_events WHERE seq > :after ORDER BY seq")
                .param("after", seq)
                .query(EVENT)
                .list();
    }

    @Override
    public Optional<AccessEvent> latest(UserId subject, AccessEventKind kind) {
        return jdbc.sql("SELECT " + COLUMNS
                        + " FROM access_events WHERE subject_id = :subject AND kind = :kind ORDER BY seq DESC LIMIT 1")
                .param("subject", subject.value().toString())
                .param("kind", kind.name())
                .query(EVENT)
                .optional();
    }

    @Override
    public long lastSeq() {
        return jdbc.sql("SELECT COALESCE(MAX(seq), 0) FROM access_events")
                .query(Long.class)
                .single();
    }

    @Override
    public Optional<Long> seenUpTo(UserId owner) {
        return jdbc.sql("SELECT seen_seq FROM access_notice_reads WHERE user_id = :id")
                .param("id", owner.value().toString())
                .query(Long.class)
                .optional();
    }

    @Override
    public void markSeen(UserId owner, long seq) {
        jdbc.sql("""
                INSERT INTO access_notice_reads (user_id, seen_seq) VALUES (:id, :seq)
                ON CONFLICT (user_id) DO UPDATE SET seen_seq = excluded.seen_seq
                WHERE access_notice_reads.seen_seq < excluded.seen_seq
                """).param("id", owner.value().toString()).param("seq", seq).update();
    }
}
