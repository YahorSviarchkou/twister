package com.twister.desktop.access;

import com.twister.fx.javafx.dialog.DialogWindow;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.AccessEventKind;
import com.twister.workflow.access.AccessNotice;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** What other owners did to access since this owner last looked (tw-docs/adr/0010). */
@FxView
@RequiredArgsConstructor
public class AccessNoticesDialog {

    private static final double LIST_HEIGHT = 320;

    private final FxMessages messages;
    private final DesktopSession session;

    @FXML
    private VBox root;

    @FXML
    private ScrollPane scroll;

    @FXML
    private VBox notices;

    @FXML
    private Label hint;

    @FXML
    void initialize() {
        // The list takes the height it needs up to a bound, then scrolls; the window follows.
        scroll.prefViewportHeightProperty().bind(Bindings.min(LIST_HEIGHT, notices.heightProperty()));
        notices.heightProperty().addListener((observable, before, height) -> {
            if (root.getScene() != null && root.getScene().getWindow() != null) {
                root.getScene().getWindow().sizeToScene();
            }
        });
        // The notices are for the owner who was signed in when they were shown.
        SessionWindows.closeOnSessionChange(
                root, session, () -> notices.getChildren().clear());
    }

    private boolean acknowledged;

    /**
     * The message key of a notice of this kind.
     *
     * @param aboutReader whether it happened to the owner who reads it
     */
    public static String messageKey(AccessEventKind kind, boolean aboutReader) {
        return switch (kind) {
            case RECOVERED_WITH_CODE -> "accessNotices.recovered";
            case OWNER_PIN_RESET -> aboutReader ? "accessNotices.ownPinReset" : "accessNotices.pinReset";
            case RECOVERY_CODE_ISSUED,
                    SIGN_IN_MODE_CHANGED,
                    USER_CREATED,
                    USER_ROLES_CHANGED,
                    USER_DEACTIVATED,
                    USER_REACTIVATED,
                    USER_PIN_RESET -> throw new IllegalArgumentException("Not a notice: " + kind);
        };
    }

    public void show(List<AccessNotice> shown) {
        // The hint is about other owners; a notice about the reader says itself what to do.
        hint.setVisible(!shown.stream().allMatch(AccessNotice::aboutReader));
        hint.setManaged(hint.isVisible());
        var at = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(ZoneId.systemDefault());
        notices.getChildren()
                .setAll(shown.stream()
                        .map(notice -> {
                            var line = new Label(messages.get(
                                    messageKey(notice.kind(), notice.aboutReader()),
                                    notice.subjectName(),
                                    notice.actorName(),
                                    at.format(notice.at())));
                            line.setWrapText(true);
                            line.setMinHeight(Region.USE_PREF_SIZE);
                            return line;
                        })
                        .toList());
    }

    /** Whether the owner closed the window with OK. */
    public boolean acknowledged() {
        return acknowledged;
    }

    @FXML
    void ok() {
        acknowledged = true;
        DialogWindow.close(root);
    }
}
