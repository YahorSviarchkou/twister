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
import com.twister.fx.javafx.view.ViewLoader;
import com.twister.workflow.access.UserTile;
import java.util.List;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/**
 * The main window: a menu of the {@link NavigationItem} beans the signed-in person may open and the area of the
 * current screen. While nobody is signed in, the sign-in screen covers everything (tw-docs/adr/0010).
 */
@FxView
@RequiredArgsConstructor
public class ShellView {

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

    @FXML
    void initialize() {
        navigator.attach(shell::setCenter);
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
        List<NavigationItem> allowed = model.menuFor(actor);
        menu.getChildren().setAll(allowed.stream().map(this::menuButton).toList());
        if (model.switchesTo(actor)) {
            navigator.switchTo(allowed.getFirst().screen());
        }
    }

    private void lock() {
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

    private Button menuButton(NavigationItem item) {
        var button = new Button(messages.get(item.titleKey()));
        button.getStyleClass().add("flat");
        button.setAlignment(Pos.CENTER_LEFT);
        button.setMaxWidth(Double.MAX_VALUE); // all as wide as the longest text
        button.setOnAction(event -> navigator.switchTo(item.screen()));
        return button;
    }
}
