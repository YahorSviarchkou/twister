package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.ChangePinDialog;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.FirstRunView;
import com.twister.desktop.access.SignInView;
import com.twister.desktop.access.UserDialog;
import com.twister.desktop.access.UsersView;
import com.twister.desktop.customer.CustomerDialog;
import com.twister.desktop.customer.CustomersView;
import com.twister.desktop.customer.VehicleDialog;
import com.twister.desktop.intake.IntakeView;
import com.twister.desktop.order.CancelOrderDialog;
import com.twister.desktop.order.OrdersView;
import com.twister.desktop.order.card.ApproveEstimateDialog;
import com.twister.desktop.order.card.DueDateDialog;
import com.twister.desktop.order.card.OrderCardView;
import com.twister.desktop.order.card.WorkItemDialog;
import com.twister.desktop.print.IntakePages;
import com.twister.desktop.print.PrintPreviewDialog;
import com.twister.desktop.reference.PriceListView;
import com.twister.desktop.reference.ServiceTypeDialog;
import com.twister.desktop.shared.ui.MoneyLabel;
import com.twister.desktop.shared.ui.SectionHeader;
import com.twister.desktop.shared.ui.StatusChip;
import com.twister.desktop.shell.MenuSection;
import com.twister.desktop.shell.NavigationItem;
import com.twister.desktop.shell.NavigationSection;
import com.twister.desktop.shell.ShellAction;
import com.twister.desktop.shell.ShellView;
import com.twister.desktop.shell.ShellViewModel;
import com.twister.desktop.shell.SideMenuState;
import com.twister.desktop.stock.SpareDialog;
import com.twister.desktop.stock.SparesView;
import com.twister.desktop.workshop.WorkshopView;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.vehicle.VehicleType;
import com.twister.domain.workshop.PaperFormat;
import com.twister.fx.javafx.JavaFxProperties;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.splash.SplashView;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.SetUpFirstOwnerHandler;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.SignInChoicesHandler;
import com.twister.workflow.access.SignInHandler;
import com.twister.workflow.dao.reference.ReferenceDao;
import com.twister.workflow.order.AcceptOrderHandler;
import com.twister.workflow.order.HandOverOrderHandler;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.print.IntakeDocuments;
import com.twister.workflow.service.reference.CountryService;
import com.twister.workflow.shared.CurrentActor;
import com.twister.workflow.vehicle.RegisterVehicleHandler;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.css.CssParser;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.ResolvableType;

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
        // Each reference kind has a DAO of its own: the migrations seed the vehicle types, and no country.
        ReferenceDao<VehicleType> vehicleTypes = context.<ReferenceDao<VehicleType>>getBeanProvider(
                        ResolvableType.forClassWithGenerics(ReferenceDao.class, VehicleType.class))
                .getObject();
        assertThat(vehicleTypes.findAll())
                .extracting(VehicleType::getName)
                .containsExactlyInAnyOrder("BIKE", "KICK_SCOOTER", "E_SCOOTER");
        assertThat(context.getBean(CountryService.class).getAll()).isEmpty();
    }

    @Test
    void aNewInstallationHasNobodyToSignInAs() {
        assertThat(context.getBean(SignInChoicesHandler.class).handle(new SignInChoices()))
                .isEmpty();
    }

    // The intake has no menu entry: the top bar opens it, and Ctrl+N from anywhere for those who accept orders.
    // Collapsing the menu (Ctrl+B) and switching user (Ctrl+L) are everyone's.
    @Test
    void theShellKeysWorkForThoseTheirActionsAllow() {
        var shell = context.getBean(ShellViewModel.class);
        var newOrder = new KeyCodeCombination(KeyCode.N, KeyCombination.SHORTCUT_DOWN);
        var toggleMenu = new KeyCodeCombination(KeyCode.B, KeyCombination.SHORTCUT_DOWN);
        var switchUser = new KeyCodeCombination(KeyCode.L, KeyCombination.SHORTCUT_DOWN);

        for (Role role : Role.values()) {
            var actor = new Actor(UserId.newId(), role.name(), Set.of(role));
            assertThat(shell.menuFor(actor))
                    .flatExtracting(MenuSection::items)
                    .extracting(NavigationItem::screen)
                    .doesNotContain(IntakeView.class);
            assertThat(shell.actionsFor(actor))
                    .extracting(ShellAction::shortcut)
                    .as(role.name())
                    .containsExactlyInAnyOrderElementsOf(
                            role == Role.MECHANIC
                                    ? List.of(toggleMenu, switchUser)
                                    : List.of(newOrder, toggleMenu, switchUser));
        }
    }

    // Collapsed: 56 wide with icons only. On a low window the top sections scroll, the bottom block stays in sight.
    @Test
    void theSidePanelCollapsesToIconsAndKeepsItsBottomInSightOnALowWindow() throws Exception {
        FxPlatform.start();
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);
        var sideMenu = context.getBean(SideMenuState.class);

        var task = new FutureTask<>(() -> {
            themes.apply();
            var scene = new Scene(views.load(ShellView.class).root(), 1100, 600);
            themes.style(scene);
            session.signIn(new Actor(UserId.newId(), "Ivan Petrov", Set.of(Role.OWNER)));
            try {
                var expanded = sidePanel(scene);
                sideMenu.toggle();
                var collapsed = sidePanel(scene);
                return List.of(expanded, collapsed);
            } finally {
                sideMenu.toggle();
                session.lock();
            }
        });
        Platform.runLater(task);
        var panels = task.get(30, TimeUnit.SECONDS);
        var expanded = panels.getFirst();
        var collapsed = panels.getLast();

        assertThat(expanded.width()).isEqualTo(232);
        var messages = context.getBean(FxMessages.class);
        assertThat(expanded.itemTexts())
                .contains(
                        messages.get("navigation.orders"),
                        messages.get("navigation.workshop"),
                        messages.get("shell.menu.collapse"));
        assertThat(collapsed.width()).isEqualTo(56);
        assertThat(collapsed.itemTexts()).isEmpty();
        for (SidePanel panel : panels) {
            assertThat(panel.userBlockHeight()).isEqualTo(48);
            assertThat(panel.userBlockBottom()).isLessThanOrEqualTo(600);
            assertThat(panel.workshopItemBottom()).isLessThanOrEqualTo(panel.userBlockTop());
        }
    }

    // One "New order" for every screen: in the top bar, for those who accept orders, and no longer on the orders.
    @Test
    void theTopBarOffersANewOrderToThoseWhoAcceptOrders() throws Exception {
        FxPlatform.start();
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);

        var task = new FutureTask<>(() -> {
            var shell = views.load(ShellView.class).root();
            Map<Role, Boolean> shown = new LinkedHashMap<>();
            try {
                for (Role role : Role.values()) {
                    session.signIn(new Actor(UserId.newId(), role.name(), Set.of(role)));
                    shown.put(role, shell.lookup("#newOrder").isVisible());
                }
            } finally {
                session.lock();
            }
            return new NewOrder(shown, views.load(OrdersView.class).root().lookup("#newOrder") == null);
        });
        Platform.runLater(task);
        var newOrder = task.get(30, TimeUnit.SECONDS);

        assertThat(newOrder.shown())
                .containsExactlyInAnyOrderEntriesOf(
                        Map.of(Role.OWNER, true, Role.FRONT_DESK, true, Role.MECHANIC, false));
        assertThat(newOrder.notOnTheOrders()).isTrue();
    }

    private record NewOrder(Map<Role, Boolean> shown, boolean notOnTheOrders) {}

    private record SidePanel(
            double width,
            List<String> itemTexts,
            double workshopItemBottom,
            double userBlockTop,
            double userBlockBottom,
            double userBlockHeight) {}

    private static SidePanel sidePanel(Scene scene) {
        Parent root = scene.getRoot();
        root.applyCss();
        root.layout();
        var side = (Region) root.lookup(".tw-side");
        List<String> texts = side.lookupAll(".tw-nav-item").stream()
                .flatMap(item -> item.lookupAll(".text").stream())
                .filter(DesktopContextTest::shown)
                .map(node -> ((Text) node).getText())
                .filter(text -> !text.isBlank())
                .toList();
        // The last entry of the bottom section, just above the collapse control.
        Node workshopItem = side.lookupAll(".tw-nav-section").stream()
                .reduce((first, second) -> second)
                .map(section -> ((VBox) section).getChildren().getLast())
                .orElseThrow();
        var user = (Region) side.lookup(".tw-user");
        Bounds userBounds = user.localToScene(user.getLayoutBounds());
        return new SidePanel(
                side.getWidth(),
                texts,
                workshopItem.localToScene(workshopItem.getLayoutBounds()).getMaxY(),
                userBounds.getMinY(),
                userBounds.getMaxY(),
                user.getHeight());
    }

    private static boolean shown(Node node) {
        for (Node at = node; at != null; at = at.getParent()) {
            if (!at.isVisible()) {
                return false;
            }
        }
        return true;
    }

    // Everyone lands on the orders; administration, at the bottom, is the owner's alone.
    @Test
    void theMenuGroupsTheScreensInSectionsForEachRole() {
        var shell = context.getBean(ShellViewModel.class);
        Map<String, List<Class<?>>> everyone = new LinkedHashMap<>();
        everyone.put(NavigationSection.WORK, List.of(OrdersView.class, CustomersView.class));
        everyone.put(NavigationSection.CATALOGUES, List.of(PriceListView.class, SparesView.class));
        Map<String, List<Class<?>>> owner = new LinkedHashMap<>(everyone);
        owner.put(NavigationSection.ADMINISTRATION, List.of(UsersView.class, WorkshopView.class));

        for (Role role : Role.values()) {
            var actor = new Actor(UserId.newId(), role.name(), Set.of(role));
            Map<String, List<Class<?>>> menu = new LinkedHashMap<>();
            shell.menuFor(actor)
                    .forEach(section -> menu.put(
                            section.section().id(),
                            section.items().stream()
                                    .<Class<?>>map(NavigationItem::screen)
                                    .toList()));

            assertThat(menu).as(role.name()).containsExactlyEntriesOf(role == Role.OWNER ? owner : everyone);
        }
    }

    // The FXML is only read at runtime: a wrong fx:id, handler or key shows up here instead of at the desk.
    @Test
    void everyScreenLoads() throws Exception {
        FxPlatform.start();
        var views = context.getBean(ViewLoader.class);
        var screens = List.of(
                ShellView.class,
                SignInView.class,
                FirstRunView.class,
                UsersView.class,
                UserDialog.class,
                ChangePinDialog.class,
                OrdersView.class,
                CancelOrderDialog.class,
                PriceListView.class,
                ServiceTypeDialog.class,
                SparesView.class,
                SpareDialog.class,
                OrderCardView.class,
                WorkItemDialog.class,
                ApproveEstimateDialog.class,
                DueDateDialog.class,
                CustomersView.class,
                CustomerDialog.class,
                VehicleDialog.class,
                IntakeView.class,
                WorkshopView.class,
                PrintPreviewDialog.class);

        for (Class<?> screen : screens) {
            var task = new FutureTask<>(() -> views.load(screen).root());
            Platform.runLater(task);
            assertThat(task.get(10, TimeUnit.SECONDS))
                    .as(screen.getSimpleName())
                    .isNotNull();
        }
    }

    // CSS mistakes do not fail anything: JavaFX logs them and draws defaults. Its error list catches them here.
    @Test
    void theDesignStylesheetResolvesOverTheThemeWithItsFonts() throws Exception {
        FxPlatform.start();
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);
        var messages = context.getBean(FxMessages.class);

        var task = new FutureTask<>(() -> {
            themes.apply();
            CssParser.errorsProperty().clear();
            for (String stylesheet : themes.stylesheets()) {
                new CssParser().parse(URI.create(stylesheet).toURL());
            }

            List<Node> samples = new ArrayList<>();
            samples.add(views.load(ShellView.class).root());
            samples.add(views.load(UsersView.class).root());
            samples.add(views.load(OrdersView.class).root());
            samples.add(views.load(PriceListView.class).root());
            samples.add(views.load(SparesView.class).root());
            samples.add(views.load(SpareDialog.class).root());
            samples.add(views.load(OrderCardView.class).root());
            samples.add(views.load(WorkItemDialog.class).root());
            samples.add(views.load(CustomersView.class).root());
            samples.add(views.load(IntakeView.class).root());
            samples.add(views.load(WorkshopView.class).root());
            samples.add(views.load(PrintPreviewDialog.class).root());
            Region sheet = new IntakePages(messages)
                    .build(PRINTED, PaperFormat.A4, IntakePages.A4_WIDTH, IntakePages.A4_HEIGHT)
                    .getFirst();
            samples.add(sheet);
            for (OrderStatus status : OrderStatus.values()) {
                var chip = new StatusChip(messages);
                chip.show(status);
                samples.add(chip);
            }
            for (WorkItemStatus status : WorkItemStatus.values()) {
                var chip = new StatusChip(messages);
                chip.show(status);
                samples.add(chip);
            }
            var money = new MoneyLabel(messages.locale());
            money.setMoney(new Money(1_245_000));
            samples.add(money);
            var header = new SectionHeader();
            header.setText("header");
            samples.add(header);
            var table = new TableView<String>();
            table.getColumns().add(new TableColumn<>("column"));
            samples.add(table);

            var scene = new Scene(new VBox(samples.toArray(Node[]::new)), 1100, 720);
            themes.style(scene);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            return new StyledSample(
                    List.copyOf(CssParser.errorsProperty()),
                    money.getFont(),
                    ((Label) header.getChildren().getFirst()).getFont(),
                    ((Label) table.lookup(".column-header .label")).getFont(),
                    ((Label) sheet.lookup(".tw-print-number")).getFont(),
                    ((Label) sheet.lookup(".tw-print-small")).getFont());
        });
        Platform.runLater(task);
        var sample = task.get(30, TimeUnit.SECONDS);

        assertThat(sample.errors()).as("CSS errors").isEmpty();
        // A family name the stylesheet misspells falls back to the system font without a word.
        assertThat(sample.money().getFamily()).isEqualTo("IBM Plex Mono Medm");
        assertThat(sample.title().getFamily()).isEqualTo("IBM Plex Sans SmBld");
        assertThat(sample.columnHeader().getFamily()).isEqualTo("IBM Plex Sans Cond SmBld");
        // Printed documents carry the same fonts, at sizes in points.
        assertThat(sample.printedNumber().getFamily()).isEqualTo("IBM Plex Mono Medm");
        assertThat(sample.printedNumber().getSize()).isEqualTo(22);
        assertThat(sample.printedText().getFamily()).isEqualTo("IBM Plex Sans");
    }

    // Issue 82: the estimate table below took the height and squeezed the findings down to half a line.
    @Test
    void theOrderCardShowsTheWholeFindingsOnALowWindow() throws Exception {
        FxPlatform.start();
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);

        record Diagnosis(double hiddenFindings, double table, double tableMinimum) {}
        var task = new FutureTask<>(() -> {
            themes.apply();
            var scene = new Scene(views.load(OrderCardView.class).root(), 1100, 600);
            themes.style(scene);
            Parent root = scene.getRoot();
            root.applyCss();
            root.layout();
            var findings = (TextArea) root.lookup("#findings");
            findings.setText("Brake fluid empty\nPads worn\nChain stretched\nRear tyre cut\nCable frayed");
            // The rows follow the width the first pass gives the text, which the second pass applies.
            root.layout();
            root.layout();
            // From the text node: the skin settles the size of its content region only on the next pulse.
            var pane = (ScrollPane) findings.lookup(".scroll-pane");
            var content = (Region) pane.getContent();
            var table = (Region) root.lookup("#estimateTable");
            return new Diagnosis(
                    content.lookup(".text").getLayoutBounds().getHeight()
                            + content.snappedTopInset()
                            + content.snappedBottomInset()
                            - pane.getViewportBounds().getHeight(),
                    table.getHeight(),
                    table.minHeight(-1));
        });
        Platform.runLater(task);
        var diagnosis = task.get(30, TimeUnit.SECONDS);

        assertThat(diagnosis.hiddenFindings()).isLessThanOrEqualTo(0.5);
        assertThat(diagnosis.table()).isGreaterThanOrEqualTo(diagnosis.tableMinimum());
    }

    // The starter loads it before the context exists, from the properties: a wrong key, id or style shows up here.
    @Test
    void theSplashLoadsInTheDesignWithATextForEveryPhase() throws Exception {
        FxPlatform.start();
        var splash = context.getBean(JavaFxProperties.class).splash();
        var themes = context.getBean(ThemeManager.class);
        var resources = context.getBean(ResourceBundle.class);
        URL location = context.getResource(splash.view()).getURL();

        var task = new FutureTask<>(() -> {
            themes.apply();
            CssParser.errorsProperty().clear();
            new CssParser()
                    .parse(URI.create(location.toExternalForm())
                            .resolve("Splash.css")
                            .toURL());

            var view = SplashView.load(location, resources, "1.2.3");
            var scene = new Scene(view.root());
            themes.style(scene);
            scene.getRoot().applyCss();
            scene.getRoot().layout();
            return new SplashSample(
                    List.copyOf(CssParser.errorsProperty()),
                    ((Label) scene.getRoot().lookup(".tw-splash-name")).getFont(),
                    ((Label) scene.getRoot().lookup(".tw-splash-version")).getText());
        });
        Platform.runLater(task);
        var sample = task.get(30, TimeUnit.SECONDS);

        assertThat(sample.errors()).as("CSS errors").isEmpty();
        assertThat(sample.name().getFamily()).isEqualTo("IBM Plex Sans SmBld");
        assertThat(sample.version()).isEqualTo("1.2.3");
        assertThat(splash.phases()).isNotEmpty();
        for (String key : splash.phases().values()) {
            assertThat(context.getMessage(key, null, Locale.ENGLISH)).isNotBlank();
            assertThat(context.getMessage(key, null, Locale.of("ru")))
                    .isNotEqualTo(context.getMessage(key, null, Locale.ENGLISH));
        }
    }

    private record SplashSample(List<CssParser.ParseError> errors, Font name, String version) {}

    private static final IntakeDocuments PRINTED = new IntakeDocuments(
            null,
            PaperFormat.A4,
            new OrderNumber(2026, 1),
            LocalDateTime.of(2026, 12, 6, 10, 0),
            "Petrova Anna",
            "Petrova A.",
            null,
            "Blue Merida",
            "BIKE",
            null,
            null,
            "Brakes squeal",
            LocalDate.of(2026, 12, 10));

    private record StyledSample(
            List<CssParser.ParseError> errors,
            Font money,
            Font title,
            Font columnHeader,
            Font printedNumber,
            Font printedText) {}
}
