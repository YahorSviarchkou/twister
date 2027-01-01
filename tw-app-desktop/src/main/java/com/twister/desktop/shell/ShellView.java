package com.twister.desktop.shell;

import com.twister.desktop.access.AccessNoticesDialog;
import com.twister.desktop.access.ChangePinDialog;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.FirstRunView;
import com.twister.desktop.access.NewRecoveryCodeDialog;
import com.twister.desktop.access.RecoveryCodeDialog;
import com.twister.desktop.access.RecoveryCodeOfferDialog;
import com.twister.desktop.access.SignInPrompts;
import com.twister.desktop.access.SignInView;
import com.twister.desktop.shared.IntakeStarter;
import com.twister.desktop.shared.OrderOpener;
import com.twister.desktop.shell.NavigationSection.Placement;
import com.twister.domain.access.Actor;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserId;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.dialog.Notifier;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.fx.javafx.view.View;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.AccessNotice;
import com.twister.workflow.access.SignInChoices;
import java.text.ListFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.kordamp.ikonli.feather.Feather;
import org.kordamp.ikonli.javafx.FontIcon;
import org.springframework.beans.factory.ObjectProvider;

/**
 * The main window: a full-height side panel with the brand, a menu of the {@link NavigationItem} beans the signed-in
 * person may open under the captions of their {@link NavigationSection}s (those {@linkplain Placement#BOTTOM pinned to
 * the bottom} above the person), the person with their session's actions, a top bar for global actions (a new order
 * through the {@link IntakeStarter}, if the app has one), the keys of the {@link ShellAction} beans they may use, and
 * the area of the current screen. The side panel collapses to its icons ({@link SideMenuState}) through the control
 * at the right end of its header, which takes the brand's place while collapsed. While nobody is signed in, the
 * sign-in screen covers everything (tw-docs/adr/0010).
 */
@FxView
public class ShellView {

    private static final KeyCombination FIND_ORDER = new KeyCodeCombination(KeyCode.F, KeyCombination.SHORTCUT_DOWN);
    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");
    private static final PseudoClass COLLAPSED = PseudoClass.getPseudoClass("collapsed");
    private static final Insets DIVIDER_MARGIN = new Insets(10, 14, 10, 14);

    private final ShellViewModel model;
    private final Notifier notifier;
    private final DesktopSession session;
    private final SignInPrompts prompts;
    private final Navigator navigator;
    private final ViewLoader views;
    private final Dialogs dialogs;
    private final FxMessages messages;

    @FXML
    private BorderPane shell;

    @FXML
    private BorderPane content;

    @FXML
    private VBox sidePanel;

    @FXML
    private StackPane brandMark;

    @FXML
    private VBox brandText;

    @FXML
    private Label workshopName;

    @FXML
    private VBox menu;

    @FXML
    private VBox bottomMenu;

    @FXML
    private Button userButton;

    @FXML
    private Label initials;

    @FXML
    private VBox userText;

    @FXML
    private Label userName;

    @FXML
    private Label userRole;

    @FXML
    private ContextMenu userMenu;

    @FXML
    private MenuItem pinItem;

    @FXML
    private MenuItem renewRecoveryCode;

    @FXML
    private Button lockButton;

    @FXML
    private Button menuToggle;

    @FXML
    private FontIcon menuToggleIcon;

    @FXML
    private Button newOrder;

    @FXML
    private TextField findOrder;

    @FXML
    private StackPane overlay;

    private final Map<NavigationItem, Button> menuButtons = new LinkedHashMap<>();
    // The caption and the divider of each section: one shows while expanded, the other while collapsed.
    private final List<Node> captions = new ArrayList<>();
    private final List<Node> dividers = new ArrayList<>();
    private final Tooltip userTooltip = new Tooltip();
    private final Tooltip menuToggleTooltip = new Tooltip();
    private List<ShellAction> actions = List.of();
    private final SignInPrompts.Windows promptWindows = new PromptWindows();

