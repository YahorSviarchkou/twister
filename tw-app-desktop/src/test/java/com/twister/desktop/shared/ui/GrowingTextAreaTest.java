package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.twister.desktop.app.FxPlatform;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The area over a table that takes the rest of the height, on a window too low for both, in the app's stylesheet. */
class GrowingTextAreaTest {

    private static final String FIVE_LINES =
            "Brake fluid empty\nPads worn\nChain stretched\nRear tyre cut\nCable frayed";

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @Test
    void theTableCannotSqueezeTheTextOutOfSight() throws Exception {
        record Heights(Shown empty, Shown five) {}
        Heights heights = onFx(() -> {
            var window = new Window();
            return new Heights(show(window, ""), show(window, FIVE_LINES));
        });

        assertThat(heights.five().hidden()).isLessThanOrEqualTo(0.5);
        assertThat(heights.five().height()).isGreaterThan(heights.empty().height());
    }

    @Test
    void wrappedLinesCountAsRows() throws Exception {
        record Heights(Shown empty, Shown wrapped) {}
        Heights heights = onFx(() -> {
            var window = new Window();
            return new Heights(
                    show(window, ""), show(window, "The rear brake pads are worn down to the metal. ".repeat(8)));
        });

        assertThat(heights.wrapped().text()).isGreaterThan(heights.empty().text() * 3);
        assertThat(heights.wrapped().hidden()).isLessThanOrEqualTo(0.5);
    }

    @Test
    void itStopsGrowingAtTheCapAndScrollsThen() throws Exception {
        record Heights(Shown ten, Shown twenty) {}
        Heights heights = onFx(() -> {
            var window = new Window();
            return new Heights(show(window, "line\n".repeat(9) + "line"), show(window, "line\n".repeat(19) + "line"));
        });

        assertThat(heights.ten().hidden()).isLessThanOrEqualTo(0.5);
        assertThat(heights.twenty().height()).isCloseTo(heights.ten().height(), within(0.5));
        assertThat(heights.twenty().hidden()).isPositive();
    }

    @Test
    void itShrinksBackToThreeRowsWhenTheTextGoes() throws Exception {
        record Heights(Shown empty, Shown full, Shown cleared) {}
        Heights heights = onFx(() -> {
            var window = new Window();
            return new Heights(show(window, ""), show(window, FIVE_LINES), show(window, "Ok"));
        });

        assertThat(heights.empty().viewport() - heights.empty().padding())
                .isCloseTo(heights.empty().text() * 3, within(1.0));
        assertThat(heights.full().height()).isGreaterThan(heights.empty().height());
        assertThat(heights.cleared().height()).isCloseTo(heights.empty().height(), within(0.5));
    }

    @Test
    void aReadOnlyAreaShowsTheWholeTextToo() throws Exception {
        Shown shown = onFx(() -> {
            var window = new Window();
            window.area.setEditable(false);
            return show(window, FIVE_LINES);
        });

        assertThat(shown.hidden()).isLessThanOrEqualTo(0.5);
    }

    // Read from the text node: the skin settles the size of its content region only on the next pulse.
    private static Shown show(Window window, String text) {
        window.area.setText(text);
        var root = window.scene.getRoot();
        root.applyCss();
        // The rows follow the width the first pass gives the text, which the second pass applies.
        root.layout();
        root.layout();
        var pane = (ScrollPane) window.area.lookup(".scroll-pane");
        var content = (Region) pane.getContent();
        return new Shown(
                window.area.getHeight(),
                pane.getViewportBounds().getHeight(),
                content.snappedTopInset() + content.snappedBottomInset(),
                content.lookup(".text").getLayoutBounds().getHeight());
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }

    /** The heights of the area, its visible part, the padding around the text and the text. */
    private record Shown(double height, double viewport, double padding, double text) {

        /** How much of the text is out of sight. */
        double hidden() {
            return text + padding - viewport;
        }
    }

    private static final class Window {

        private final GrowingTextArea area = new GrowingTextArea();
        private final Scene scene;

        Window() {
            area.setMinRowCount(3);
            area.setMaxRowCount(10);
            area.setWrapText(true);
            var table = new TableView<String>();
            VBox.setVgrow(table, Priority.ALWAYS);
            scene = new Scene(new VBox(8, area, table), 400, 240);
            scene.getStylesheets()
                    .add(GrowingTextAreaTest.class
                            .getResource("/styles/twister.css")
                            .toExternalForm());
        }
    }
}
