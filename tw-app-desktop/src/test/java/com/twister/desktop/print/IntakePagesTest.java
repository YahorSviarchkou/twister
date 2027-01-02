package com.twister.desktop.print;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.twister.desktop.app.FxPlatform;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderTexts;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.print.IntakeDocuments;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Labeled;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.transform.Scale;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

/** The documents as laid out for printing: what they say, where the tag goes and whether a scanner reads its code. */
class IntakePagesTest {

    private static final Locale RUSSIAN = Locale.of("ru");
    private static final LocalDate DUE = LocalDate.of(2026, 12, 10);
    private static final double A4_WIDTH = IntakePages.A4_WIDTH - 2 * IntakePages.A4_MARGIN;
    private static final double A4_HEIGHT = IntakePages.A4_HEIGHT - 2 * IntakePages.A4_MARGIN;
    private static final WorkshopDetails SPITSA = new WorkshopDetails(
            "Велосервис «Спица»",
            "ул. Лесная, 14",
            "+7 495 120-44-80",
            null,
            "spica.example",
            "7701234567",
            "Хранение — 30 дней.\nГарантия на работы — 30 дней.",
            null);

    @BeforeAll
    static void startFx() throws InterruptedException {
        FxPlatform.start();
    }

    @Test
    void theA4ReceiptSaysWhoLeftWhatUntilWhenInTheSelectedLanguage() throws Exception {
        List<String> texts = onFx(() -> {
            List<Region> pages = pages(RUSSIAN).build(documents(SPITSA), PaperFormat.A4, A4_WIDTH, A4_HEIGHT);
            assertThat(pages).hasSize(1);
            return texts(pages.getFirst());
        });

        assertThat(texts)
                .contains(
                        "Велосервис «Спица»",
                        "ул. Лесная, 14",
                        "+7 495 120-44-80 · spica.example",
                        "ИНН 7701234567",
                        "Квитанция о приёме",
                        "Не является кассовым чеком",
                        "Принял сотрудник",
                        "Ольга",
                        "2026-0012",
                        "Смирнов Андрей Викторович",
                        "+79162045517",
                        "Big.Nine 300 · Велосипед · Merida Big.Nine · синий",
                        "Серийный номер",
                        "WTU 123-A",
                        "Переключатели проскакивают",
                        "Состояние при приёме",
                        "Царапина на раме",
                        "Оставлено с транспортом",
                        "Зарядное устройство",
                        russianDate(DUE),
                        "Хранение — 30 дней.\nГарантия на работы — 30 дней.",
                        "Принял",
                        "Отрезать и прикрепить к транспорту",
                        "Бирка заказа",
                        "Смирнов А. В.",
                        "Срок " + russianDate(DUE));
        // The number is on the receipt and again on the tag.
        assertThat(texts).filteredOn("2026-0012"::equals).hasSize(2);
    }

    @Test
    void theTagIsAtTheBottomOfTheA4PageAndItsCodeReadsBackAsTheNumber() throws Exception {
        record Sheet(Bounds page, Bounds code, String decoded) {}
        Sheet sheet = onFx(() -> {
            Region page = pages(Locale.US)
                    .build(documents(SPITSA), PaperFormat.A4, A4_WIDTH, A4_HEIGHT)
                    .getFirst();
            Node code = page.lookup(".tw-print-qr");
            return new Sheet(page.getBoundsInParent(), code.localToScene(code.getBoundsInLocal()), decode(code));
        });

        assertThat(sheet.page().getWidth()).isCloseTo(A4_WIDTH, within());
        assertThat(sheet.page().getHeight()).isCloseTo(A4_HEIGHT, within());
        assertThat(sheet.code().getMaxY()).isGreaterThan(A4_HEIGHT * 0.75);
        assertThat(sheet.decoded()).isEqualTo("2026-0012");
    }

    @Test
    void longTermsShrinkTheA4PageToFitInsteadOfRunningOffIt() throws Exception {
        var wordy = new WorkshopDetails(
                "Spitsa", null, null, null, null, null, "Terms of storage and warranty. ".repeat(120), null);
        Bounds page = onFx(() -> pages(Locale.US)
                .build(documents(wordy), PaperFormat.A4, A4_WIDTH, A4_HEIGHT)
                .getFirst()
                .getBoundsInParent());

        assertThat(page.getHeight()).isCloseTo(A4_HEIGHT, within());
        assertThat(page.getWidth()).isCloseTo(A4_WIDTH, within());
    }

