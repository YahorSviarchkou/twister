package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.ChangePinDialog;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.FirstRunView;
import com.twister.desktop.access.SignInView;
import com.twister.desktop.access.UserDialog;
import com.twister.desktop.access.UsersView;
import com.twister.desktop.shell.ShellView;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.SignInChoicesHandler;
import com.twister.workflow.access.SignInHandler;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.HandOverOrderHandler;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.service.reference.CountryService;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import com.twister.workflow.vehicle.VehicleTypeService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

/**
 * The assembly starts on an empty data folder: the migrations run on a new SQLite file, Hibernate validates the
 * entities against them, the use cases find their ports and every screen of the sign-in loads. Without the primary
 * stage, which only the launcher opens.
 */
@SpringBootTest(
        classes = TwisterDesktopApplication.class,
        properties = "twister.data-dir=" + DesktopContextTest.DATA_DIR)
class DesktopContextTest {

    static final String DATA_DIR = "build/test-data/desktop-context";

    @Autowired
    private ApplicationContext context;

    // Before the context starts, which opens the database: each run begins as a new installation.
    @BeforeAll
    static void emptyDataFolder() throws IOException {
        Path folder = Path.of(DATA_DIR);
        if (Files.exists(folder)) {
            try (Stream<Path> paths = Files.walk(folder)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    @Test
    void signsPeopleInThroughTheDesktopSession() {
        assertThat(context.getBean(CurrentActor.class)).isInstanceOf(DesktopSession.class);
        assertThat(context.getBeanNamesForType(SignInHandler.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(SetUpFirstOwnerHandler.class)).hasSize(1);
    }

    @Test
    void startsTheOrderWorkflowOnTheDatabase() {
        assertThat(context.getBeanNamesForType(AcceptOrderHandler.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(HandOverOrderHandler.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(RegisterVehicleHandler.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(OrderRepository.class)).hasSize(1);
        // Each reference service gets the DAO of its own type.
        assertThat(context.getBean(VehicleTypeService.class).getAll()).isEmpty();
        assertThat(context.getBean(CountryService.class).getAll()).isEmpty();
    }

    @Test
    void aNewInstallationHasNobodyToSignInAs() {
        assertThat(context.getBean(SignInChoicesHandler.class).handle(new SignInChoices()))
                .isEmpty();
    }

    // The FXML is only read at runtime: a wrong fx:id, handler or key shows up here instead of at the desk.
    @Test
    void everyAccessScreenLoads() throws Exception {
        startFx();
        var views = context.getBean(ViewLoader.class);
        var screens = List.of(
                ShellView.class,
                SignInView.class,
                FirstRunView.class,
                UsersView.class,
                UserDialog.class,
                ChangePinDialog.class);

        for (Class<?> screen : screens) {
            var task = new FutureTask<>(() -> views.load(screen).root());
            Platform.runLater(task);
            assertThat(task.get(10, TimeUnit.SECONDS))
                    .as(screen.getSimpleName())
                    .isNotNull();
        }
    }

    private static void startFx() throws InterruptedException {
        var started = new CountDownLatch(1);
        try {
            Platform.startup(started::countDown);
        } catch (IllegalStateException alreadyRunning) {
            started.countDown();
        }
        assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
        Platform.setImplicitExit(false);
    }
}
