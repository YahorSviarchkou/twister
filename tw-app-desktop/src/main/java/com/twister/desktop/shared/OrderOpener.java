package com.twister.desktop.shared;

import java.util.function.Consumer;

/** Opens the card of an order from any screen by the number on its receipt or tag. */
public interface OrderOpener {

    /**
     * Opens the card over the current screen if an order has this number, in any status.
     *
     * @param number as typed or scanned; anything but a whole order number finds nothing
     * @param onDone receives whether the card was opened
     * @param onRefused receives the message key of a refusal
     */
    void open(String number, Consumer<Boolean> onDone, Consumer<String> onRefused);
}
