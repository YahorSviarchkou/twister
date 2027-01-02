package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.customer.Customer;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.shared.Money;
import com.twister.domain.workshop.PaperFormat;
import com.twister.workflow.customer.RegisterCustomer;
import com.twister.workflow.customer.RegisterCustomerHandler;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.stock.AddSpare;
import com.twister.workflow.stock.AddSpareHandler;
import com.twister.workflow.stock.ChangeSpare;
import com.twister.workflow.stock.ChangeSpareHandler;
import com.twister.workflow.workshop.ChangeWorkshop;
import com.twister.workflow.workshop.ChangeWorkshopHandler;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Comparator;
import java.util.Set;
import java.util.stream.Stream;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/** The assembled app stores who added and who last changed a record (TW-251), on a new SQLite file. */
@SpringBootTest(
        classes = TwisterDesktopApplication.class,
        properties = "twister.data-dir=${user.dir}/" + RecordAuthorsTest.DATA_DIR)
class RecordAuthorsTest {

    static final String DATA_DIR = "build/test-data/record-authors";

    private static final Actor ANNA = new Actor(UserId.newId(), "Anna", Set.of(Role.OWNER));
    private static final Actor OLEG = new Actor(UserId.newId(), "Oleg", Set.of(Role.OWNER));

    @Autowired
    private ApplicationContext context;

    @BeforeAll
    static void startAsANewInstallation() throws IOException, InterruptedException {
        Path folder = Path.of(DATA_DIR);
        if (Files.exists(folder)) {
            try (Stream<Path> paths = Files.walk(folder)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        // The session tells the screens about the signed-in person on the FX thread.
        FxPlatform.start();
    }

    @Test
    void everyRecordKeepsWhoAddedItAndWhoChangedItLast() throws SQLException {
        var session = bean(DesktopSession.class);
        session.signIn(ANNA);
        bean(RegisterCustomerHandler.class).handle(new RegisterCustomer("Petrova", "Maria", null, null, null));
        long pads = bean(AddSpareHandler.class).handle(new AddSpare("Pads", null, null, null, new Money(4_500), 5));
        bean(ChangeWorkshopHandler.class).handle(workshop("Spica", 0));

        assertThat(queryFile("SELECT created_by FROM customers")).isEqualTo(id(ANNA));
        assertThat(queryFile("SELECT created_by FROM spares")).isEqualTo(id(ANNA));
        assertThat(queryFile("SELECT changed_by FROM workshop_settings")).isEqualTo(id(ANNA));

        session.signIn(OLEG);
        bean(ChangeSpareHandler.class)
                .handle(new ChangeSpare(pads, 0, "Pads", null, null, null, new Money(5_000), null));
        bean(ChangeWorkshopHandler.class).handle(workshop("Spica 2", 1));

        assertThat(queryFile("SELECT created_by || ' ' || updated_by FROM spares"))
                .isEqualTo(id(ANNA) + " " + id(OLEG));
        assertThat(queryFile("SELECT changed_by FROM workshop_settings WHERE changed_at IS NOT NULL"))
                .isEqualTo(id(OLEG));

        session.lock();
        bean(CustomerDao.class).save(new Customer(CustomerId.newId(), "Sidorov", "Ivan", null, null, null));

        assertThat(queryFile("SELECT created_by FROM customers WHERE surname = 'Sidorov'"))
                .isEqualTo("SYSTEM");
    }

    private static ChangeWorkshop workshop(String name, long version) {
        return new ChangeWorkshop(name, null, null, null, null, null, null, null, PaperFormat.A4, null, version);
    }

    private static String id(Actor actor) {
        return actor.userId().value().toString();
    }

    private <T> T bean(Class<T> type) {
        return context.getBean(type);
    }

    /** Reads the file itself, past every adapter. */
    private String queryFile(String sql) throws SQLException {
        try (var connection = bean(DataSource.class).getConnection();
                var statement = connection.createStatement();
                var rows = statement.executeQuery(sql)) {
            assertThat(rows.next()).isTrue();
            return rows.getString(1);
        }
    }
}
