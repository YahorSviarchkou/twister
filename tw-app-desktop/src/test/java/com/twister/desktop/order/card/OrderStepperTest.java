package com.twister.desktop.order.card;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.twister.desktop.app.FxPlatform;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.WorkItemAction;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.ApproveEstimate;
import com.twister.workflow.order.OpenOrder;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.SubmitEstimate;
import com.twister.workflow.order.support.TestWorkflow;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.ResourceBundleMessageSource;

class OrderStepperTest {

    /** The width of the order card header in a maximised window on a small laptop screen. */
    private static final double CARD_WIDTH = 868;

    private final TestWorkflow workflow = new TestWorkflow();

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @Test
    void russianStepsShareTheRowEqually() throws Exception {
        var card = card(estimateInApproval());

        onFx(() -> {
            var steps = steps(layOut(card, "ru"));

            assertThat(steps)
                    .allSatisfy(step -> assertThat(step.getWidth())
                            .isCloseTo(steps.getFirst().getWidth(), within(1.0)));
            assertThat(steps)
                    .extracting(step -> stepLabel(step).getText())
                    .containsExactly("Принят", "Диагностика", "Согласование", "В работе", "Готов", "Выдан");
        });
    }

    /** The stepper sits above the tabs outside any scroll, so a tall stepper pushes the tabs off the screen. */
    @ParameterizedTest
    @CsvSource({"ru, false", "ru, true", "en, false", "en, true"})
    void stepsStayLowAndShowTheirWholeTexts(String language, boolean waitingForParts) throws Exception {
        var id = estimateInApproval();
        if (waitingForParts) {
            approve(id);
            workflow.move(id, workflow.stored(id).items().getFirst().id(), WorkItemAction.WAIT_FOR_PARTS);
        }
        var card = card(id);

        onFx(() -> {
            var stepper = layOut(card, language);

            assertThat(stepper.getWidth()).isBetween(CARD_WIDTH - 40, CARD_WIDTH);
            assertThat(stepper.getHeight()).isLessThan(120);
            assertThat(stepper.prefHeight(stepper.getWidth())).isLessThan(120);
            assertThat(stepper.lookupAll(".tw-step-waiting")).hasSize(waitingForParts ? 1 : 0);
            for (var step : steps(stepper)) {
                assertThat(step.getBoundsInParent().getMaxY()).isLessThanOrEqualTo(stepper.getHeight() + 0.5);
                for (Node child : step.getChildrenUnmodifiable()) {
                    assertThat(child.getBoundsInParent().getMaxX()).isLessThanOrEqualTo(step.getWidth() + 0.5);
                    assertThat(child.getBoundsInParent().getMaxY()).isLessThanOrEqualTo(step.getHeight() + 0.5);
                    if (child instanceof Label label) {
                        var rendered = (Text) label.lookup(".text");
                        assertThat(rendered.getText()).isEqualTo(label.getText());
                        assertThat(rendered.getBoundsInParent().getMaxX()).isLessThanOrEqualTo(label.getWidth());
                        assertThat(rendered.getBoundsInParent().getMaxY()).isLessThanOrEqualTo(label.getHeight());
                    }
                }
            }
        });
    }

    /** Windows UI Automation skips plain containers, so the step's label has to say everything. */
    @Test
    void eachStepLabelTellsAScreenReaderItsStateAndDetails() throws Exception {
        var id = estimateInApproval();
        approve(id);
        workflow.move(id, workflow.stored(id).items().getFirst().id(), WorkItemAction.WAIT_FOR_PARTS);
        var waiting = card(id);
        workflow.cancel(id, "Parts unavailable");
        var cancelled = card(id);

        onFx(() -> {
            String now = times(Locale.ENGLISH).format(workflow.clock.instant());
            var stepper = layOut(waiting, "en");

            assertThat(steps(stepper))
                    .extracting(step -> stepLabel(step).getAccessibleText())
                    .containsExactly(
                            "Accepted, done, " + now + ", Owner",
                            "Diagnosis, done, " + now + ", Owner",
                            "Approval, done, " + now + ", Owner",
                            "In progress, current, Waiting for parts, since " + now + ", Owner",
                            "Ready, not yet",
                            "Handed over, not yet");
            assertThat(steps(stepper)).extracting(Node::getAccessibleText).containsOnlyNulls();

            stepper.show(OrderSteps.of(cancelled), OrderSteps.cancellationNote(cancelled));
            assertThat(stepLabel(steps(stepper).get(3)).getAccessibleText())
                    .isEqualTo("In progress, cancelled here, " + now + ", Owner, Parts unavailable");
        });
    }

    private OrderId estimateInApproval() {
        var id = workflow.diagnosedOrder();
        workflow.addItem(id, 100);
        workflow.submitEstimate.handle(new SubmitEstimate(id));
        return id;
    }

    private void approve(OrderId id) {
        workflow.approveEstimate.handle(
                new ApproveEstimate(id, workflow.stored(id).version(), ApprovalChannel.PHONE, "Olga"));
    }

    private OrderCard card(OrderId id) {
        return workflow.openOrder.handle(new OpenOrder(id));
    }

    /** Puts the stepper into the card header above the tabs, as the order card does, and lays the scene out. */
    private OrderStepper layOut(OrderCard card, String language) {
        Locale locale = Locale.forLanguageTag(language);
        var source = new ResourceBundleMessageSource();
        source.setBasenames("i18n/desktop/messages", "i18n/core/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        var stepper = new OrderStepper(new FxMessages(source, locale), times(locale));
        stepper.show(OrderSteps.of(card), OrderSteps.cancellationNote(card));

        var header = new VBox(new StackPane(stepper));
        header.getStyleClass().add("tw-card-header");
        var tabs = new Region();
        VBox.setVgrow(tabs, Priority.ALWAYS);
        var root = new VBox(header, tabs);
        var scene = new Scene(root, CARD_WIDTH, 640);
        scene.getStylesheets().add(getClass().getResource("/styles/twister.css").toExternalForm());
        root.applyCss();
        root.layout();
        return stepper;
    }

    private DateTimeFormatter times(Locale locale) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
                .withLocale(locale)
                .withZone(workflow.clock.getZone());
    }

    private static List<VBox> steps(OrderStepper stepper) {
        return stepper.getChildren().stream().map(VBox.class::cast).toList();
    }

    private static Label stepLabel(VBox step) {
        return (Label) step.lookup(".tw-step-label");
    }

    private static void onFx(Runnable body) throws Exception {
        var task = new FutureTask<Void>(body, null);
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}
