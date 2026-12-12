package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.domain.access.RecoveryCode;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import javafx.animation.PauseTransition;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import lombok.RequiredArgsConstructor;

/** The window with a new recovery code; see {@link RecoveryCodeDialogViewModel}. */
@FxView
@RequiredArgsConstructor
public class RecoveryCodeDialog {

    // Long enough to paste it into a password manager, short enough not to leave it there for the day.
    private static final Duration CLIPBOARD_KEPT = Duration.seconds(60);

    private final RecoveryCodeDialogViewModel model;
    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private Label code;

    @FXML
    private Label error;

    @FXML
    private Button copyButton;

    @FXML
    private Button confirmButton;

    @FXML
    void initialize() {
        code.textProperty().bind(model.codeProperty());
        MessageLabels.bindCollapsing(error, model.errorKeyProperty(), messages);
        confirmButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.confirmedProperty().addListener((observable, before, confirmed) -> {
            if (confirmed) {
                root.getScene().getWindow().hide();
            }
        });
    }

    public void show(RecoveryCode recoveryCode) {
        model.show(recoveryCode);
    }

    @FXML
    void copy() {
        String text = model.codeProperty().get();
        var clipboard = Clipboard.getSystemClipboard();
        var content = new ClipboardContent();
        content.putString(text);
        clipboard.setContent(content);
        // Runs on after the window closes: a running animation is kept by the toolkit.
        var clear = new PauseTransition(CLIPBOARD_KEPT);
        clear.setOnFinished(finished -> {
            if (text.equals(clipboard.getString())) {
                clipboard.clear();
            }
        });
        clear.play();
        copyButton.setText(messages.get("recoveryCode.copied"));
    }

    @FXML
    void confirm() {
        model.confirm();
    }
}
