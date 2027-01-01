package com.twister.desktop.print;

import com.twister.desktop.vehicle.VehicleTypeNames;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.print.IntakeDocuments;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Scale;

/**
 * Lays out the intake receipt and the order tag as JavaFX nodes measured in points, the unit of printing. On A4 the
 * tag is a block to cut off below the receipt on the same page; on an 80 mm roll the receipt and the tag are two
 * slips. Texts come from the bundles, dates follow the selected language, and the fonts are the IBM Plex files the
 * theme loads at start ({@code IntakePages.css}), so the paper looks the same on every PC.
 *
 * <p>Call it on the FX thread. A page is styled and measured where the caller puts it and must stay there: a node
 * styled in one scene and moved to another may keep colours the other scene does not know.
 */
public class IntakePages {

    static final double POINTS_PER_MM = 72 / 25.4;
    public static final double A4_WIDTH = 210 * POINTS_PER_MM;
    public static final double A4_HEIGHT = 297 * POINTS_PER_MM;
    /** Half an inch, what printers usually allow on A4 and the preview assumes. */
    public static final double A4_MARGIN = 36;
    /** The printable width of an 80 mm roll. */
    public static final double ROLL_WIDTH = 72 * POINTS_PER_MM;

    private static final double SHEET_QR = 92;
    private static final double SLIP_QR = 120;
    private static final String STYLESHEET = Objects.requireNonNull(IntakePages.class.getResource("IntakePages.css"))
            .toExternalForm();

    private final FxMessages messages;
    private final DateTimeFormatter dates;
    private final DateTimeFormatter times;

    public IntakePages(FxMessages messages) {
        this.messages = messages;
        dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(messages.locale());
        times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(messages.locale());
    }

    /** Pages for the printer, each in a scene of its own. */
    public List<Region> build(IntakeDocuments documents, PaperFormat format, double width, double height) {
        return build(documents, format, width, height, page -> new Scene(new Group(page)));
    }

    /**
     * @param width the printable width; slips on a roll take at most {@link #ROLL_WIDTH} of it
     * @param height the printable height of an A4 page, which a receipt with long terms is scaled down to; slips are
     *     as long as their content
     * @param place puts each new page into a scene, before it is styled and laid out
     * @return the pages in printing order
     */
    public List<Region> build(
            IntakeDocuments documents, PaperFormat format, double width, double height, Consumer<Region> place) {
        return switch (format) {
            case A4 -> List.of(sheet(documents, width, height, place));
            case ROLL_80 -> {
                double slip = Math.min(width, ROLL_WIDTH);
                yield List.of(
                        laidOut(placed(rollReceipt(documents), place), slip),
                        laidOut(placed(rollTag(documents), place), slip));
            }
        };
    }

    // The spacer pushes the tag to the bottom of the page. When the receipt is too long for the page, it is laid out
    // wider and scaled down by as much: wider lines wrap less, so the scaled page fits both ways.
    private Region sheet(IntakeDocuments documents, double width, double height, Consumer<Region> place) {
        Region page = placed(sheetContent(documents), place);
        double natural = laidOut(page, width).prefHeight(width);
        if (natural <= height) {
            return fixedHeight(page, width, height);
        }
        double scale = height / natural;
        fixedHeight(page, width / scale, height / scale);
        page.getTransforms().add(new Scale(scale, scale));
        return page;
    }

    private static Region fixedHeight(Region page, double width, double height) {
        page.setPrefHeight(height);
        page.setMinHeight(height);
        page.setMaxHeight(height);
        return laidOut(page, width);
    }

    private static Region placed(Region page, Consumer<Region> place) {
        page.getStylesheets().add(STYLESHEET);
        page.getStyleClass().add("tw-print-page");
        place.accept(page);
        return page;
    }

    private static Region laidOut(Region page, double width) {
        page.setPrefWidth(width);
        page.setMinWidth(width);
        page.setMaxWidth(width);
        page.applyCss();
        page.resize(width, page.prefHeight(width));
        page.layout();
        return page;
    }

    private VBox sheetContent(IntakeDocuments documents) {
        var spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        List<Node> parts = new ArrayList<>();
        parts.add(sheetHeader(documents));
        parts.add(rule("tw-print-rule"));
        parts.add(facts(documents));
        terms(documents).ifPresent(parts::add);
        parts.add(signatures());
        parts.add(spacer);
        parts.add(cutLine());
        parts.add(sheetTag(documents));
        var page = new VBox(parts.toArray(Node[]::new));
        page.getStyleClass().add("tw-print-sheet");
        return page;
    }

