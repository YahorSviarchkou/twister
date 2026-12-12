package com.twister.desktop.access;

import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

/** The plain text of the system clipboard, behind an interface so that tests need no desktop. FX thread only. */
interface CodeClipboard {

    /** The plain text on the clipboard, {@code null} if it holds none. */
    String text();

    void put(String text);

    void clear();

    /** The system clipboard, looked up at each call, as Spring may create the caller off the FX thread. */
    static CodeClipboard system() {
        return new CodeClipboard() {
            @Override
            public String text() {
                var clipboard = Clipboard.getSystemClipboard();
                return clipboard.hasString() ? clipboard.getString() : null;
            }

            @Override
            public void put(String text) {
                // TODO(discuss): exclude the copied code from Windows clipboard history and cloud sync
                // (CanIncludeInClipboardHistory / CanUploadToCloudClipboard formats) — needs a spike on Windows
                var content = new ClipboardContent();
                content.putString(text);
                Clipboard.getSystemClipboard().setContent(content);
            }

            @Override
            public void clear() {
                Clipboard.getSystemClipboard().clear();
            }
        };
    }
}
