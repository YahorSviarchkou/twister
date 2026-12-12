package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.domain.access.SignInMode;
import com.twister.fx.javafx.dialog.Dialogs;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.SignInChoices;
import com.twister.workflow.access.UserTile;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import javafx.application.Platform;
import javafx.beans.binding.BooleanBinding;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.Node;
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

/**
 * The sign-in screen over the main window; see {@link SignInViewModel}. In name-pick mode the names are plain buttons
 * and nothing else is shown; in PIN mode they are toggles above the PIN, or above the "Set your PIN" step.
 */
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
    private Label prompt;

    @FXML
    private VBox pinEntry;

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
    private VBox setPinStep;

    @FXML
    private Label setPinIntro;

    @FXML
    private PasswordField newPin;

    @FXML
    private PasswordField newPinRepeat;

    @FXML
    private Button setPinButton;

    @FXML
    private Button backButton;

    @FXML
    void initialize() {
        digitsOnly(pin);
        digitsOnly(newPin);
        digitsOnly(newPinRepeat);
        pin.textProperty().bindBidirectional(model.pinProperty());
        newPin.textProperty().bindBidirectional(model.newPinProperty());
        newPinRepeat.textProperty().bindBidirectional(model.newPinRepeatProperty());
        pin.disableProperty().bind(model.selectedProperty().isNull().or(model.busyProperty()));
        keypad.disableProperty().bind(pin.disableProperty());
        submit.disableProperty().bind(pin.disableProperty());
        setPinButton.disableProperty().bind(model.busyProperty());
        backButton.disableProperty().bind(model.busyProperty());
        BooleanBinding byPin = model.modeProperty().isEqualTo(SignInMode.PIN);
        BooleanBinding settingPin = byPin.and(model.settingPinProperty());
        bindShown(pinEntry, byPin.and(settingPin.not()));
        bindShown(setPinStep, settingPin);
        bindShown(prompt, settingPin.not());
        // Enter belongs to the step on screen.
        submit.defaultButtonProperty().bind(pinEntry.visibleProperty());
        setPinButton.defaultButtonProperty().bind(setPinStep.visibleProperty());
        prompt.textProperty()
                .bind(byPin.map(pinMode -> messages.get(pinMode ? "signIn.pin.prompt" : "signIn.byName.prompt")));
        setPinIntro
                .textProperty()
                .bind(model.selectedProperty()
                        .map(person -> messages.get("signIn.setPin.intro", person.displayName())));
        model.settingPinProperty().addListener((observable, before, setting) -> {
            if (setting) {
                Platform.runLater(newPin::requestFocus);
            }
        });
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
        forgotLink.disableProperty().bind(model.busyProperty());
        model.selectedProperty().addListener((observable, before, now) -> showRecovery(now));
        showRecovery(model.selectedProperty().get());
        people.selectedToggleProperty().addListener((observable, before, now) -> {
            model.selectedProperty().set(now == null ? null : (UserTile) now.getUserData());
            Platform.runLater(pin::requestFocus);
        });
    }

    /** The people to pick from, by name, in the mode the workshop signs in with. */
    public void show(SignInChoices.Result choices) {
        model.show(choices.mode(), choices.people());
        boolean byName = choices.mode() == SignInMode.NAME_PICK;
        tiles.getChildren()
                .setAll(choices.people().stream()
                        .map(person -> byName ? nameButton(person) : tile(person))
                        .toList());
    }

    private ToggleButton tile(UserTile person) {
        var tile = new ToggleButton(person.displayName());
        tile.setUserData(person);
        tile.setToggleGroup(people);
        tile.setSelected(person.equals(model.selectedProperty().get()));
        tile.getStyleClass().add("large");
        return tile;
    }

    private Button nameButton(UserTile person) {
        var button = new Button(person.displayName());
        button.setOnAction(event -> model.pick(person));
        button.disableProperty().bind(model.busyProperty());
        button.getStyleClass().add("large");
        return button;
    }

    private static void digitsOnly(PasswordField field) {
        field.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d{0," + SignInViewModel.MAX_DIGITS + "}") ? change : null));
    }

    private static void bindShown(Node node, BooleanBinding shown) {
        node.visibleProperty().bind(shown);
        node.managedProperty().bind(shown);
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

    @FXML
    void setPin() {
        model.setPin();
    }

    @FXML
    void back() {
        // The toggle follows, so the same name can be picked again.
        people.selectToggle(null);
        model.back();
    }
}
