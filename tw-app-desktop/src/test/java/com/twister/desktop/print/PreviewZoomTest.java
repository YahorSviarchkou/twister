package com.twister.desktop.print;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.twister.desktop.print.PreviewZoom.Fit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PreviewZoomTest {

    private final PreviewZoom zoom = new PreviewZoom();

    @BeforeEach
    void anA4SheetInAWideWindow() {
        zoom.setPaper(600, 840);
        zoom.setSpace(960, 560);
    }

    @Test
    void theWidthIsFittedFirstAndFollowsTheWindow() {
        assertThat(zoom.percentProperty().get()).isEqualTo(120);
        assertThat(zoom.scale()).isCloseTo(1.6, within(0.001));

        zoom.setSpace(800, 560);
        assertThat(zoom.percentProperty().get()).isEqualTo(100);
    }

    @Test
    void theWholePageFitsBothWays() {
        zoom.fitProperty().set(Fit.WHOLE_PAGE);

        assertThat(zoom.percentProperty().get()).isEqualTo(50);
        assertThat(zoom.scale() * 840).isLessThanOrEqualTo(560);
    }

    @Test
    void aStepLeavesTheFitAndStaysWhenTheWindowChanges() {
        zoom.in();
        assertThat(zoom.fitProperty().get()).isNull();
        assertThat(zoom.percentProperty().get()).isEqualTo(125);

        zoom.out();
        zoom.out();
        assertThat(zoom.percentProperty().get()).isEqualTo(75);
        zoom.setSpace(300, 300);
        assertThat(zoom.percentProperty().get()).isEqualTo(75);

        for (int i = 0; i < 20; i++) {
            zoom.in();
        }
        assertThat(zoom.percentProperty().get()).isEqualTo(300);
        for (int i = 0; i < 20; i++) {
            zoom.out();
        }
        assertThat(zoom.percentProperty().get()).isEqualTo(25);
    }

    @Test
    void aNarrowRollIsNotBlownUpToTheWholeWidth() {
        zoom.setPaper(220, 500);

        assertThat(zoom.percentProperty().get()).isEqualTo(150);
    }
}
