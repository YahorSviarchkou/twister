package com.twister.fx.javafx.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import atlantafx.base.controls.Notification;
import atlantafx.base.theme.PrimerLight;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.fx.javafx.testing.Fx;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;
import javafx.animation.Animation;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.stage.Popup;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.context.support.StaticMessageSource;

class NotifierTest {

    private static final Duration LONG = Duration.ofMinutes(5);

    @BeforeAll
    static void startToolkit() throws Exception {
        Fx.start();
    }

    @BeforeEach
    void showWindow() throws Exception {
        Fx.run(() -> {
            var scene = new Scene(new StackPane(), 600, 400);
            // Per scene rather than for the whole test JVM; the popup takes it from the window it is shown over.
            scene.setUserAgentStylesheet(new PrimerLight().getUserAgentStylesheet());
            var stage = new Stage();
            stage.setScene(scene);
            stage.show();
        });
    }

    @AfterEach
    void hideWindows() throws Exception {
        Fx.hideAllWindows();
    }

    @Test
    void theBarCountsDownTheWholeTimeTheNotificationIsShown() throws Exception {
        var notifier = notifier(Duration.ofSeconds(7));

        notifier.success("saved");
        Fx.flush();

        var countdown = Fx.call(() -> notifier.shown().getFirst().countdown());
        assertThat(Fx.call(countdown::getTotalDuration)).isEqualTo(javafx.util.Duration.seconds(7));
        assertThat(Fx.call(countdown::getStatus)).isEqualTo(Animation.Status.RUNNING);
        assertThat(Fx.call(NotifierTest::popupShowing)).isTrue();
    }

    @Test
    void theNotificationLeavesWhenTheBarRunsOut() throws Exception {
        var notifier = notifier(Duration.ofMillis(150));

        notifier.info("saved");
        Fx.flush();
        assertThat(Fx.call(() -> notifier.shown().size())).isOne();

        awaitTrue(() -> notifier.shown().isEmpty());
        assertThat(Fx.call(NotifierTest::popupShowing)).isFalse();
    }

    @Test
    void theMouseOverTheNotificationHoldsTheBarUntilItLeaves() throws Exception {
        var notifier = notifier(LONG);
        notifier.success("saved");
        Fx.flush();
        var notification = Fx.call(() -> notifier.shown().getFirst());
        var countdown = notification.countdown();

        Fx.run(() -> mouse(notification.node(), MouseEvent.MOUSE_ENTERED));
        var held = Fx.call(countdown::getCurrentTime);
        Thread.sleep(100);
        Fx.flush();

        assertThat(Fx.call(countdown::getStatus)).isEqualTo(Animation.Status.PAUSED);
        assertThat(Fx.call(countdown::getCurrentTime)).isEqualTo(held);

        Fx.run(() -> mouse(notification.node(), MouseEvent.MOUSE_EXITED));

        assertThat(Fx.call(countdown::getStatus)).isEqualTo(Animation.Status.RUNNING);
        assertThat(Fx.call(() -> notifier.shown().size())).isOne();
    }

    @Test
    void theSixthNotificationPushesOutTheOldestAndStopsItsClock() throws Exception {
        var notifier = notifier(LONG);
        notifier.info("saved");
        Fx.flush();
        var oldest = Fx.call(() -> notifier.shown().getFirst());

        for (int i = 0; i < 5; i++) {
            notifier.info("saved");
        }
        Fx.flush();

        assertThat(Fx.call(notifier::shown)).hasSize(5).doesNotContain(oldest);
        assertThat(Fx.call(() -> oldest.countdown().getStatus())).isEqualTo(Animation.Status.STOPPED);
        assertThat(Fx.call(() -> oldest.node().getParent())).isNull();
    }

    @Test
    void theCloseButtonStopsTheClock() throws Exception {
        var notifier = notifier(LONG);
        notifier.success("saved");
        Fx.flush();
        var notification = Fx.call(() -> notifier.shown().getFirst());

        Fx.run(() -> {
            var control = (Notification) notification.node().lookup(".notification");
            control.getOnClose().handle(new Event(Event.ANY));
        });

        assertThat(Fx.call(notifier::shown)).isEmpty();
        assertThat(Fx.call(() -> notification.countdown().getStatus())).isEqualTo(Animation.Status.STOPPED);
        assertThat(Fx.call(NotifierTest::popupShowing)).isFalse();
    }