    public ShellView(
            Notifier notifier,
            ShellViewModel model,
            DesktopSession session,
            SignInPrompts prompts,
            Navigator navigator,
            ViewLoader views,
            Dialogs dialogs,
            FxMessages messages,
            ObjectProvider<IntakeStarter> intake,
            ObjectProvider<OrderOpener> orders) {
        this.notifier = notifier;
        this.model = model;
        model.setIntakeStarter(intake.getIfAvailable());
        model.setOrderOpener(orders.getIfAvailable());
        this.session = session;
        this.prompts = prompts;
        this.navigator = navigator;
        this.views = views;
        this.dialogs = dialogs;
        this.messages = messages;
    }

    @FXML
    void initialize() {
        navigator.attach(content::setCenter);
        shell.addEventFilter(KeyEvent.KEY_PRESSED, this::shortcut);
        // Only the side panel's own look: the theme's button frame does not belong on the dark panel.
        userButton.getStyleClass().setAll("tw-user-button");
        lockButton.getStyleClass().setAll("tw-user-lock");
        menuToggle.getStyleClass().setAll("tw-side-toggle");
        userButton.setTooltip(userTooltip);
        menuToggle.setTooltip(menuToggleTooltip);
        model.setPinDialogs(
                () -> dialogs.showModal(ChangePinDialog.class, "pinDialog.title", dialog -> {}),
                () -> dialogs.showModal(ChangePinDialog.class, "pinDialog.setTitle", ChangePinDialog::setMissing)
                        .accountHasPin());
        model.setRecoveryCodeDialog(() -> {
            long generation = session.generation();
            var owner = session.current().userId();
            dialogs.showModal(NewRecoveryCodeDialog.class, "newRecoveryCode.title", dialog -> {})
                    .issued()
                    // Not after a lock while the dialog was open: the code is only for its owner.
                    .filter(code -> session.isCurrent(generation))
                    .ifPresent(code -> promptWindows.code(owner, code));
        });
        workshopName.textProperty().bind(model.workshopNameProperty());
        workshopName.visibleProperty().bind(workshopName.textProperty().isNotEmpty());
        workshopName.managedProperty().bind(workshopName.visibleProperty());
        // The brand column leaves a long name little room; a hidden label shows no tooltip.
        var workshopTooltip = new Tooltip();
        workshopTooltip.textProperty().bind(workshopName.textProperty());
        workshopName.setTooltip(workshopTooltip);
        navigator.currentProperty().addListener((observable, before, view) -> {
            markCurrent(view);
            // The owner may have renamed the workshop on the screen just left.
            model.loadWorkshopName();
        });
        model.sideMenu().collapsedProperty().addListener((observable, before, collapsed) -> showCollapsed());
        session.actorProperty().addListener((observable, before, actor) -> show(actor));
        show(session.actorProperty().get());
        showCollapsed();
    }

    @FXML
    void newOrder() {
        model.startOrder();
    }

    @FXML
    void findOrder() {
        String number = findOrder.getText();
        model.findOrder(
                number,
                () -> {
                    // The next number may be half typed already.
                    if (number.equals(findOrder.getText())) {
                        findOrder.clear();
                    }
                },
                notifier::error);
    }

    @FXML
    void toggleMenu() {
        model.sideMenu().toggle();
    }

    @FXML
    void showUserMenu() {
        // Read on every opening: setting a first PIN turns the entry into a change of it.
        pinItem.setText(messages.get(model.pinMenuKey()));
        userMenu.show(userButton, Side.TOP, 0, 0);
    }

    @FXML
    void signOut() {
        model.signOut();
    }

    @FXML
    void openPinDialog() {
        model.openPinDialog();
    }

    @FXML
    void renewRecoveryCode() {
        model.renewRecoveryCode();
    }

    // Prompts open windows, so they run after this change of the session has reached every listener.
    private void show(Actor actor) {
        if (actor == null) {
            lock();
            return;
        }
        long generation = session.generationProperty().get();
        if (prompts.showsCodeFirst(actor)) {
            // The first owner and an owner who just recovered save their new code before the app opens.
            Platform.runLater(() -> prompts.run(actor, generation, promptWindows, () -> enter(actor)));
        } else {
            enter(actor);
            Platform.runLater(() -> prompts.run(actor, generation, promptWindows, () -> {}));
        }
    }

