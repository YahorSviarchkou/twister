package com.twister.fx.javafx.dialog;

/**
 * A modal dialog whose input outlasts {@link Dialogs#suspend}: it comes back as it was for the same person. Others
 * close for good then, such as those that show a secret. It closes itself through {@link DialogWindow#close}, so that
 * a save that ends out of sight does not bring it back.
 */
public interface SuspendableDialog {

    /** Called before the dialog goes out of sight; the place to clear what must not wait, such as a PIN. */
    default void suspending() {}
}
