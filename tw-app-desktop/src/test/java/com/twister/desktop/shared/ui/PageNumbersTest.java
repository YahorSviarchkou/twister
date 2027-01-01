package com.twister.desktop.shared.ui;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PageNumbersTest {

    @Test
    void showsTheEndsAndTheNeighboursWithGapsBetween() {
        assertThat(PageNumbers.around(1, 1)).containsExactly(1);
        assertThat(PageNumbers.around(2, 3)).containsExactly(1, 2, 3);
        assertThat(PageNumbers.around(1, 26)).containsExactly(1, 2, PageNumbers.GAP, 26);
        assertThat(PageNumbers.around(13, 26)).containsExactly(1, PageNumbers.GAP, 12, 13, 14, PageNumbers.GAP, 26);
        assertThat(PageNumbers.around(26, 26)).containsExactly(1, PageNumbers.GAP, 25, 26);
        // A gap never hides a single page.
        assertThat(PageNumbers.around(4, 7)).containsExactly(1, 2, 3, 4, 5, 6, 7);
    }
}
