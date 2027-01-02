package com.twister.desktop.print;

import static org.assertj.core.api.Assertions.assertThat;

import com.twister.desktop.app.FxPlatform;
import com.twister.domain.order.Balance;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.shared.Money;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.print.WorkReceipt;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Labeled;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

/** The receipt of the completed work as laid out for printing. */
class WorkReceiptPagesTest {

    private static final double A4_WIDTH = IntakePages.A4_WIDTH - 2 * IntakePages.A4_MARGIN;
    private static final double A4_HEIGHT = IntakePages.A4_HEIGHT - 2 * IntakePages.A4_MARGIN;
    private static final Currency BYN = Currency.getInstance("BYN");
    private static final LocalDateTime HANDED_OVER = LocalDateTime.of(2026, 12, 10, 17, 30);
    private static final WorkReceipt.Job BRAKES = new WorkReceipt.Job(
            "Замена колодок",
            new Money(3_000),
            List.of(new OrderCard.Part(7, "Колодки Shimano B05S", 2, new Money(1_250), new Money(2_500))));

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @Test
    void bothPapersSayWhatWasDoneAndWhatItCost() throws Exception {
        WorkReceipt receipt =
                receipt(BYN, HANDED_OVER, List.of(BRAKES), new Balance(new Money(6_000), new Money(6_000)));
        for (PaperFormat paper : PaperFormat.values()) {
            List<String> texts = onFx(() -> {
                List<Region> pages = pages(Locale.of("ru")).build(receipt, paper, A4_WIDTH, A4_HEIGHT);
                assertThat(pages).hasSize(1);
                return texts(pages.getFirst());
            });

            assertThat(texts)
                    .as(paper.name())
                    .contains(
                            "Спица",
                            "Квитанция о работе",
                            "Не является кассовым чеком",
                            "2026-0012",
                            "Смирнов Андрей",
                            "Big.Nine 300 · Велосипед · Merida · синий",
                            "WTU 123-A",
                            "Скрипят тормоза",
                            "Выдан",
                            "Замена колодок",
                            "30,00",
                            "Колодки Shimano B05S",
                            "25,00",
                            "Диагностика",
                            "5,00",
                            "Итого, BYN",
                            "Оплачено",
                            "60,00",
                            "Гарантия",
                            "30 дней на работы.",
                            "Выдал",
                            "Заказчик")
                    .doesNotContain("Осталось доплатить", "Переплата");
        }
    }

    @Test
    void beforeTheHandoverItSaysWhatIsStillToPayAndNoCurrencyIfNoneIsChosen() throws Exception {
        WorkReceipt receipt = receipt(null, null, List.of(BRAKES), new Balance(new Money(6_000), new Money(1_500)));
        for (PaperFormat paper : PaperFormat.values()) {
            List<String> texts = onFx(() -> texts(
                    pages(Locale.US).build(receipt, paper, A4_WIDTH, A4_HEIGHT).getFirst()));

            assertThat(texts)
                    .as(paper.name())
                    .contains("Total", "60.00", "Paid", "15.00", "Still to pay", "45.00", "Printed")
                    // Nobody signs for a vehicle that is still here.
                    .doesNotContain("Handed over", "Paid too much", "Handed over by")
                    .noneMatch(text -> text.startsWith("By signing"));
        }
    }

    @Test
    void whatWasPaidTooMuchIsSaid() throws Exception {
        WorkReceipt receipt = receipt(BYN, null, List.of(), new Balance(new Money(500), new Money(700)));

        List<String> texts = onFx(() -> texts(pages(Locale.US)
                .build(receipt, PaperFormat.A4, A4_WIDTH, A4_HEIGHT)
                .getFirst()));

        assertThat(texts).contains("Paid too much", "2.00").doesNotContain("Still to pay");
    }

    // Scaled down to one page, a long list could not be read.
    @Test
    void aLongListGoesOnOverSeveralA4PagesWithNothingLostOrCutOff() throws Exception {
        List<WorkReceipt.Job> jobs = Collections.nCopies(45, BRAKES);
        WorkReceipt receipt = receipt(BYN, HANDED_OVER, jobs, new Balance(new Money(250_000), Money.ZERO));
        List<List<String>> pages = onFx(() -> {
            List<Region> built = pages(Locale.US).build(receipt, PaperFormat.A4, A4_WIDTH, A4_HEIGHT);
            assertThat(built).hasSizeGreaterThan(1).allSatisfy(page -> {
                assertThat(page.getTransforms()).isEmpty();
                assertThat(page.getHeight()).isLessThanOrEqualTo(A4_HEIGHT + 0.5);
                assertThat(page.getChildrenUnmodifiable())
                        .allSatisfy(block ->
                                assertThat(block.getBoundsInParent().getMaxY()).isLessThanOrEqualTo(A4_HEIGHT + 0.5));
            });
            return built.stream().map(WorkReceiptPagesTest::texts).toList();
        });

        assertThat(pages.stream().flatMap(List::stream))
                .filteredOn("Колодки Shimano B05S"::equals)
                .hasSize(45);
        assertThat(pages.stream().flatMap(List::stream))
                .filteredOn("Total, BYN"::equals)
                .hasSize(1);
        assertThat(pages.get(1)).first().isEqualTo("Work receipt 2026-0012, page 2");
        assertThat(pages.getLast()).contains("Warranty", "Handed over by");
    }

