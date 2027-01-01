package com.twister.desktop.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.access.DesktopSession;
import com.twister.desktop.shared.HeldBackground;
import com.twister.domain.order.OrderId;
import com.twister.fx.javafx.navigation.Navigator;
import com.twister.fx.javafx.view.View;
import com.twister.workflow.order.support.SwitchableActor;
import com.twister.workflow.order.support.TestWorkflow;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.Parent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A number from a tag opens one card, and only where and for whom it was asked. */
class OrderByNumberTest {

    private final TestWorkflow workflow = new TestWorkflow();
    private final CountingNavigator navigator = new CountingNavigator();
    private final DesktopSession session = new DesktopSession(Runnable::run);
    private final HeldBackground background = new HeldBackground();
    private final OrderByNumber orders = new OrderByNumber(workflow.find, navigator, session, background);
    private final List<Boolean> answers = new ArrayList<>();
    private final List<String> refusals = new ArrayList<>();
    private String first;
    private String second;

    @BeforeEach
    void twoOrders() {
        first = number(workflow.newOrder());
        second = number(workflow.newOrder());
        session.signIn(SwitchableActor.FRONT_DESK);
    }

    @Test
    void aNumberSentTwiceOpensOneCard() {
        open(first);
        open(first + " ");
        background.finishAll();

        assertThat(navigator.opened).isEqualTo(1);
        assertThat(answers).containsExactly(true);
    }

    @Test
    void theLastNumberWins() {
        open(first);
        open(second);
        background.finishAll();

        assertThat(navigator.opened).isEqualTo(1);
        assertThat(answers).containsExactly(true);

        open("1999-0001");
        background.finishAll();
        assertThat(navigator.opened).isEqualTo(1);
        assertThat(answers).containsExactly(true, false);
    }

    @Test
    void anAnswerAfterLeavingTheScreenIsDropped() {
        open(first);
        navigator.switchTo(Object.class);
        background.finishAll();

        assertThat(navigator.opened).isZero();
        assertThat(answers).isEmpty();
    }

    @Test
    void anAnswerAfterTheAppWasLockedIsDroppedEvenForTheSamePerson() {
        open(first);
        session.lock();
        session.signIn(SwitchableActor.FRONT_DESK);
        background.finishAll();

        assertThat(navigator.opened).isZero();
        assertThat(answers).isEmpty();
        assertThat(refusals).isEmpty();

        open(first);
        background.finishAll();
        assertThat(navigator.opened).isEqualTo(1);
    }

    private void open(String number) {
        orders.open(number, answers::add, refusals::add);
    }

    private String number(OrderId id) {
        return workflow.stored(id).number().toString();
    }

    private static final class CountingNavigator implements Navigator {

        private final ReadOnlyObjectWrapper<View<?>> current = new ReadOnlyObjectWrapper<>(new View<>(null, "orders"));
        private int opened;

        @Override
        public void attach(Consumer<? super Parent> host) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <C> C open(Class<C> controllerType, Consumer<? super C> prepare) {
            opened++;
            current.set(new View<>(null, "card " + opened));
            return null;
        }

        @Override
        public <C> C switchTo(Class<C> controllerType, Consumer<? super C> prepare) {
            current.set(new View<>(null, "another"));
            return null;
        }

        @Override
        public boolean confirmLeaving() {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean back() {
            throw new UnsupportedOperationException();
        }

        @Override
        public ReadOnlyObjectProperty<View<?>> currentProperty() {
            return current.getReadOnlyProperty();
        }
    }
}