    @Test
    void theRollHasTheReceiptAndTheTagAsTwoSlipsOf72Millimetres() throws Exception {
        record Slips(List<String> receipt, List<String> tag, double width, String decoded) {}
        Slips slips = onFx(() -> {
            List<Region> pages = pages(Locale.US).build(documents(SPITSA), PaperFormat.ROLL_80, A4_WIDTH, A4_HEIGHT);
            assertThat(pages).hasSize(2);
            return new Slips(
                    texts(pages.get(0)),
                    texts(pages.get(1)),
                    pages.get(0).getWidth(),
                    decode(pages.get(1).lookup(".tw-print-qr")));
        });

        assertThat(slips.width()).isCloseTo(IntakePages.ROLL_WIDTH, within());
        assertThat(slips.receipt())
                .contains(
                        "Intake receipt",
                        "2026-0012",
                        "Смирнов Андрей Викторович",
                        "Customer",
                        "Accepted by",
                        "Царапина на раме")
                .doesNotContain("Order tag");
        assertThat(slips.tag()).contains("Order tag", "2026-0012", "Смирнов А. В.", "Big.Nine 300", "Due Dec 10, 2026");
        assertThat(slips.decoded()).isEqualTo("2026-0012");
    }

    @Test
    void withoutTheWorkshopDetailsTheDocumentsHaveNoHeaderAndAnUnknownVehicleIsSaidSo() throws Exception {
        var unknown = new IntakeDocuments(
                null,
                PaperFormat.A4,
                new OrderNumber(2026, 7),
                LocalDateTime.of(2026, 12, 6, 9, 30),
                null,
                null,
                "Petrova Anna",
                "Petrova A.",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "Noise",
                IntakeNotes.NONE,
                LocalDate.of(2026, 12, 8));
        List<String> texts = onFx(() -> texts(pages(Locale.US)
                .build(unknown, PaperFormat.A4, A4_WIDTH, A4_HEIGHT)
                .getFirst()));

        assertThat(texts)
                .contains("2026-0007", "Petrova Anna", "Not registered", "Condition at intake", "Not noted")
                .doesNotContain("Terms", "Phone");
    }

    @Test
    void aReprintSaysSoWithItsDateOnBothPapers() throws Exception {
        for (PaperFormat paper : PaperFormat.values()) {
            List<String> first = onFx(() -> texts(pages(Locale.US)
                    .build(documents(SPITSA), paper, A4_WIDTH, A4_HEIGHT)
                    .getFirst()));
            List<String> again = onFx(() -> texts(pages(Locale.US)
                    .build(documents(SPITSA, LocalDateTime.of(2026, 12, 20, 9, 0)), paper, A4_WIDTH, A4_HEIGHT)
                    .getFirst()));

            assertThat(first).as(paper.name()).noneMatch(text -> text.startsWith("Printed again"));
            assertThat(again).as(paper.name()).anyMatch(text -> text.startsWith("Printed again Dec 20, 2026"));
        }
    }

    @Test
    void theLongestComplaintStaysReadableOnBothPapers() throws Exception {
        // Lines that use up the characters too, and wrap on the roll.
        String words = "Переключатели проскакивают под нагрузкой. ".repeat(40);
        int line = OrderTexts.COMPLAINT_MAX / OrderTexts.COMPLAINT_LINES_MAX - 1;
        String lines = (words.substring(0, line) + "\n").repeat(OrderTexts.COMPLAINT_LINES_MAX);
        for (String complaint : List.of(words.substring(0, OrderTexts.COMPLAINT_MAX), lines.strip())) {
            var documents = documents(SPITSA, null, complaint);
            double scale = onFx(() ->
                    pages(RUSSIAN)
                            .build(documents, PaperFormat.A4, A4_WIDTH, A4_HEIGHT)
                            .getFirst()
                            .getTransforms()
                            .stream()
                            .mapToDouble(transform -> transform.getMxx())
                            .findFirst()
                            .orElse(1));
            double roll = onFx(() -> pages(RUSSIAN)
                    .build(documents, PaperFormat.ROLL_80, IntakePages.ROLL_WIDTH, A4_HEIGHT)
                    .getFirst()
                    .getBoundsInParent()
                    .getHeight());

            assertThat(scale).as("scale on A4").isGreaterThanOrEqualTo(0.999);
            assertThat(FxPrinters.isCut(roll, 297 * IntakePages.POINTS_PER_MM))
                    .as("cut on a roll page of 297 mm, height %s", roll)
                    .isFalse();
        }
    }

