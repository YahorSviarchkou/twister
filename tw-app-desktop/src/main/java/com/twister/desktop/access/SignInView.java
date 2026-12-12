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
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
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

    // An owner's tile also offers the recovery code, and says when its owner last used it, for the other owners.
    private VBox tile(UserTile person) {
        var tile = new ToggleButton(person.displayName());
        tile.setUserData(person);
        tile.setToggleGroup(people);
        tile.setSelected(person.equals(model.selectedProperty().get()));
        tile.getStyleClass().add("large");
        var node = new VBox(tile);
        node.getStyleClass().add("tw-user-tile");
        if (person.owner()) {
            var forgot = new Hyperlink(messages.get("signIn.forgot"));
            forgot.setOnAction(event -> recover(person));
            node.getChildren().add(forgot);
        }
        person.recoveredAt().ifPresent(at -> {
            var dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT)
                    .withLocale(messages.locale())
                    .withZone(ZoneId.systemDefault());
            // Text, not a label: it wraps under the name instead of widening the tile, and its height follows.
            var recovered = new Text(messages.get("signIn.recovered", dates.format(at)));
            recovered.getStyleClass().add("tw-user-tile-note");
            recovered.setTextAlignment(TextAlignment.CENTER);
            recovered.wrappingWidthProperty().bind(tile.widthProperty());
            node.getChildren().add(recovered);
        });
        return node;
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