    private void enter(Actor actor) {
        // What failed on the sign-in screen is over.
        notifier.dismissErrors();
        overlay.getChildren().clear();
        overlay.setVisible(false);
        shell.setVisible(true);
        showPerson(actor);
        display(newOrder, model.mayStartOrder(actor));
        findOrder.clear();
        display(findOrder, model.mayFindOrder(actor));
        renewRecoveryCode.setVisible(model.mayRenewRecoveryCode(actor));
        model.loadWorkshopName();
        List<MenuSection> sections = model.menuFor(actor);
        actions = model.actionsFor(actor);
        menuButtons.clear();
        captions.clear();
        dividers.clear();
        menu.getChildren().setAll(placed(sections, Placement.TOP));
        bottomMenu.getChildren().setAll(placed(sections, Placement.BOTTOM));
        bottomMenu.setVisible(!bottomMenu.getChildren().isEmpty());
        bottomMenu.setManaged(bottomMenu.isVisible());
        showCollapsed();
        markCurrent(navigator.currentProperty().get());
        boolean someoneElse = model.switchesTo(actor);
        if (someoneElse) {
            dialogs.discardSuspended();
            navigator.switchTo(sections.getFirst().items().getFirst().screen());
        }
        focusScreen();
        if (!someoneElse) {
            dialogs.resume();
        }
    }

    // The sign-in screen held the focus; left alone, the scene hands it to its first control, the panel's toggle.
    private void focusScreen() {
        Optional.ofNullable(content.getCenter())
                .flatMap(ShellView::firstFocusable)
                .or(() -> menuButtons.values().stream().findFirst().map(Node.class::cast))
                .ifPresent(Node::requestFocus);
    }