    // The signatures are at the end: a roll paper of a fixed length must not cut them off unnoticed.
    @Test
    void aReceiptLongerThanTheRollPaperIsNoticedAndAnUsualOneFits() throws Exception {
        double paper = 297 * IntakePages.POINTS_PER_MM;
        var wordy = new WorkshopDetails(
                "Spitsa", null, null, null, null, null, "Terms of storage and warranty. ".repeat(120), null);
        var heights = onFx(() -> Stream.of(SPITSA, wordy)
                .map(workshop -> pages(Locale.US)
                        .build(documents(workshop), PaperFormat.ROLL_80, IntakePages.ROLL_WIDTH, paper)
                        .getFirst()
                        .getBoundsInParent()
                        .getHeight())
                .toList());

        assertThat(heights)
                .extracting(height -> FxPrinters.isCut(height, paper))
                .containsExactly(false, true);
    }

    // A thermal printer has one colour and about eight dots a millimetre.
    @Test
    void theRollIsBlackAndNoTextIsSmallerThanNinePoints() throws Exception {
        List<String> unreadable =
                onFx(() -> pages(Locale.US).build(documents(SPITSA), PaperFormat.ROLL_80, A4_WIDTH, A4_HEIGHT).stream()
                        .flatMap(page -> page.lookupAll(".label").stream())
                        .map(Labeled.class::cast)
                        .filter(label -> label.getFont().getSize() < 9 || !Color.BLACK.equals(label.getTextFill()))
                        .map(Labeled::getText)
                        .toList());

        assertThat(unreadable).isEmpty();
    }

    // The preview lays the pages out in its own window, where the theme applies too: it must show what is printed.
    @Test
    void aPageStaysWhereItIsPutAndLooksAsOnPaper() throws Exception {
        for (PaperFormat paper : PaperFormat.values()) {
            onFx(() -> {
                List<Region> printed =
                        pages(Locale.US).build(documents(SPITSA), paper, IntakePages.ROLL_WIDTH * 2, A4_HEIGHT);
                var desk = new VBox();
                var window = new Scene(desk);
                window.getStylesheets().add("data:text/css,.label{-fx-text-fill:red;-fx-padding:9px}");
                List<Scene> scenes = new ArrayList<>();
                List<Region> shown = pages(Locale.US)
                        .build(documents(SPITSA), paper, IntakePages.ROLL_WIDTH * 2, A4_HEIGHT, page -> {
                            page.sceneProperty().addListener((observable, before, now) -> scenes.add(now));
                            desk.getChildren().add(new Group(page));
                        });

                assertThat(scenes).containsOnly(window).hasSameSizeAs(shown);
                assertThat(shown)
                        .extracting(Region::getHeight)
                        .isEqualTo(printed.stream().map(Region::getHeight).toList());
                return null;
            });
        }
    }

    private static IntakeDocuments documents(WorkshopDetails workshop) {
        return documents(workshop, null);
    }

    private static IntakeDocuments documents(WorkshopDetails workshop, LocalDateTime reprintedAt) {
        return documents(workshop, reprintedAt, "Переключатели проскакивают");
    }

    private static IntakeDocuments documents(WorkshopDetails workshop, LocalDateTime reprintedAt, String complaint) {
        return new IntakeDocuments(
                workshop,
                PaperFormat.A4,
                new OrderNumber(2026, 12),
                LocalDateTime.of(2026, 12, 6, 10, 15),
                "Ольга",
                reprintedAt,
                "Смирнов Андрей Викторович",
                "Смирнов А. В.",
                "+79162045517",
                "Big.Nine 300",
                "BIKE",
                "Merida",
                "Big.Nine",
                "синий",
                "WTU 123-A",
                complaint,
                new IntakeNotes("Царапина на раме", "Зарядное устройство"),
                DUE);
    }

    // The CLDR data of the JDK decides the spaces inside dates, so the test asks the same formatter.
    private static String russianDate(LocalDate date) {
        return DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                .withLocale(RUSSIAN)
                .format(date);
    }

    private static IntakePages pages(Locale locale) {
        var source = new ResourceBundleMessageSource();
        source.setBasenames("i18n/desktop/messages", "i18n/core/messages");
        source.setDefaultEncoding("UTF-8");
        source.setFallbackToSystemLocale(false);
        return new IntakePages(new FxMessages(source, locale));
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

    // As a scanner sees the printed code: a picture at four pixels a point, read by ZXing.
    private static String decode(Node code) throws Exception {
        var parameters = new SnapshotParameters();
        parameters.setTransform(new Scale(4, 4));
        WritableImage image = code.snapshot(parameters, null);
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        var bitmap = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(width, height, pixels)));
        return new QRCodeReader().decode(bitmap).getText();
    }

    private static <T> T onFx(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }

    private static Offset<Double> within() {
        return Offset.offset(1.0);
    }
}