    private Node sheetHeader(IntakeDocuments documents) {
        var workshop = new VBox(workshopLines(documents.workshop()).toArray(Node[]::new));
        HBox.setHgrow(workshop, Priority.ALWAYS);
        var title = new VBox(
                text(messages.get("print.receipt.title"), "tw-print-title"),
                text(documents.number().toString(), "tw-print-number"),
                text(messages.get("print.notFiscal"), "tw-print-muted"));
        reprint(documents).ifPresent(title.getChildren()::add);
        title.getChildren().forEach(line -> ((Label) line).setAlignment(Pos.CENTER_RIGHT));
        title.setMinWidth(Region.USE_PREF_SIZE);
        var header = new HBox(workshop, title);
        header.getStyleClass().add("tw-print-row");
        return header;
    }

    private List<Node> workshopLines(WorkshopDetails workshop) {
        if (workshop == null) {
            return List.of();
        }
        List<Node> lines = new ArrayList<>();
        lines.add(text(workshop.name(), "tw-print-workshop"));
        Stream.of(
                        workshop.address(),
                        joined(" · ", workshop.phone(), workshop.email(), workshop.website()),
                        workshop.taxId() == null ? null : messages.get("print.taxId", workshop.taxId()))
                .filter(line -> line != null && !line.isEmpty())
                .forEach(line -> lines.add(text(line, "tw-print-muted")));
        return lines;
    }

    private Node facts(IntakeDocuments documents) {
        var grid = new GridPane();
        grid.getStyleClass().add("tw-print-facts");
        var names = new ColumnConstraints();
        names.setMinWidth(Region.USE_PREF_SIZE);
        var values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        grid.getColumnConstraints().setAll(names, values);
        int row = 0;
        grid.addRow(row++, fieldName("print.acceptedAt"), text(times.format(documents.acceptedAt())));
        if (documents.acceptedBy() != null) {
            grid.addRow(row++, fieldName("print.acceptedBy"), text(documents.acceptedBy()));
        }
        grid.addRow(row++, fieldName("print.customer"), text(documents.customerName(), "tw-print-strong"));
        if (documents.customerPhone() != null) {
            grid.addRow(row++, fieldName("print.phone"), text(documents.customerPhone()));
        }
        grid.addRow(row++, fieldName("print.vehicle"), text(vehicle(documents), "tw-print-strong"));
        grid.addRow(row++, fieldName("print.complaint"), text(documents.complaint()));
        grid.addRow(
                row++,
                fieldName("print.condition"),
                text(noted(documents.intake().condition())));
        grid.addRow(
                row++,
                fieldName("print.itemsLeft"),
                text(noted(documents.intake().itemsLeft())));
        grid.addRow(row, fieldName("print.dueDate"), text(dates.format(documents.dueDate()), "tw-print-strong"));
        return grid;
    }

    private Optional<Node> terms(IntakeDocuments documents) {
        if (documents.terms() == null) {
            return Optional.empty();
        }
        var terms = new VBox(
                text(messages.get("print.terms"), "tw-print-heading"), text(documents.terms(), "tw-print-small"));
        terms.getStyleClass().add("tw-print-block");
        return Optional.of(terms);
    }

    private Node signatures() {
        var lines = new HBox(signature("print.signature.workshop"), signature("print.signature.customer"));
        lines.getStyleClass().add("tw-print-signatures");
        var block = new VBox(text(messages.get("print.signature.agree"), "tw-print-small", "tw-print-muted"), lines);
        block.getStyleClass().add("tw-print-block");
        return block;
    }

    private Node signature(String key) {
        var name = text(messages.get(key));
        name.setMaxWidth(Region.USE_PREF_SIZE);
        name.setMinWidth(Region.USE_PREF_SIZE);
        var line = rule("tw-print-signature-line");
        HBox.setHgrow(line, Priority.ALWAYS);
        var signature = new HBox(name, line);
        signature.setAlignment(Pos.BOTTOM_LEFT);
        signature.getStyleClass().add("tw-print-signature");
        HBox.setHgrow(signature, Priority.ALWAYS);
        return signature;
    }

    private Node cutLine() {
        var left = rule("tw-print-dashed");
        var right = rule("tw-print-dashed");
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        var hint = text(messages.get("print.cutHere"), "tw-print-small", "tw-print-muted");
        hint.setMaxWidth(Region.USE_PREF_SIZE);
        hint.setMinWidth(Region.USE_PREF_SIZE);
        var cut = new HBox(left, hint, right);
        cut.setAlignment(Pos.CENTER);
        cut.getStyleClass().add("tw-print-row");
        return cut;
    }

    private Node sheetTag(IntakeDocuments documents) {
        var texts = new VBox(tagLines(documents, null).toArray(Node[]::new));
        HBox.setHgrow(texts, Priority.ALWAYS);
        var tag = new HBox(texts, QrCode.of(documents.number().toString(), SHEET_QR));
        tag.setAlignment(Pos.CENTER_LEFT);
        tag.getStyleClass().add("tw-print-tag");
        return tag;
    }