    @Test
    void errorsAndWarningsStayUntilClosedAndRepeatNothing() throws Exception {
        var notifier = notifier(Duration.ofMillis(100));
        notifier.error("saved");
        notifier.warning("saved");
        notifier.error("saved");
        notifier.success("saved");
        Fx.flush();

        awaitTrue(() -> notifier.shown().size() == 2);
        Thread.sleep(150);
        assertThat(Fx.call(notifier::shown)).hasSize(2).allMatch(CountdownNotification::stays);

        notifier.dismissErrors();
        assertThat(Fx.call(notifier::shown)).isEmpty();
        assertThat(Fx.call(NotifierTest::popupShowing)).isFalse();
    }

    @Test
    void newsGivesWayBeforeAnErrorDoes() throws Exception {
        var notifier = notifier(LONG);
        notifier.error("saved");
        for (int i = 0; i < 5; i++) {
            notifier.info("saved");
        }
        Fx.flush();

        assertThat(Fx.call(notifier::shown)).hasSize(5).anyMatch(CountdownNotification::stays);
    }

    @Test
    void newsNeverPushesAnUnreadErrorOut() throws Exception {
        var messages = new StaticMessageSource();
        for (int i = 0; i < 6; i++) {
            messages.addMessage("error" + i, Locale.ENGLISH, "Error " + i);
        }
        var notifier = new Notifier(new FxMessages(messages, Locale.ENGLISH), LONG);
        for (int i = 0; i < 6; i++) {
            notifier.error("error" + i);
        }
        notifier.success("error0");
        Fx.flush();

        assertThat(Fx.call(notifier::shown).stream().filter(CountdownNotification::stays))
                .hasSize(6);
        notifier.dismissErrors();
    }

    // Whichever of the two windows has the focus, which a test cannot choose: the error goes on over the other one.
    @Test
    void anErrorMovesToTheWindowLeftWhenItsOwnCloses() throws Exception {
        var notifier = notifier(LONG);
        Fx.run(() -> {
            var stage = new Stage();
            stage.setScene(new Scene(new StackPane(), 300, 200));
            stage.show();
        });
        notifier.error("saved");
        Fx.flush();
        Window over = Fx.call(NotifierTest::popupOwner);
        assertThat(over).isNotNull();

        Fx.run(over::hide);

        awaitTrue(NotifierTest::popupShowing);
        assertThat(Fx.call(NotifierTest::popupOwner)).isNotSameAs(over);
        assertThat(Fx.call(notifier::shown)).hasSize(1);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"info,    accent,  #0969da", "success, success, #2da44e"})
    void theBarIsPaintedInTheThemeColourOfTheKind(String kind, String styleClass, String colour) throws Exception {
        var notifier = notifier(LONG);
        BiConsumer<Notifier, String> post = kind.equals("info") ? Notifier::info : Notifier::success;

        post.accept(notifier, "saved");
        Fx.flush();

        Region bar = Fx.call(() -> {
            var notification = notifier.shown().getFirst();
            notification.node().applyCss();
            return notification.bar();
        });
        assertThat(Fx.call(bar::getStyleClass)).containsExactly(CountdownNotification.BAR_STYLE_CLASS, styleClass);
        assertThat(Fx.call(() -> bar.getBackground().getFills().getFirst().getFill()))
                .isEqualTo(Color.web(colour));
    }

    private static Notifier notifier(Duration visibleFor) {
        var source = new StaticMessageSource();
        source.addMessage("saved", Locale.ENGLISH, "Saved");
        return new Notifier(new FxMessages(source, Locale.ENGLISH), visibleFor);
    }

    private static Window popupOwner() {
        return Window.getWindows().stream()
                .filter(window -> window instanceof Popup && window.isShowing())
                .map(window -> ((Popup) window).getOwnerWindow())
                .findFirst()
                .orElse(null);
    }

    private static boolean popupShowing() {
        return Window.getWindows().stream().anyMatch(window -> window instanceof Popup && window.isShowing());
    }

    private static void mouse(Node node, javafx.event.EventType<MouseEvent> type) {
        Event.fireEvent(
                node,
                new MouseEvent(
                        type,
                        0,
                        0,
                        0,
                        0,
                        MouseButton.NONE,
                        0,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        false,
                        null));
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