    private static Optional<Node> firstFocusable(Node node) {
        if (!node.isVisible() || node.isDisabled()) {
            return Optional.empty();
        }
        if (node.isFocusTraversable()) {
            return Optional.of(node);
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                Optional<Node> found = firstFocusable(child);
                if (found.isPresent()) {
                    return found;
                }
            }
        }
        return Optional.empty();
    }

    private void showPerson(Actor actor) {
        String role = ListFormat.getInstance(messages.locale(), ListFormat.Type.UNIT, ListFormat.Style.SHORT)
                .format(model.roleKeys(actor).stream().map(messages::get).toList());
        initials.setText(ShellViewModel.initials(actor.displayName(), messages.locale()));
        userName.setText(actor.displayName());
        userRole.setText(role);
        String person = messages.get("shell.user.accessible", actor.displayName(), role);
        userButton.setAccessibleText(person);
        userTooltip.setText(person);
    }

    private void lock() {
        actions = List.of();
        userMenu.hide();
        // What went wrong for this person is not for the next one; see also FxBackground.
        notifier.dismissErrors();
        // Hidden, not only covered: keys must not reach the screen of the last person.
        shell.setVisible(false);
        overlay.setVisible(true);
        loadSignInChoices();
    }

    private void loadSignInChoices() {
        model.loadSignInChoices(this::showSignIn, this::showSignInFailed);
    }

    private void showSignInFailed(String messageKey) {
        if (session.signedIn().isPresent()) {
            return;
        }
        var message = new Label(messages.get(messageKey));
        message.getStyleClass().add("tw-error");
        message.setWrapText(true);
        var retry = new Button(messages.get("signIn.choices.retry"));
        retry.getStyleClass().add("accent");
        retry.setOnAction(event -> {
            retry.setDisable(true);
            loadSignInChoices();
        });
        var pane = new VBox(16, new Label(messages.get("signIn.title")), message, retry);
        pane.getChildren().getFirst().getStyleClass().add("tw-display");
        pane.setAlignment(Pos.CENTER);
        pane.setPadding(new Insets(32));
        pane.getStyleClass().add("tw-access");
        overlay.getChildren().setAll(pane);
    }

    private void showSignIn(SignInChoices.Result choices) {
        if (session.signedIn().isPresent()) {
            return; // someone signed in while the list was loading
        }
        if (choices.people().isEmpty()) {
            overlay.getChildren().setAll(views.load(FirstRunView.class).root());
        } else {
            var view = views.load(SignInView.class);
            view.controller().show(choices);
            overlay.getChildren().setAll(view.root());
        }
    }

    // Only the actions of the signed-in person, so the keys do nothing their roles do not allow.
    private void shortcut(KeyEvent event) {
        if (FIND_ORDER.match(event) && findOrder.isVisible()) {
            event.consume();
            findOrder.requestFocus();
            findOrder.selectAll();
            return;
        }
        actions.stream()
                .filter(action -> action.shortcut().match(event))
                .findFirst()
                .ifPresent(action -> {
                    event.consume();
                    action.action().run();
                });
    }

    private List<VBox> placed(List<MenuSection> sections, Placement placement) {
        return sections.stream()
                .filter(section -> section.section().placement() == placement)
                .map(this::menuSection)
                .toList();
    }

    private VBox menuSection(MenuSection section) {
        var caption = new Label(messages.get(section.section().titleKey()));
        caption.getStyleClass().add("tw-nav-caption");
        caption.setMaxWidth(Double.MAX_VALUE);
        var divider = new Region();
        divider.getStyleClass().add("tw-nav-divider");
        VBox.setMargin(divider, DIVIDER_MARGIN);
        captions.add(caption);
        dividers.add(divider);
        var node = new VBox(caption, divider);
        node.getStyleClass().add("tw-nav-section");
        section.items().forEach(item -> {
            var button = menuButton(item);
            menuButtons.put(item, button);
            node.getChildren().add(button);
        });
        return node;
    }

    private Button menuButton(NavigationItem item) {
        String title = messages.get(item.titleKey());
        var button = new Button(title);
        // Only the menu's own look: the theme's button frame does not belong on the dark side menu.
        button.getStyleClass().setAll("tw-nav-item");
        if (item.icon() != null) {
            button.setGraphic(new FontIcon(item.icon()));
        }
        button.setAccessibleText(title);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(event -> navigator.leaveFor(item.screen()));
        return button;
    }

    // Collapsed, the panel keeps its icons: titles move into tooltips, captions become dividers, the toggle takes the
    // brand's place and the person keeps the avatar. The keys of the screen reader stay the same.
    private void showCollapsed() {
        boolean collapsed = model.sideMenu().isCollapsed();
        sidePanel.pseudoClassStateChanged(COLLAPSED, collapsed);
        menuButtons.forEach((item, button) -> {
            button.setContentDisplay(collapsed ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT);
            button.setTooltip(collapsed ? new Tooltip(button.getText()) : null);
        });
        captions.forEach(caption -> display(caption, !collapsed));
        dividers.forEach(divider -> display(divider, collapsed));
        display(brandMark, !collapsed);
        display(brandText, !collapsed);
        display(userText, !collapsed);
        display(lockButton, !collapsed);
        String action = messages.get(collapsed ? "shell.menu.expand" : "shell.menu.collapse");
        String toggle = messages.get("shell.menu.tooltip", action, messages.get("shell.menu.shortcut"));
        menuToggle.setAccessibleText(toggle);
        menuToggleTooltip.setText(toggle);
        menuToggleIcon.setIconCode(collapsed ? Feather.CHEVRONS_RIGHT : Feather.CHEVRONS_LEFT);
    }

    private static void display(Node node, boolean shown) {
        node.setVisible(shown);
        node.setManaged(shown);
    }

    private void markCurrent(View<?> view) {
        Object controller = view == null ? null : view.controller();
        menuButtons.forEach((item, button) ->
                button.pseudoClassStateChanged(CURRENT, item.screen().isInstance(controller)));
    }

    private final class PromptWindows implements SignInPrompts.Windows {

        @Override
        public void code(UserId owner, RecoveryCode code) {
            dialogs.showModal(RecoveryCodeDialog.class, "recoveryCode.title", dialog -> dialog.show(owner, code));
        }

        @Override
        public boolean offerCode() {
            return dialogs.showModal(RecoveryCodeOfferDialog.class, "recoveryCode.title", dialog -> {})
                    .accepted();
        }

        @Override
        public boolean notices(List<AccessNotice> notices) {
            return dialogs.showModal(AccessNoticesDialog.class, "accessNotices.title", dialog -> dialog.show(notices))
                    .acknowledged();
        }

        @Override
        public void error(String key) {
            dialogs.error(key);
        }
    }
}
