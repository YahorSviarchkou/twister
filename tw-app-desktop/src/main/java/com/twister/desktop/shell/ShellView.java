package com.twister.desktop.shell;

import com.twister.desktop.access.ChangePinDialog;
import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.access.FirstRunView;
import com.twister.desktop.access.SignInView;
import com.twister.domain.access.Actor;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.FxView;
import com.twister.fx.javafx.view.View;
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.UserTile;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * The main window: a menu of the {@link NavigationItem} beans the signed-in person may open, under the captions of
 * their {@link NavigationSection}s, the keys of the {@link ShellAction} beans they may use, and the area of the
 * current screen. While nobody is signed in, the sign-in screen covers everything (tw-docs/adr/0010).
 */
@FxView
@RequiredArgsConstructor
public class ShellView {

    private static final PseudoClass CURRENT = PseudoClass.getPseudoClass("current");

    private final ShellViewModel model;
    private final DesktopSession session;
    private final Navigator navigator;
    private final ViewLoader views;
    private final Dialogs dialogs;
    private final FxMessages messages;

    @FXML
    private BorderPane shell;

    @FXML
    private VBox menu;

    @FXML
    private Label userName;

    @FXML
    private StackPane overlay;

    private final Map<NavigationItem, Button> menuButtons = new LinkedHashMap<>();
    private List<ShellAction> actions = List.of();

    @FXML
    void initialize() {
        navigator.attach(shell::setCenter);
        shell.addEventFilter(KeyEvent.KEY_PRESSED, this::shortcut);
        navigator.currentProperty().addListener((observable, before, view) -> markCurrent(view));
        session.actorProperty().addListener((observable, before, actor) -> show(actor));
        show(session.actorProperty().get());
    }

    @FXML
    void switchUser() {
        session.lock();
    }

    @FXML
    void changePin() {
        dialogs.showModal(ChangePinDialog.class, "pinDialog.title", dialog -> {});
    }

    private void show(Actor actor) {
        if (actor == null) {
            lock();
            return;
        }
        overlay.getChildren().clear();
        overlay.setVisible(false);
        shell.setVisible(true);
        userName.setText(actor.displayName());
        List<MenuSection> sections = model.menuFor(actor);
        actions = model.actionsFor(actor);
        menuButtons.clear();
        menu.getChildren().setAll(sections.stream().map(this::menuSection).toList());
        markCurrent(navigator.currentProperty().get());
        if (model.switchesTo(actor)) {
            navigator.switchTo(sections.getFirst().items().getFirst().screen());
        }
    }

    private void lock() {
        actions = List.of();
        // Hidden, not only covered: keys must not reach the screen of the last person.
        shell.setVisible(false);
        overlay.setVisible(true);
        model.loadSignInChoices(this::showSignIn);
    }

    private void showSignIn(List<UserTile> people) {
        if (session.signedIn().isPresent()) {
            return; // someone signed in while the list was loading
        }
        if (people.isEmpty()) {
            overlay.getChildren().setAll(views.load(FirstRunView.class).root());
        } else {
            var view = views.load(SignInView.class);
            view.controller().show(people);
            overlay.getChildren().setAll(view.root());
        }
    }

    // Only the actions of the signed-in person, so the keys do nothing their roles do not allow.
    private void shortcut(KeyEvent event) {
        actions.stream()
                .filter(action -> action.shortcut().match(event))
                .findFirst()
                .ifPresent(action -> {
                    event.consume();
                    action.action().run();
                });
    }

    // One node per section, its caption first: a collapsed menu can turn the caption into a divider by style alone.
    private VBox menuSection(MenuSection section) {
        var caption = new Label(messages.get(section.section().titleKey()));
        caption.getStyleClass().add("tw-nav-caption");
        caption.setMaxWidth(Double.MAX_VALUE);
        var node = new VBox(caption);
        node.getStyleClass().add("tw-nav-section");
        section.items().forEach(item -> {
            var button = menuButton(item);
            menuButtons.put(item, button);
            node.getChildren().add(button);
        });
        return node;
    }

    private Button menuButton(NavigationItem item) {
        var button = new Button(messages.get(item.titleKey()));
        // Only the menu's own look: the theme's button frame does not belong on the dark side menu.
        button.getStyleClass().setAll("tw-nav-item");
        if (item.icon() != null) {
            button.setGraphic(new FontIcon(item.icon()));
        }
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setOnAction(event -> navigator.switchTo(item.screen()));
        return button;
    }

    private void markCurrent(View<?> view) {
        Object controller = view == null ? null : view.controller();
        menuButtons.forEach((item, button) ->
                button.pseudoClassStateChanged(CURRENT, item.screen().isInstance(controller)));
    }
}
