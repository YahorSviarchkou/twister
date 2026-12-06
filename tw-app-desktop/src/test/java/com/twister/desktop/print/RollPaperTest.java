package com.twister.desktop.print;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class RollPaperTest {

    private static final Paper A4 = new Paper(210, 297);
    private static final Paper LETTER = new Paper(215.9, 279.4);
    private static final Paper SHORT_ROLL = new Paper(80, 297);
    private static final Paper LONG_ROLL = new Paper(80, 3276);
    private static final Paper PRINTABLE_ROLL = new Paper(72, 200);
    private static final Paper ROLL_58 = new Paper(58, 297);

    @Test
    void aReceiptPrinterOffersTheRollByItsWidthAndTheLongestIsTaken() {
        assertThat(among(A4, SHORT_ROLL, LONG_ROLL, ROLL_58)).isEqualTo(LONG_ROLL);
        assertThat(among(PRINTABLE_ROLL, A4)).isEqualTo(PRINTABLE_ROLL);
    }

    @Test
    void anOfficePrinterOrA58MillimetreRollOffersNone() {
        assertThat(among(A4, LETTER, ROLL_58)).isNull();
        assertThat(among()).isNull();
    }

    private static Paper among(Paper... papers) {
        return RollPaper.among(List.of(papers), Paper::widthPoints, Paper::heightPoints)
                .orElse(null);
    }

    private record Paper(double widthMm, double heightMm) {
        double widthPoints() {
            return widthMm * IntakePages.POINTS_PER_MM;
        }

        double heightPoints() {
            return heightMm * IntakePages.POINTS_PER_MM;
        }
    }
}
