package com.twister.fx.javafx.navigation;

import com.twister.fx.javafx.view.View;
import java.util.function.Consumer;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.scene.Parent;

/** Moves between screens, so that they do not know each other. Call it on the FX thread. */
public interface Navigator {

    /** Sets where screens appear, for example {@code borderPane::setCenter}. Shows the current one at once. */
    void attach(Consumer<? super Parent> host);

    /** Shows a screen on top of the current one, which {@link #back()} returns to. */
    default <C> C open(Class<C> controllerType) {
        return open(controllerType, controller -> {});
    }

    /** @param prepare receives the controller before the screen is shown, to pass parameters */
    <C> C open(Class<C> controllerType, Consumer<? super C> prepare);

    /** Shows a screen and forgets the history, as a menu item does. */
    default <C> C switchTo(Class<C> controllerType) {
        return switchTo(controllerType, controller -> {});
    }

    /** @param prepare receives the controller before the screen is shown, to pass parameters */
    <C> C switchTo(Class<C> controllerType, Consumer<? super C> prepare);

    /**
     * As {@link #switchTo}, but asks first if an open screen has {@link UnsavedInput}. For every step a user takes;
     * {@code switchTo} itself never asks, as for the screen of the next person.
     *
     * @return false if the user stays
     */
    default <C> boolean leaveFor(Class<C> controllerType, Consumer<? super C> prepare) {
        if (!confirmLeaving()) {
            return false;
        }
        switchTo(controllerType, prepare);
        return true;
    }

    default <C> boolean leaveFor(Class<C> controllerType) {
        return leaveFor(controllerType, controller -> {});
    }

    /**
     * Asks whether to lose the {@link UnsavedInput} of the current screen and of those behind it.
     *
     * @return true if there is none or the user lets it go
     */
    boolean confirmLeaving();

    /**
     * Asks first if the current screen has {@link UnsavedInput}.
     *
     * @return false if there was nowhere to go back to or the user stays
     */
    boolean back();

    ReadOnlyObjectProperty<View<?>> currentProperty();
}
