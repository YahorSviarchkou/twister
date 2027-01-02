package com.twister.desktop.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.TwisterDesktopApplication;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.order.OrderReasonDialog;
import com.twister.desktop.order.OrdersView;
import com.twister.desktop.shell.ShellView;
import com.twister.desktop.shell.SideMenuState;
import com.twister.domain.access.Actor;
import com.twister.domain.access.Role;
import com.twister.domain.access.UserId;
import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.theme.ThemeManager;
import com.twister.fx.javafx.view.ViewLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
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
@SpringBootTest(
        classes = TwisterDesktopApplication.class,
        properties = "twister.data-dir=${user.dir}/" + ShellLayoutTest.DATA_DIR)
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
                .contains(messages.get("navigation.orders"), messages.get("navigation.workshop"));
        assertThat(collapsed.width()).isEqualTo(56);
        assertThat(collapsed.itemTexts()).isEmpty();
        for (SidePanel panel : panels) {
            assertThat(panel.userBlockHeight()).isEqualTo(48);
            assertThat(panel.userBlockBottom()).isLessThanOrEqualTo(600);
            assertThat(panel.lastBottomItem()).isLessThanOrEqualTo(panel.userBlockTop());
        }
    }

    // The person's name and the lock are both 40 high with a gap between them, the lock's icon in its middle.
    @Test
    void theUserBlockButtonsShareTheirHeightAndKeepAGap() throws Exception {
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);

        var task = new FutureTask<>(() -> {
            themes.apply();
            var scene = new Scene(views.load(ShellView.class).root(), 1100, 600);
            themes.style(scene);
            session.signIn(new Actor(UserId.newId(), "Ivan Petrov", Set.of(Role.OWNER)));
            Parent root = scene.getRoot();
            root.applyCss();
            root.layout();
            var name = (Region) root.lookup("#userButton");
            var lock = (Region) root.lookup("#lockButton");
            Bounds nameBounds = name.localToScene(name.getLayoutBounds());
            Bounds lockBounds = lock.localToScene(lock.getLayoutBounds());
            Node icon = lock.lookup(".ikonli-font-icon");
            Bounds iconBounds = icon.localToScene(icon.getLayoutBounds());
            return new UserBlock(
                    nameBounds.getHeight(),
                    lockBounds.getWidth(),
                    lockBounds.getHeight(),
                    lockBounds.getMinX() - nameBounds.getMaxX(),
                    iconBounds.getCenterX() - lockBounds.getCenterX(),
                    iconBounds.getCenterY() - lockBounds.getCenterY());
        });
        Platform.runLater(task);
        var user = task.get(30, TimeUnit.SECONDS);

        assertThat(user.nameHeight()).isEqualTo(40);
        assertThat(user.lockWidth()).isEqualTo(40);
        assertThat(user.lockHeight()).isEqualTo(40);
        assertThat(user.gap()).isEqualTo(4);
        assertThat(user.iconOffsetX()).isBetween(-1.0, 1.0);
        assertThat(user.iconOffsetY()).isBetween(-1.0, 1.0);
    }

    // The person keeps 8 from the panel's edge; collapsed, the avatar sits in the middle like the nav icons, also
    // after the panel has been collapsed and expanded again.
    @Test
    void theUserBlockIsInsetAndCentresTheAvatarWhenCollapsed() throws Exception {
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);
        var sideMenu = context.getBean(SideMenuState.class);

        var task = new FutureTask<>(() -> {
            themes.apply();
            var scene = new Scene(views.load(ShellView.class).root(), 1100, 600);
            themes.style(scene);
            session.signIn(new Actor(UserId.newId(), "Ivan Petrov", Set.of(Role.OWNER)));
            List<double[]> states = new ArrayList<>();
            for (int round = 0; round < 2; round++) {
                states.add(userInset(scene));
                sideMenu.toggle();
                states.add(userInset(scene));
                sideMenu.toggle();
            }
            states.add(userInset(scene));
            return states;
        });
        Platform.runLater(task);
        var states = task.get(30, TimeUnit.SECONDS);

        for (int i = 0; i < states.size(); i++) {
            double[] state = states.get(i);
            assertThat(state[0]).as("left inset").isEqualTo(8);
            if (i % 2 == 1) {
                assertThat(state[1])
                        .as("collapsed avatar off the panel's middle")
                        .isBetween(-1.0, 1.0);
            }
        }
    }

    // The name button's left inset within the panel and the avatar's offset from the panel's middle.
    private static double[] userInset(Scene scene) {
        Parent root = scene.getRoot();
        root.applyCss();
        root.layout();
        var side = (Region) root.lookup(".tw-side");
        var name = (Region) root.lookup("#userButton");
        Node avatar = root.lookup(".tw-avatar");
        Bounds sideBounds = side.localToScene(side.getLayoutBounds());
        Bounds avatarBounds = avatar.localToScene(avatar.getLayoutBounds());
        return new double[] {
            name.localToScene(name.getLayoutBounds()).getMinX() - sideBounds.getMinX(),
            avatarBounds.getCenterX() - sideBounds.getCenterX()
        };
    }

    // A save that ends behind the sign-in screen: what follows waits for its person and never reaches another one.
    @Test
    void whatFollowsADialogFinishedDuringTheLockIsOnlyForItsPerson() throws Exception {
        var ivan = new Actor(UserId.newId(), "Ivan Petrov", Set.of(Role.OWNER));
        var anna = new Actor(UserId.newId(), "Anna Ivanova", Set.of(Role.OWNER));

        assertThat(followedAfterALock(ivan, ivan)).isTrue();
        assertThat(followedAfterALock(ivan, anna)).isFalse();
    }

    private boolean followedAfterALock(Actor before, Actor after) throws Exception {
        var session = context.getBean(DesktopSession.class);
        var dialogs = context.getBean(Dialogs.class);
        var stage = call(() -> {
            context.getBean(ThemeManager.class).apply();
            var window = new Stage();
            window.setScene(new Scene(
                    context.getBean(ViewLoader.class).load(ShellView.class).root(), 1100, 600));
            window.show();
            session.signIn(before);
            return window;
        });
        try {
            var followed = new AtomicBoolean();
            var opener = new FutureTask<Void>(
                    () -> dialogs.showModal(
                            OrderReasonDialog.class, "cancelDialog.title", dialog -> {}, closed -> followed.set(true)),
                    null);
            Platform.runLater(opener);
            call(() -> {
                var dialog = Window.getWindows().stream()
                        .filter(window -> window instanceof Stage shown && shown.getOwner() == stage)
                        .findFirst()
                        .orElseThrow();
                Node root = dialog.getScene().getRoot();
                dialogs.suspend();
                session.lock();
                DialogWindow.close(root);
                return null;
            });
            assertThat(opener.isDone()).isFalse();
            assertThat(followed).isFalse();

            call(() -> {
                session.signIn(after);
                return null;
            });
            opener.get(10, TimeUnit.SECONDS);
            return followed.get();
        } finally {
            call(() -> {
                stage.hide();
                return null;
            });
        }
    }

    private static <T> T call(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }

    private record UserBlock(
            double nameHeight,
            double lockWidth,
            double lockHeight,
            double gap,
            double iconOffsetX,
            double iconOffsetY) {}

    // The control that collapses and expands the side panel ends the panel's header, lined up with the lock below;
    // collapsed, it is alone in the header, in the panel's middle. Its icon, tooltip and accessible text say what a
    // click does next. The top bar no longer has it and starts at its own padding.
    @Test
    void theSidePanelHeaderEndsWithTheMenuToggleInBothStates() throws Exception {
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
            var expanded = menuToggle(scene, sideMenu);
            ((Button) scene.getRoot().lookup("#menuToggle")).fire();
            var collapsed = menuToggle(scene, sideMenu);
            ((Button) scene.getRoot().lookup("#menuToggle")).fire();
            return List.of(expanded, collapsed, menuToggle(scene, sideMenu));
        });
        Platform.runLater(task);
        var toggles = task.get(30, TimeUnit.SECONDS);
        var expanded = toggles.getFirst();
        var collapsed = toggles.get(1);
        var expandedAgain = toggles.getLast();

        String shortcut = messages.get("shell.menu.shortcut");
        String collapse = messages.get("shell.menu.tooltip", messages.get("shell.menu.collapse"), shortcut);
        String expand = messages.get("shell.menu.tooltip", messages.get("shell.menu.expand"), shortcut);
        for (MenuToggle toggle : toggles) {
            assertThat(toggle.lastInSideHeader()).isTrue();
            assertThat(toggle.inTopBar()).isFalse();
            assertThat(toggle.shown()).isTrue();
            assertThat(toggle.focusTraversable()).isTrue();
            assertThat(toggle.topBarInset()).isEqualTo(16);
        }
        assertThat(List.of(expanded.collapsed(), collapsed.collapsed(), expandedAgain.collapsed()))
                .containsExactly(false, true, false);
        for (MenuToggle toggle : List.of(expanded, expandedAgain)) {
            assertThat(toggle.brandShown()).isTrue();
            assertThat(toggle.offsetFromLock()).isBetween(-1.0, 1.0);
            assertThat(toggle.icon()).isEqualTo(Feather.CHEVRONS_LEFT);
            assertThat(toggle.tooltip()).isEqualTo(collapse);
            assertThat(toggle.accessibleText()).isEqualTo(collapse);
        }
        assertThat(collapsed.brandShown()).isFalse();
        assertThat(collapsed.brandManaged()).isFalse();
        assertThat(collapsed.offsetFromPanelMiddle()).isBetween(-1.0, 1.0);
        assertThat(collapsed.icon()).isEqualTo(Feather.CHEVRONS_RIGHT);
        assertThat(collapsed.tooltip()).isEqualTo(expand);
        assertThat(collapsed.accessibleText()).isEqualTo(expand);
    }

    // A menu left collapsed opens collapsed: the shell shows the remembered state as it loads.
    @Test
    void aShellLoadedWithTheMenuCollapsedShowsOnlyTheToggleInTheHeader() throws Exception {
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);
        var sideMenu = context.getBean(SideMenuState.class);

        var task = new FutureTask<>(() -> {
            sideMenu.toggle();
            themes.apply();
            var scene = new Scene(views.load(ShellView.class).root(), 1100, 600);
            themes.style(scene);
            session.signIn(new Actor(UserId.newId(), "Ivan Petrov", Set.of(Role.OWNER)));
            return List.of(menuToggle(scene, sideMenu), sidePanel(scene));
        });
        Platform.runLater(task);
        var shown = task.get(30, TimeUnit.SECONDS);
        var toggle = (MenuToggle) shown.getFirst();
        var panel = (SidePanel) shown.getLast();

        assertThat(panel.width()).isEqualTo(56);
        assertThat(toggle.brandShown()).isFalse();
        assertThat(toggle.offsetFromPanelMiddle()).isBetween(-1.0, 1.0);
        assertThat(toggle.icon()).isEqualTo(Feather.CHEVRONS_RIGHT);
    }

    // Signing in hides the sign-in screen that held the focus; the keys go to the first screen, not to the toggle.
    @Test
    void signingInPutsTheFocusOnTheScreenNotOnTheMenuToggle() throws Exception {
        var themes = context.getBean(ThemeManager.class);
        var views = context.getBean(ViewLoader.class);
        var session = context.getBean(DesktopSession.class);

        var shown = new FutureTask<>(() -> {
            themes.apply();
            var scene = new Scene(views.load(ShellView.class).root(), 1100, 600);
            themes.style(scene);
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
            // Stands in for the field of the sign-in screen, which loads its choices in the background.
            var pin = new TextField();
            ((StackPane) scene.getRoot().lookup("#overlay")).getChildren().setAll(pin);
            pin.requestFocus();
            session.signIn(new Actor(UserId.newId(), "Ivan Petrov", Set.of(Role.FRONT_DESK)));
            return scene;
        });
        Platform.runLater(shown);
        Scene scene = shown.get(30, TimeUnit.SECONDS);
        // Past a few pulses, when the scene would have moved a lost focus to its first control.
        Thread.sleep(500);
        var focus = new FutureTask<>(() -> {
            Node owner = scene.getFocusOwner();
            var screen = ((BorderPane) scene.getRoot().lookup("#content")).getCenter();
            boolean onScreen = descendants(screen).anyMatch(node -> node == owner);
            scene.getWindow().hide();
            return new Focus(owner == null ? null : owner.getId(), onScreen);
        });
        Platform.runLater(focus);
        var result = focus.get(10, TimeUnit.SECONDS);

        assertThat(result.ownerId()).isNotEqualTo("menuToggle");
        assertThat(result.onScreen()).isTrue();
    }

    private record Focus(String ownerId, boolean onScreen) {}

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

    /**
     * The menu toggle as laid out: {@code offsetFromLock} is the horizontal distance between its centre and the lock's,
     * {@code offsetFromPanelMiddle} between its centre and the side panel's, and {@code topBarInset} where the top
     * bar's first child starts within the top bar.
     */
    private record MenuToggle(
            boolean collapsed,
            boolean lastInSideHeader,
            boolean inTopBar,
            boolean shown,
            boolean focusTraversable,
            boolean brandShown,
            boolean brandManaged,
            double offsetFromLock,
            double offsetFromPanelMiddle,
            double topBarInset,
            Ikon icon,
            String tooltip,
            String accessibleText) {}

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
        // The last entry of the bottom section, just above the person.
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

    private static MenuToggle menuToggle(Scene scene, SideMenuState sideMenu) {
        Parent root = scene.getRoot();
        root.applyCss();
        root.layout();
        var topBar = (Parent) root.lookup(".tw-topbar");
        var header = (Parent) root.lookup(".tw-side-header");
        var toggle = (Button) root.lookup("#menuToggle");
        var side = (Region) root.lookup(".tw-side");
        var lock = (Region) root.lookup("#lockButton");
        Node brandMark = root.lookup(".tw-brand-mark");
        Node brandText = root.lookup(".tw-brand-text");
        double toggleCentre = toggle.localToScene(toggle.getLayoutBounds()).getCenterX();
        return new MenuToggle(
                sideMenu.isCollapsed(),
                header.getChildrenUnmodifiable().getLast() == toggle,
                descendants(topBar).anyMatch(node -> node == toggle),
                shown(toggle),
                toggle.isFocusTraversable(),
                shown(brandMark) || shown(brandText),
                brandMark.isManaged() || brandText.isManaged(),
                toggleCentre - lock.localToScene(lock.getLayoutBounds()).getCenterX(),
                toggleCentre - side.localToScene(side.getLayoutBounds()).getCenterX(),
                topBar.getChildrenUnmodifiable().getFirst().getBoundsInParent().getMinX(),
                ((FontIcon) toggle.getGraphic()).getIconCode(),
                toggle.getTooltip().getText(),
                toggle.getAccessibleText());
    }

    private static Stream<Node> descendants(Node node) {
        return node instanceof Parent parent
                ? Stream.concat(
                        Stream.of(node),
                        parent.getChildrenUnmodifiable().stream().flatMap(ShellLayoutTest::descendants))
                : Stream.of(node);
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
