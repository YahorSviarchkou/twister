package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserTile;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** The sign-in screen over the main window; see {@link SignInViewModel}. */
@FxView
@RequiredArgsConstructor
public class SignInView {

    private final SignInViewModel model;
    private final FxMessages messages;
    private final Dialogs dialogs;
    private final ToggleGroup people = new ToggleGroup();

    @FXML
    private FlowPane tiles;

    @FXML
    private PasswordField pin;

    @FXML
    private GridPane keypad;

    @FXML
    private Button submit;

    @FXML
    private Label error;

    @FXML
    private VBox recovery;

    @FXML
    private Hyperlink forgotLink;

    @FXML
    private Label recovered;

    @FXML
    void initialize() {
        pin.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d{0," + SignInViewModel.MAX_DIGITS + "}") ? change : null));
        pin.textProperty().bindBidirectional(model.pinProperty());
        pin.disableProperty().bind(model.selectedProperty().isNull().or(model.busyProperty()));
        keypad.disableProperty().bind(pin.disableProperty());
        submit.disableProperty().bind(pin.disableProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        forgotLink.disableProperty().bind(model.busyProperty());
        model.selectedProperty().addListener((observable, before, now) -> showRecovery(now));
        showRecovery(model.selectedProperty().get());
        people.selectedToggleProperty().addListener((observable, before, now) -> {
            model.selectedProperty().set(now == null ? null : (UserTile) now.getUserData());
            Platform.runLater(pin::requestFocus);
        });
    }

    /** The people to pick from, by name. */
    public void show(List<UserTile> tiles) {
        model.show(tiles);
        this.tiles.getChildren().setAll(tiles.stream().map(this::tile).toList());
    }

    private ToggleButton tile(UserTile person) {
        var tile = new ToggleButton(person.displayName());
        tile.setUserData(person);
        tile.setToggleGroup(people);
        tile.setSelected(person.equals(model.selectedProperty().get()));
        tile.getStyleClass().add("large");
        return tile;
    }

    // Only an owner has a recovery code; the note tells the other owners when the picked one last used it.
    private void showRecovery(UserTile person) {
        boolean owner = person != null && person.owner();
        recovery.setVisible(owner);
        recovery.setManaged(owner);
        var dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(ZoneId.systemDefault());
        String note = owner
                ? person.recoveredAt()
                        .map(at -> messages.get("signIn.recovered", dates.format(at)))
                        .orElse("")
                : "";
        recovered.setText(note);
        recovered.setVisible(!note.isEmpty());
        recovered.setManaged(!note.isEmpty());
    }

    @FXML
    void forgot() {
        UserTile owner = model.selectedProperty().get();
        if (owner != null && owner.owner() && !model.busyProperty().get()) {
            recover(owner);
        }
    }

    private void recover(UserTile owner) {
        dialogs.showModal(RecoveryDialog.class, "recovery.title", dialog -> dialog.prepare(owner));
    }

    @FXML
    void digit(ActionEvent event) {
        model.press(((Button) event.getSource()).getText().charAt(0));
    }

    @FXML
    void backspace() {
        model.backspace();
    }

    @FXML
    void submit() {
        model.submit();
    }
}
