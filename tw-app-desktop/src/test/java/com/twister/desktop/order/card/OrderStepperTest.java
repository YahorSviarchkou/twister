package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.twister.desktop.app.FxPlatform;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

class OrderStepperTest {

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @Test
    void russianStepLabelsFitAtNineHundredPixels() throws Exception {
        var workflow = new TestWorkflow();
        var id = workflow.diagnosedOrder();
        workflow.addItem(id, 100);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        var card = workflow.openOrder.handle(new OpenOrder(id));

        var task = new FutureTask<Void>(() -> {
            Locale locale = Locale.forLanguageTag("ru");
            var source = new ResourceBundleMessageSource();
            source.setBasenames("i18n/desktop/messages", "i18n/core/messages");
            source.setDefaultEncoding("UTF-8");
            source.setFallbackToSystemLocale(false);
            var times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                    .withLocale(locale)
                    .withZone(workflow.clock.getZone());
            var stepper = new OrderStepper(new FxMessages(source, locale), times);
            stepper.show(OrderSteps.of(card), null);

            var header = new VBox(new StackPane(stepper));
            header.getStyleClass().add("tw-card-header");
            var root = new VBox(header);
            root.setPadding(new Insets(24));
            var scene = new Scene(root, 900, 240);
            scene.getStylesheets()
                    .add(getClass().getResource("/styles/twister.css").toExternalForm());
            root.applyCss();
            root.layout();

            var steps = stepper.getChildren().stream().map(Region.class::cast).toList();
            assertThat(steps)
                    .allSatisfy(step -> assertThat(step.getWidth())
                            .isCloseTo(steps.getFirst().getWidth(), within(1.0)));
            var labels = steps.stream()
                    .map(step -> (Label) step.lookup(".tw-step-label"))
                    .toList();
            assertThat(labels)
                    .extracting(Label::getText)
                    .containsExactly("Принят", "Диагностика", "Согласование", "В работе", "Готов", "Выдан");
            assertThat(labels).allSatisfy(label -> {
                var rendered = (Text) label.lookup(".text");
                assertThat(rendered.getText()).isEqualTo(label.getText());
                assertThat(rendered.getBoundsInParent().getMaxX()).isLessThanOrEqualTo(label.getWidth());
                assertThat(rendered.getBoundsInParent().getMaxY()).isLessThanOrEqualTo(label.getHeight());
            });
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}
