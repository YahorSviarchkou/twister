package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.order.OrdersView;
import com.twister.desktop.shell.ShellView;
import com.twister.desktop.shell.SideMenuState;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

/**
 * The main window with someone signed in: the side panel and the top bar. In a context of its own, closed afterwards:
 * signing in opens the first screen through the context's one navigator, and every shell loaded later takes that
 * screen over. Styled in a scene here and moved into the scene of {@link DesktopContextTest}'s stylesheet check, it
 * made JavaFX resolve looked-up colours before its new parents had their styles, about once in twenty runs.
 */
@SpringBootTest(classes = TwisterDesktopApplication.class, properties = "twister.data-dir=" + ShellLayoutTest.DATA_DIR)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ShellLayoutTest {

    static final String DATA_DIR = "build/test-data/shell-layout";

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
        FxPlatform.start();
    }

    // Each test starts locked with the menu expanded, as a new installation does.
    @AfterEach
    void lockAndExpand() throws Exception {
        var session = context.getBean(DesktopSession.class);
        var sideMenu = context.getBean(SideMenuState.class);
        var task = new FutureTask<>(() -> {
            session.lock();
            if (sideMenu.isCollapsed()) {
                sideMenu.toggle();
            }
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    // Collapsed: 56 wide with icons only. On a low window the top sections scroll, the bottom block stays in sight.
    @Test
    void theSidePanelCollapsesToIconsAndKeepsItsBottomInSightOnALowWindow() throws Exception {
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);
        var sideMenu = context.getBean(SideMenuState.class);
        var messages = context.getBean(FxMessages.class);

        var task = new FutureTask<>(() -> {
            themes.apply();
            var scene = new Scene(views.load(ShellView.class).root(), 1100, 600);
            themes.style(scene);
            session.signIn(new Actor(UserId.newId(), "Ivan Petrov", Set.of(Role.OWNER)));
            var expanded = sidePanel(scene);
            sideMenu.toggle();
            return List.of(expanded, sidePanel(scene));
        });
        Platform.runLater(task);
        var panels = task.get(30, TimeUnit.SECONDS);
        var expanded = panels.getFirst();
        var collapsed = panels.getLast();

        assertThat(expanded.width()).isEqualTo(232);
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
            assertThat(panel.lastBottomItem()).isLessThanOrEqualTo(panel.userBlockTop());
        }
    }

    // One "New order" for every screen: in the top bar, for those who accept orders, and no longer on the orders.
    @Test
    void theTopBarOffersANewOrderToThoseWhoAcceptOrders() throws Exception {
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);

        var task = new FutureTask<>(() -> {
            var shell = views.load(ShellView.class).root();
            Map<Role, Boolean> shown = new LinkedHashMap<>();
            for (Role role : Role.values()) {
                session.signIn(new Actor(UserId.newId(), role.name(), Set.of(role)));
                shown.put(role, shell.lookup("#newOrder").isVisible());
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
            double lastBottomItem,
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
                .filter(ShellLayoutTest::shown)
                .map(node -> ((Text) node).getText())
                .filter(text -> !text.isBlank())
                .toList();
        // The last entry of the bottom section, just above the collapse control.
        Node lastBottomItem = side.lookupAll(".tw-nav-section").stream()
                .reduce((first, second) -> second)
                .map(section -> ((VBox) section).getChildren().getLast())
                .orElseThrow();
        var user = (Region) side.lookup(".tw-user");
        Bounds userBounds = user.localToScene(user.getLayoutBounds());
        return new SidePanel(
                side.getWidth(),
                texts,
                lastBottomItem.localToScene(lastBottomItem.getLayoutBounds()).getMaxY(),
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
}
