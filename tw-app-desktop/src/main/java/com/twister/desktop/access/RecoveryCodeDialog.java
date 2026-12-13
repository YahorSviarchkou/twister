package com.twister.desktop.access;

import com.twister.desktop.shared.MessageLabels;
import com.twister.desktop.shared.ui.BusyWindow;
import com.twister.domain.access.RecoveryCode;
import com.twister.domain.access.UserId;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import javafx.animation.PauseTransition;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.util.Duration;
import lombok.RequiredArgsConstructor;
import org.kordamp.ikonli.javafx.FontIcon;

/**
 * The window with a new recovery code; see {@link RecoveryCodeDialogViewModel}. The code can be selected and copied,
 * so the owner can keep it in a password manager (#154, tw-docs/adr/0010). The owner accepted that other programs can
 * read the clipboard and that Windows clipboard history (Win+V) and cloud clipboard sync keep a copy: closing the window
 * clears only the clipboard itself, and only while it still holds the code.
 */
@FxView
@RequiredArgsConstructor
public class RecoveryCodeDialog {

    private static final Duration COPIED_NOTICE = Duration.seconds(2);

    private final RecoveryCodeDialogViewModel model;
    private final DesktopSession session;
    private final FxMessages messages;
    private PauseTransition copiedNotice;

    @FXML
    private VBox root;

    @FXML
    private TextField code;

    @FXML
    private Button copyButton;

    @FXML
    private FontIcon copyIcon;

    @FXML
    private FontIcon copiedIcon;

    @FXML
    private Label error;

    @FXML
    private Button confirmButton;

    @FXML
    void initialize() {
        code.textProperty().bind(model.codeProperty());
        String copy = messages.get("recoveryCode.copy");
        String copied = messages.get("recoveryCode.copied");
        copyButton
                .textProperty()
                .bind(Bindings.when(model.copiedProperty()).then(copied).otherwise(copy));
        copyIcon.visibleProperty().bind(model.copiedProperty().not());
        copiedIcon.visibleProperty().bind(model.copiedProperty());
        holdWidthOfWidest(copyButton, copy, copied);
        copiedNotice = new PauseTransition(COPIED_NOTICE);
        copiedNotice.setOnFinished(finished -> model.hideCopied());
        // As before the code became a field: it would take the first focus and open fully selected.
        root.sceneProperty().addListener((observable, before, scene) -> {
            if (scene != null) {
                confirmButton.requestFocus();
            }
        });
        MessageLabels.bindCollapsing(error, model.errorKeyProperty(), messages);
        confirmButton.disableProperty().bind(model.busyProperty());
        BusyWindow.holdOpenWhile(root, model.busyProperty());
        model.confirmedProperty().addListener((observable, before, confirmed) -> {
            if (confirmed) {
                close();
            }
        });
        // The code belongs to the person who was signed in when it was shown.
        SessionWindows.closeOnSessionChange(root, session, () -> {
            copiedNotice.stop();
            model.forget();
        });
    }

    public void show(UserId owner, RecoveryCode recoveryCode) {
        model.show(owner, recoveryCode);
    }

    @FXML
    void copy() {
        model.copy();
        copiedNotice.playFromStart();
    }

    @FXML
    void confirm() {
        model.confirm();
    }

    /**
     * Keeps the button as wide as the widest of its texts with its graphic, so the code beside it does not move when the
     * text changes. Measured with the font, padding and graphic the button has from CSS, which may change after this
     * runs.
     */
    private static void holdWidthOfWidest(Button button, String... texts) {
        button.minWidthProperty()
                .bind(Bindings.createDoubleBinding(
                        () -> {
                            double widest = 0;
                            for (String text : texts) {
                                var measured = new Text(text);
                                measured.setFont(button.getFont());
                                widest = Math.max(
                                        widest, measured.getLayoutBounds().getWidth());
                            }
                            Insets padding = button.getInsets();
                            Insets labelPadding = button.getLabelPadding();
                            double graphic = button.getGraphic() == null
                                    ? 0
                                    : button.getGraphic().prefWidth(-1) + button.getGraphicTextGap();
                            return Math.ceil(widest
                                    + graphic
                                    + padding.getLeft()
                                    + padding.getRight()
                                    + labelPadding.getLeft()
                                    + labelPadding.getRight());
                        },
                        button.fontProperty(),
                        button.insetsProperty(),
                        button.labelPaddingProperty(),
                        button.graphicTextGapProperty(),
                        button.getGraphic().layoutBoundsProperty()));
    }

    private void close() {
        if (root.getScene() != null && root.getScene().getWindow() != null) {
            root.getScene().getWindow().hide();
        }
    }
}