    @Test
    void aWarrantyOfManyLinesGoesOnInItsOwnSizeInsteadOfShrinking() throws Exception {
        String lines = "Twenty characters ok\n".repeat(180);
        WorkReceipt receipt = receipt(BYN, HANDED_OVER, List.of(BRAKES), new Balance(Money.ZERO, Money.ZERO), lines);
        List<Region> pages = onFx(() -> pages(Locale.US).build(receipt, PaperFormat.A4, A4_WIDTH, A4_HEIGHT));

        assertThat(pages)
                .hasSizeGreaterThan(1)
                .allSatisfy(page -> assertThat(page.getTransforms()).isEmpty());
        assertThat(pages.stream().flatMap(page -> texts(page).stream()))
                .filteredOn("Twenty characters ok"::equals)
                .hasSize(180);
    }

    // Some drivers offer the 80 mm roll only as sheets of 297 mm.
    @Test
    void aLongSlipGoesOnWhereTheDriverLimitsItsLength() throws Exception {
        double paper = 297 * IntakePages.POINTS_PER_MM;
        WorkReceipt receipt =
                receipt(BYN, HANDED_OVER, Collections.nCopies(30, BRAKES), new Balance(new Money(1_000), Money.ZERO));
        List<Region> slips =
                onFx(() -> pages(Locale.US).build(receipt, PaperFormat.ROLL_80, IntakePages.ROLL_WIDTH, paper));
        List<Region> endless = onFx(
                () -> pages(Locale.US).build(receipt, PaperFormat.ROLL_80, IntakePages.ROLL_WIDTH, Double.MAX_VALUE));

        assertThat(endless).hasSize(1);
        assertThat(slips).hasSizeGreaterThan(1).noneMatch(slip -> FxPrinters.isCut(slip.getHeight(), paper));
        assertThat(slips.stream().flatMap(slip -> texts(slip).stream()))
                .filteredOn("Колодки Shimano B05S"::equals)
                .hasSize(30);
    }

    // The widest amounts an order may have keep to their columns and the slip.
    @Test
    void theHighestAmountsAreNotCutShort() throws Exception {
        var job = new WorkReceipt.Job(
                "Everything", Money.LIMIT, List.of(new OrderCard.Part(7, "Frame", 1, Money.LIMIT, Money.LIMIT)));
        WorkReceipt receipt = receipt(BYN, HANDED_OVER, List.of(job), new Balance(Money.LIMIT, Money.ZERO));
        for (PaperFormat paper : PaperFormat.values()) {
            onFx(() -> {
                Region page = pages(Locale.of("ru"))
                        .build(receipt, paper, A4_WIDTH, A4_HEIGHT)
                        .getFirst();
                assertThat(page.lookupAll(".label"))
                        .map(Labeled.class::cast)
                        .filteredOn(label -> label.getText().endsWith("000,00"))
                        .isNotEmpty()
                        .allSatisfy(label -> {
                            assertThat(label.lookup(".text").getBoundsInLocal().getHeight())
                                    .as("one line")
                                    .isLessThan(2 * label.getFont().getSize());
                            assertThat(label.localToScene(label.getBoundsInLocal())
                                            .getMaxX())
                                    .isLessThanOrEqualTo(page.getWidth() + 1);
                        });
                return null;
            });
        }
    }

    private static WorkReceipt receipt(
            Currency currency, LocalDateTime handedOverAt, List<WorkReceipt.Job> jobs, Balance balance) {
        return receipt(currency, handedOverAt, jobs, balance, "30 дней на работы.");
    }

    private static WorkReceipt receipt(
            Currency currency,
            LocalDateTime handedOverAt,
            List<WorkReceipt.Job> jobs,
            Balance balance,
            String warranty) {
        return new WorkReceipt(
                new WorkshopDetails("Спица", null, null, null, null, null, null, warranty),
                PaperFormat.A4,
                currency,
                new OrderNumber(2026, 12),
                LocalDateTime.of(2026, 12, 10, 17, 31),
                LocalDateTime.of(2026, 12, 6, 10, 15),
                handedOverAt,
                "Смирнов Андрей",
                "+79162045517",
                "Big.Nine 300",
                "BIKE",
                "Merida",
                null,
                "синий",
                "WTU 123-A",
                "Скрипят тормоза",
                jobs,
                new Money(500),
                balance);
    }

    private static WorkReceiptPages pages(Locale locale) {
        var source = new ResourceBundleMessageSource();
        source.setBasenames("i18n/desktop/messages", "i18n/core/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return new WorkReceiptPages(new FxMessages(source, locale));
    }

    private static List<String> texts(Node node) {
        List<String> texts = new ArrayList<>();
        if (node instanceof Labeled labeled) {
            texts.add(labeled.getText());
        }
        if (node instanceof Parent parent) {
            parent.getChildrenUnmodifiable().forEach(child -> texts.addAll(texts(child)));
        }
        return texts;
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }
}