    /** @param code the QR code to put under the number, {@code null} for none */
    private List<Node> tagLines(IntakeDocuments documents, Node code) {
        List<Node> lines = new ArrayList<>();
        if (documents.workshop() != null) {
            lines.add(text(documents.workshop().name(), "tw-print-small", "tw-print-muted"));
        }
        lines.add(text(messages.get("print.tag.title"), "tw-print-muted"));
        lines.add(text(documents.number().toString(), "tw-print-tag-number"));
        if (code != null) {
            lines.add(code);
        }
        lines.add(text(documents.customerShortName(), "tw-print-strong"));
        lines.add(text(vehicleName(documents)));
        lines.add(text(messages.get("print.tag.due", dates.format(documents.dueDate())), "tw-print-strong"));
        return lines;
    }

    private VBox rollReceipt(IntakeDocuments documents) {
        List<Node> parts = new ArrayList<>();
        workshopLines(documents.workshop()).forEach(line -> parts.add(centered(line)));
        if (documents.workshopSetUp()) {
            parts.add(rule("tw-print-dashed"));
        }
        parts.add(centered(text(messages.get("print.receipt.title"), "tw-print-title")));
        parts.add(centered(text(documents.number().toString(), "tw-print-number")));
        parts.add(centered(text(messages.get("print.notFiscal"))));
        reprint(documents).map(IntakePages::centered).ifPresent(parts::add);
        parts.add(rule("tw-print-dashed"));
        parts.add(slipField("print.acceptedAt", times.format(documents.acceptedAt())));
        if (documents.acceptedBy() != null) {
            parts.add(slipField("print.acceptedBy", documents.acceptedBy()));
        }
        parts.add(slipField("print.customer", documents.customerName()));
        if (documents.customerPhone() != null) {
            parts.add(slipField("print.phone", documents.customerPhone()));
        }
        parts.add(slipField("print.vehicle", vehicle(documents)));
        parts.add(slipField("print.complaint", documents.complaint()));
        parts.add(slipField("print.condition", noted(documents.intake().condition())));
        parts.add(slipField("print.itemsLeft", noted(documents.intake().itemsLeft())));
        parts.add(slipField("print.dueDate", dates.format(documents.dueDate())));
        parts.add(rule("tw-print-dashed"));
        terms(documents).ifPresent(parts::add);
        parts.add(text(messages.get("print.signature.agree"), "tw-print-small", "tw-print-muted"));
        parts.add(signature("print.signature.customer"));
        parts.add(signature("print.signature.workshop"));
        var slip = new VBox(parts.toArray(Node[]::new));
        slip.getStyleClass().add("tw-print-slip");
        return slip;
    }

    private VBox rollTag(IntakeDocuments documents) {
        var slip = new VBox(tagLines(documents, QrCode.of(documents.number().toString(), SLIP_QR)).stream()
                .map(IntakePages::centered)
                .toArray(Node[]::new));
        slip.getStyleClass().addAll("tw-print-slip", "tw-print-slip-tag");
        return slip;
    }

    // The terms and the due date may have changed since the customer signed the first receipt.
    private Optional<Node> reprint(IntakeDocuments documents) {
        return Optional.ofNullable(documents.reprintedAt())
                .map(at -> text(messages.get("print.reprint", times.format(at)), "tw-print-strong"));
    }

    private Node slipField(String key, String value) {
        var field = new VBox(fieldName(key), text(value, "tw-print-strong"));
        field.getStyleClass().add("tw-print-field");
        return field;
    }

    private Label fieldName(String key) {
        var name = text(messages.get(key), "tw-print-muted");
        name.setMinWidth(Region.USE_PREF_SIZE);
        return name;
    }

    // The customer signs for it, so the receipt says too that nothing was noted.
    private String noted(String note) {
        return note == null ? messages.get("print.notNoted") : note;
    }

    private String vehicle(IntakeDocuments documents) {
        if (documents.vehicleName() == null) {
            return messages.get("print.vehicle.unknown");
        }
        return joined(
                " · ",
                documents.vehicleName(),
                VehicleTypeNames.of(documents.vehicleType(), messages),
                joined(" ", documents.vehicleBrand(), documents.vehicleModel()));
    }

    private String vehicleName(IntakeDocuments documents) {
        return documents.vehicleName() == null ? messages.get("print.vehicle.unknown") : documents.vehicleName();
    }

    private static Node centered(Node node) {
        if (node instanceof Label label) {
            label.setAlignment(Pos.CENTER);
            label.setTextAlignment(TextAlignment.CENTER);
        }
        return node;
    }

    private static Label text(String value, String... styles) {
        var label = new Label(value);
        label.getStyleClass().addAll(styles);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }

    private static Region rule(String style) {
        var rule = new Region();
        rule.getStyleClass().add(style);
        return rule;
    }

    private static String joined(String separator, String... parts) {
        return Stream.of(parts).filter(part -> part != null && !part.isBlank()).collect(Collectors.joining(separator));
    }
}
