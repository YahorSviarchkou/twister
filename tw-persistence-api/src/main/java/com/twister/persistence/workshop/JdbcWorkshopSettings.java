package com.twister.persistence.workshop;

import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.Workshop;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.shared.StaleDataException;
import com.twister.workflow.workshop.WorkshopSettings;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;
import javax.sql.DataSource;
import org.springframework.data.domain.AuditorAware;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link WorkshopSettings} on the one-row table of {@code V9__workshop_settings.sql}, with plain SQL, the
 * author and time of the last save ({@code V20__workshop_author.sql}), the currency and the warranty ({@code
 * V25__workshop_currency_and_warranty.sql}): the first save inserts the row, later ones update it if the version still
 * matches, so a stale save writes nothing.
 */
public class JdbcWorkshopSettings implements WorkshopSettings {

    private final JdbcClient jdbc;
    private final AuditorAware<String> auditor;

    public JdbcWorkshopSettings(DataSource dataSource, AuditorAware<String> auditor) {
        this.jdbc = JdbcClient.create(dataSource);
        this.auditor = auditor;
    }

    @Override
    @Transactional(readOnly = true)
    public Workshop load() {
        return jdbc.sql("SELECT name, address, phone, email, website, tax_id, intake_terms, warranty, paper_format,"
                        + " currency, version"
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
                                + " intake_terms, warranty, paper_format, currency, changed_by, changed_at, version)"
                                + " VALUES (1, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)"
                                + " ON CONFLICT (id) DO NOTHING")
                        .params(values(workshop, details))
                        .update()
                : jdbc.sql("UPDATE workshop_settings SET name = ?, address = ?, phone = ?, email = ?, website = ?,"
                                + " tax_id = ?, intake_terms = ?, warranty = ?, paper_format = ?, currency = ?, changed_by = ?, changed_at = ?,"
                                + " version = version + 1"
                                + " WHERE id = 1 AND version = ?")
                        .params(values(workshop, details))
                        .param(workshop.version())
                        .update();
        if (written == 0) {
            throw new StaleDataException("workshop", workshop.version());
        }
    }

    private Object[] values(Workshop workshop, WorkshopDetails details) {
        return new Object[] {
            details.name(),
            details.address(),
            details.phone(),
            details.email(),
            details.website(),
            details.taxId(),
            details.intakeTerms(),
            details.warranty(),
            workshop.paperFormat().name(),
            workshop.currency() == null ? null : workshop.currency().getCurrencyCode(),
            auditor.getCurrentAuditor().orElse(null),
            StoredInstants.format(Instant.now())
        };
    }

    private static Workshop workshop(ResultSet row, int number) throws SQLException {
        String currency = row.getString("currency");
        return new Workshop(
                new WorkshopDetails(
                        row.getString("name"),
                        row.getString("address"),
                        row.getString("phone"),
                        row.getString("email"),
                        row.getString("website"),
                        row.getString("tax_id"),
                        row.getString("intake_terms"),
                        row.getString("warranty")),
                PaperFormat.valueOf(row.getString("paper_format")),
                currency == null ? null : Currency.getInstance(currency),
                row.getLong("version"));
    }
}
