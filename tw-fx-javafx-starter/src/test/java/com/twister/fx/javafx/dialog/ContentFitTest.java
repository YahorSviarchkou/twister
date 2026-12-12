package com.twister.fx.javafx.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.fx.javafx.testing.Fx;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

// Issue 150: the warning of "Turn PIN sign-in off" appeared after the window had opened and its texts ended in "…".
class ContentFitTest {

    private static final String LONG = "Without a PIN anyone at this PC can sign in under any name, yours included, "
            + "and get its rights: manage staff, reset PINs and change this setting. Turn PIN off only if you trust "
            + "everyone who uses this PC.";

    private final SimpleBooleanProperty shown = new SimpleBooleanProperty();
    private Stage stage;
    private List<Label> labels;

    @BeforeAll
    static void startToolkit() throws Exception {
        Fx.start();
    }

    @AfterEach
    void hideWindows() throws Exception {
        Fx.hideAllWindows();
    }

    @Test
    void aPartShownLaterGrowsTheWindowInsteadOfCuttingTheTextsOff() throws Exception {
        open();

        Fx.run(() -> shown.set(true));

        awaitTrue(() -> stage.getScene().getHeight()
                        >= root().prefHeight(stage.getScene().getWidth())
                && labels.stream().noneMatch(ContentFitTest::cutOff));
    }

    @Test
    void theWindowDoesNotGetLowerThanItsWrappedTexts() throws Exception {
        open();
        Fx.run(() -> shown.set(true));
        awaitTrue(() -> labels.stream().noneMatch(ContentFitTest::cutOff));

        Fx.run(() -> stage.setHeight(60));

        awaitTrue(() -> stage.getHeight() > 60);
        Fx.flush();
        assertThat(Fx.call(() -> labels.stream().filter(ContentFitTest::cutOff).toList()))
                .isEmpty();
    }

    // As SignInModeDialog does: sizeToScene() from a listener of visible, before managed follows.
    private void open() throws Exception {
        Fx.run(() -> {
            var intro = wrapped("People will sign in by picking their name, without a PIN. What they do is still "
                    + "recorded under their name.");
            var warningText = wrapped(LONG);
            var warning = new VBox(warningText);
            warning.visibleProperty().bind(shown);
            warning.managedProperty().bind(shown);
            var root = new VBox(12, intro, warning, new Label("PIN"));
            root.setMaxWidth(460);
            warning.visibleProperty()
                    .addListener((observable, before, now) ->
                            root.getScene().getWindow().sizeToScene());
            stage = new Stage();
            stage.setScene(new Scene(root));
            ContentFit.keep(stage);
            stage.show();
            labels = List.of(intro, warningText);
        });
        awaitTrue(() -> labels.getFirst().lookup(".text") != null);
    }

    private Region root() {
        return (Region) stage.getScene().getRoot();
    }

    private static Label wrapped(String text) {
        var label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    private static boolean cutOff(Label label) {
        var text = (Text) label.lookup(".text");
        return text == null || !text.getText().equals(label.getText());
    }

    private static void awaitTrue(Callable<Boolean> condition) throws Exception {
        long deadline =
                System.nanoTime() + Duration.ofSeconds(Fx.TIMEOUT_SECONDS).toNanos();
        while (!Fx.call(condition)) {
            assertThat(System.nanoTime()).as("time left to wait").isLessThan(deadline);
            Thread.sleep(20);
        }
    }
}
