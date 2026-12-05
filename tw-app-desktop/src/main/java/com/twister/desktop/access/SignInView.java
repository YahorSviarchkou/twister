package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.UserTile;
import java.util.List;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import lombok.RequiredArgsConstructor;

/** The sign-in screen over the main window; see {@link SignInViewModel}. */
@FxView
@RequiredArgsConstructor
public class SignInView {

    private final SignInViewModel model;
    private final FxMessages messages;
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
    void initialize() {
        pin.setTextFormatter(new TextFormatter<String>(change ->
                change.getControlNewText().matches("\\d{0," + SignInViewModel.MAX_DIGITS + "}") ? change : null));
        pin.textProperty().bindBidirectional(model.pinProperty());
        pin.disableProperty().bind(model.selectedProperty().isNull().or(model.busyProperty()));
        keypad.disableProperty().bind(pin.disableProperty());
        submit.disableProperty().bind(pin.disableProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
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
