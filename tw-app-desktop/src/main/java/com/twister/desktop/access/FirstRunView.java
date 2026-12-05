package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import lombok.RequiredArgsConstructor;

/** The first start; see {@link FirstRunViewModel}. */
@FxView
@RequiredArgsConstructor
public class FirstRunView {

    private final FirstRunViewModel model;
    private final FxMessages messages;

    @FXML
    private TextField name;

    @FXML
    private PasswordField pin;

    @FXML
    private PasswordField pinRepeat;

    @FXML
    private Button submit;

    @FXML
    private Label error;

    @FXML
    void initialize() {
        name.textProperty().bindBidirectional(model.nameProperty());
        pin.textProperty().bindBidirectional(model.pinProperty());
        pinRepeat.textProperty().bindBidirectional(model.pinRepeatProperty());
        submit.disableProperty().bind(model.busyProperty());
        MessageLabels.bind(error, model.errorKeyProperty(), messages);
    }

    @FXML
    void submit() {
        model.submit();
    }
}
