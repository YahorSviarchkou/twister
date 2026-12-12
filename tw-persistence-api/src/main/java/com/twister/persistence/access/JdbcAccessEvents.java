package com.twister.persistence.access;

import com.twister.domain.access.UserId;
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.access.AccessEvent;
import com.twister.workflow.access.AccessEventKind;
import com.twister.workflow.access.AccessEvents;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

public class JdbcAccessEvents implements AccessEvents {

    private static final RowMapper<AccessEvent> EVENT = (row, rowNumber) -> new AccessEvent(
            UUID.fromString(row.getString("id")),
            AccessEventKind.valueOf(row.getString("kind")),
            new UserId(UUID.fromString(row.getString("subject_id"))),
            new UserId(UUID.fromString(row.getString("actor_id"))),
            StoredInstants.parse(row.getString("at")));

    private final JdbcClient jdbc;

    public JdbcAccessEvents(DataSource dataSource) {
        jdbc = JdbcClient.create(dataSource);
    }

    @Override
    public void record(AccessEvent event) {
        jdbc.sql("""
                INSERT INTO access_events (id, kind, subject_id, actor_id, at)
                VALUES (:id, :kind, :subject, :actor, :at)
                """)
                .param("id", event.id().toString())
                .param("kind", event.kind().name())
                .param("subject", event.subject().value().toString())
                .param("actor", event.actor().value().toString())
                .param("at", StoredInstants.format(event.at()))
                .update();
    }

    @Override
    public List<AccessEvent> since(Instant instant) {
        return jdbc.sql(
                        "SELECT id, kind, subject_id, actor_id, at FROM access_events WHERE at > :after ORDER BY at, id")
                .param("after", StoredInstants.format(instant))
                .query(EVENT)
                .list();
    }

    @Override
    public Optional<AccessEvent> latest(UserId subject, AccessEventKind kind) {
        return jdbc.sql("""
                SELECT id, kind, subject_id, actor_id, at FROM access_events
                WHERE subject_id = :subject AND kind = :kind ORDER BY at DESC, id DESC LIMIT 1
                """)
                .param("subject", subject.value().toString())
                .param("kind", kind.name())
                .query(EVENT)
                .optional();
    }

    @Override
    public Optional<Instant> seenUntil(UserId owner) {
        return jdbc.sql("SELECT seen_until FROM access_notice_reads WHERE user_id = :id")
                .param("id", owner.value().toString())
                .query(String.class)
                .optional()
                .map(StoredInstants::parse);
    }

    @Override
    public void markSeen(UserId owner, Instant until) {
        jdbc.sql("""
                INSERT INTO access_notice_reads (user_id, seen_until) VALUES (:id, :until)
                ON CONFLICT (user_id) DO UPDATE SET seen_until = excluded.seen_until
                WHERE access_notice_reads.seen_until < excluded.seen_until
                """)
                .param("id", owner.value().toString())
                .param("until", StoredInstants.format(until))
                .update();
    }
}
