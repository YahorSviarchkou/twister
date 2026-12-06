package com.twister.persistence.workshop;

import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.workshop.WorkshopSettings;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link WorkshopSettings} on the one-row table of {@code V9__workshop_settings.sql}, with plain SQL: the first save
 * inserts the row, later ones update it if the version still matches, so a stale save writes nothing.
 */
public class JdbcWorkshopSettings implements WorkshopSettings {

    private final JdbcClient jdbc;

    public JdbcWorkshopSettings(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    @Override
    @Transactional(readOnly = true)
    public Workshop load() {
        return jdbc.sql("SELECT name, address, phone, email, website, tax_id, intake_terms, paper_format, version"
                        + " FROM workshop_settings WHERE id = 1")
                .query(JdbcWorkshopSettings::workshop)
                .optional()
                .orElseGet(Workshop::notSetUp);
    }

    @Override
    @Transactional
    public void save(Workshop workshop) {
        WorkshopDetails details = Objects.requireNonNull(workshop.details(), "details");
        int written = workshop.version() == 0
                ? jdbc.sql("INSERT INTO workshop_settings (id, name, address, phone, email, website, tax_id,"
                                + " intake_terms, paper_format, version) VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?, 1)"
                                + " ON CONFLICT (id) DO NOTHING")
                        .params(values(details, workshop.paperFormat()))
                        .update()
                : jdbc.sql("UPDATE workshop_settings SET name = ?, address = ?, phone = ?, email = ?, website = ?,"
                                + " tax_id = ?, intake_terms = ?, paper_format = ?, version = version + 1"
                                + " WHERE id = 1 AND version = ?")
                        .params(values(details, workshop.paperFormat()))
                        .param(workshop.version())
                        .update();
        if (written == 0) {
            throw new StaleDataException("workshop", workshop.version());
        }
    }

    private static Object[] values(WorkshopDetails details, PaperFormat paperFormat) {
        return new Object[] {
            details.name(),
            details.address(),
            details.phone(),
            details.email(),
            details.website(),
            details.taxId(),
            details.intakeTerms(),
            paperFormat.name()
        };
    }

    private static Workshop workshop(ResultSet row, int number) throws SQLException {
        return new Workshop(
                new WorkshopDetails(
                        row.getString("name"),
                        row.getString("address"),
                        row.getString("phone"),
                        row.getString("email"),
                        row.getString("website"),
                        row.getString("tax_id"),
                        row.getString("intake_terms")),
                PaperFormat.valueOf(row.getString("paper_format")),
                row.getLong("version"));
    }
}
