package com.twister.fx.javafx.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.fx.javafx.testing.Fx;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.stage.Screen;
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

    // A late part grows the window; at the bottom of the screen it then moves up, so that nothing ends below.
    @Test
    void aWindowThatGrowsAtTheBottomOfTheScreenMovesUp() throws Exception {
        open();
        Rectangle2D screen = Fx.call(ContentFitTest::screen);
        Fx.run(() -> stage.setY(screen.getMaxY() - stage.getHeight()));
        awaitTrue(() -> Math.abs(stage.getY() + stage.getHeight() - screen.getMaxY()) < 1);
        double low = Fx.call(stage::getHeight);

        Fx.run(() -> shown.set(true));

        awaitTrue(() -> stage.getHeight() > low
                && stage.getY() + stage.getHeight() <= screen.getMaxY() + 0.5
                && labels.stream().noneMatch(ContentFitTest::cutOff));
    }

    @Test
    void aWindowTheOwnerMovedStaysThere() throws Exception {
        open();
        Rectangle2D screen = Fx.call(ContentFitTest::screen);
        awaitQuiet();
        double moved = screen.getMaxY() - 40;

        Fx.run(() -> stage.setY(moved));
        Fx.run(() -> root().requestLayout());
        Thread.sleep(200);
        Fx.flush();

        assertThat(Fx.call(stage::getY)).isEqualTo(moved);
    }

    // Narrower, the texts wrap into more lines and want more height; a window that has room for them stays put.
    @Test
    void aPlacedWindowNarrowedWithRoomForItsTextsStaysThere() throws Exception {
        open();
        Rectangle2D screen = Fx.call(ContentFitTest::screen);
        Fx.run(() -> stage.setHeight(410));
        awaitQuiet();
        double wide = Fx.call(() -> root().prefHeight(stage.getScene().getWidth()));
        double x = screen.getMinX() - 40;
        double y = screen.getMinY() + 100;
        Fx.run(() -> {
            stage.setX(x);
            stage.setY(y);
        });
        awaitQuiet();

        Fx.run(() -> stage.setWidth(240));
        awaitTrue(() -> stage.getScene().getWidth() <= 240);
        awaitQuiet();

        assertThat(Fx.call(() -> root().prefHeight(240)))
                .as("wrapped into more lines")
                .isGreaterThan(wide);

        assertThat(Fx.call(stage::getHeight)).isEqualTo(410);
        assertThat(Fx.call(stage::getX)).isEqualTo(x);
        assertThat(Fx.call(stage::getY)).isEqualTo(y);
    }

    // Issue 150 review: the print preview opened at its 760 pixels on a lower screen, with its buttons below it, and
    // moving it up took a pulse after pulse without end.
    @Test
    void aWindowTallerThanTheScreenFitsIntoItAndSettles() throws Exception {
        Rectangle2D screen = Fx.call(ContentFitTest::screen);
        Fx.run(() -> {
            var root = new VBox(new Label("Print"));
            root.setPrefSize(screen.getWidth() + 200, screen.getHeight() + 300);
            stage = new Stage();
            stage.setScene(new Scene(root));
            ContentFit.keep(stage);
            stage.show();
        });

        awaitTrue(() -> stage.getHeight() <= screen.getHeight() + 0.5
                && stage.getWidth() <= screen.getWidth() + 0.5
                && stage.getY() >= screen.getMinY() - 0.5
                && stage.getX() >= screen.getMinX() - 0.5);
        int[] changes = awaitQuiet();
        Thread.sleep(300);
        Fx.flush();
        assertThat(Fx.call(() -> changes[0])).as("window changes once settled").isZero();
        assertThat(Fx.call(() -> changes[1])).as("pulses once settled").isZero();
    }

    /** Waits until the window settles, then counts its changes and the pulses of its scene from there on. */
    private int[] awaitQuiet() throws Exception {
        var changes = new int[2];
        Fx.run(() -> {
            for (var bound : List.of(
                    stage.xProperty(),
                    stage.yProperty(),
                    stage.widthProperty(),
                    stage.heightProperty(),
                    stage.minWidthProperty(),
                    stage.minHeightProperty())) {
                bound.addListener((observable, before, now) -> changes[0]++);
            }
            stage.getScene().addPostLayoutPulseListener(() -> changes[1]++);
        });
        long deadline =
                System.nanoTime() + Duration.ofSeconds(Fx.TIMEOUT_SECONDS).toNanos();
        int[] seen;
        do {
            seen = Fx.call(changes::clone);
            Thread.sleep(150);
            Fx.flush();
            assertThat(System.nanoTime()).as("time left to wait").isLessThan(deadline);
        } while (!Arrays.equals(seen, Fx.call(changes::clone)));
        Fx.run(() -> Arrays.fill(changes, 0));
        return changes;
    }

    private static Rectangle2D screen() {
        return Screen.getPrimary().getVisualBounds();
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
