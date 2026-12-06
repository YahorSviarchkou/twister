package com.twister.desktop.print;

import com.google.zxing.WriterException;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

/**
 * A QR code as vector shapes, so that the printer draws it at its own resolution instead of scaling a screen image.
 * Each run of dark modules in a row is one rectangle; joined runs leave no seams between modules.
 */
final class QrCode {

    // The quiet zone the standard asks for around the code, in modules.
    private static final int QUIET_ZONE = 4;

    private QrCode() {}

    /**
     * @param size the most the square with its quiet zone may take, in the units of the page (points when printed)
     * @throws IllegalArgumentException if the text does not fit into a QR code
     */
    static Node of(String text, double size) {
        ByteMatrix matrix = encode(text);
        int modules = matrix.getWidth() + 2 * QUIET_ZONE;
        // Whole units: modules of one size on screen too, where unequal ones make the preview hard to scan.
        double module = Math.max(1, Math.floor(size / modules));
        var code = new Group();
        code.getStyleClass().add("tw-print-qr");
        var background = new Rectangle(module * modules, module * modules, Color.WHITE);
        code.getChildren().add(background);
        for (int y = 0; y < matrix.getHeight(); y++) {
            int x = 0;
            while (x < matrix.getWidth()) {
                if (matrix.get(x, y) != 1) {
                    x++;
                    continue;
                }
                int start = x;
                while (x < matrix.getWidth() && matrix.get(x, y) == 1) {
                    x++;
                }
                var run = new Rectangle(
                        (start + QUIET_ZONE) * module, (y + QUIET_ZONE) * module, (x - start) * module, module);
                run.setFill(Color.BLACK);
                run.setSmooth(false);
                code.getChildren().add(run);
            }
        }
        return code;
    }

    // Level M survives about 15% damaged modules: enough for a tag in a workshop, still small for a short number.
    private static ByteMatrix encode(String text) {
        try {
            return Encoder.encode(text, ErrorCorrectionLevel.M).getMatrix();
        } catch (WriterException e) {
            throw new IllegalArgumentException("Cannot encode " + text + " as a QR code", e);
        }
    }
}
