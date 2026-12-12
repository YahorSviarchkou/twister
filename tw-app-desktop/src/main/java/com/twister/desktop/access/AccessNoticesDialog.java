package com.twister.desktop.access;

import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.view.FxView;
import com.twister.workflow.access.AccessEventKind;
import com.twister.workflow.access.AccessNotice;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import lombok.RequiredArgsConstructor;

/** What other owners did to access since this owner last looked (tw-docs/adr/0010). */
@FxView
@RequiredArgsConstructor
public class AccessNoticesDialog {

    private final FxMessages messages;

    @FXML
    private VBox root;

    @FXML
    private VBox notices;

    private boolean acknowledged;

    /** The message key of a notice of this kind. */
    public static String messageKey(AccessEventKind kind) {
        return switch (kind) {
            case RECOVERED_WITH_CODE -> "accessNotices.recovered";
            case OWNER_PIN_RESET -> "accessNotices.pinReset";
            case RECOVERY_CODE_ISSUED -> throw new IllegalArgumentException("Not a notice: " + kind);
        };
    }

    public void show(List<AccessNotice> shown) {
        var at = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(messages.locale())
                .withZone(ZoneId.systemDefault());
        notices.getChildren()
                .setAll(shown.stream()
                        .map(notice -> {
                            var line = new Label(messages.get(
                                    messageKey(notice.kind()),
                                    notice.subjectName(),
                                    notice.actorName(),
                                    at.format(notice.at())));
                            line.setWrapText(true);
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
        root.getScene().getWindow().hide();
    }
}
