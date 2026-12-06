package com.twister.fx.javafx.splash;

import static org.assertj.core.api.Assertions.assertThat;

import javafx.geometry.Point2D;
import javafx.geometry.Rectangle2D;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SplashWindowTest {

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "taskbar at the bottom,              0,    0, 1920, 1040,  524,  300,   698, 370",
        "taskbar on the left,               48,    0, 1872, 1080,  524,  300,   722, 390",
        "taskbar at the top,                 0,   40, 1920, 1040,  524,  300,   698, 410",
        "right of another screen,         1920,    0, 1280,  984,  400,  300,  2360, 342",
        "above and left of another,      -1280, -200, 1280, 1024,  400,  300,  -840, 162",
        "wider than the screen,              0,    0,  800,  600, 1000,  300,     0, 150",
        "taller than the screen,             0,    0,  800,  600,  400,  700,   200,   0",
        "bigger than an offset screen,     100,   50,  800,  600, 1000,  700,   100,  50"
    })
    void centersTheWindowInTheVisualBounds(
            String name,
            double minX,
            double minY,
            double screenWidth,
            double screenHeight,
            double width,
            double height,
            double expectedX,
            double expectedY) {
        assertThat(SplashWindow.center(new Rectangle2D(minX, minY, screenWidth, screenHeight), width, height))
                .as(name)
                .isEqualTo(new Point2D(expectedX, expectedY));
    }
}
