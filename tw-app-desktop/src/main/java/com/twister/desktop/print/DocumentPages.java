package com.twister.desktop.print;

import com.twister.desktop.vehicle.VehicleTypeNames;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.fx.javafx.i18n.FxMessages;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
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
 * Lays out a document as JavaFX nodes measured in points, the unit of printing: the parts every document shares.
 * Texts come from the bundles, dates follow the selected language, and the fonts are the IBM Plex files the theme
 * loads at start ({@code DocumentPages.css}), so the paper looks the same on every PC.
 *
 * <p>Call it on the FX thread. A page is styled and measured where the caller puts it and must stay there: a node
 * styled in one scene and moved to another may keep colours the other scene does not know.
 *
 * @param <D> what the document prints
 */
abstract class DocumentPages<D> {

    static final double POINTS_PER_MM = 72 / 25.4;
    public static final double A4_WIDTH = 210 * POINTS_PER_MM;
    public static final double A4_HEIGHT = 297 * POINTS_PER_MM;
    /** Half an inch, what printers usually allow on A4 and the preview assumes. */
    public static final double A4_MARGIN = 36;
    /** The printable width of an 80 mm roll. */
    public static final double ROLL_WIDTH = 72 * POINTS_PER_MM;

    private static final String STYLESHEET = Objects.requireNonNull(
                    DocumentPages.class.getResource("DocumentPages.css"))
            .toExternalForm();

    protected final FxMessages messages;
    protected final DateTimeFormatter dates;
    protected final DateTimeFormatter times;

    protected DocumentPages(FxMessages messages) {
        this.messages = messages;
        dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(messages.locale());
        times = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
                .withLocale(messages.locale());
    }

    /** Pages for the printer, each in a scene of its own. */
    public List<Region> build(D document, PaperFormat format, double width, double height) {
        return build(document, format, width, height, page -> new Scene(new Group(page)));
    }

    /**
     * @param width the printable width; slips on a roll take at most {@link #ROLL_WIDTH} of it
     * @param height the printable height of a page; a slip may be longer, and the printer then refuses it
     * @param place puts each new page into a scene, before it is styled and laid out
     * @return the pages in printing order
     */
    public List<Region> build(D document, PaperFormat format, double width, double height, Consumer<Region> place) {
        return switch (format) {
            case A4 -> sheets(document, width, height, place);
            case ROLL_80 -> slips(document, Math.min(width, ROLL_WIDTH), height, place);
        };
    }

    /** The A4 pages, placed and laid out. */
    protected abstract List<Region> sheets(D document, double width, double height, Consumer<Region> place);

    /** The slips of the roll, placed and laid out. */
    protected abstract List<Region> slips(D document, double width, double height, Consumer<Region> place);

    /**
     * Pages that each take the blocks that fit, the next one starting with the first that did not. A block higher than
     * a whole page gets one of its own.
     *
     * @param blocks builds all blocks anew for each page, as a styled node must not move to another
     * @param continued the line above the blocks of a later page, by the page's number
     */
    protected static List<VBox> paged(
            Supplier<List<Node>> blocks,
            IntFunction<Node> continued,
            String style,
            double width,
            double height,
            Consumer<Region> place) {
        List<VBox> pages = new ArrayList<>();
        int printed = 0;
        int all = blocks.get().size();
        while (printed < all) {
            var page = new VBox();
            page.getStyleClass().add(style);
            if (printed > 0) {
                page.getChildren().add(continued.apply(pages.size() + 1));
            }
            int head = page.getChildren().size();
            page.getChildren().addAll(blocks.get().subList(printed, all));
            laidOut(placed(page, place), width);
            int fitting = (int) page.getChildren().stream()
                            .takeWhile(block -> block.getBoundsInParent().getMaxY() <= height)
                            .count()
                    - head;
            int taken = Math.max(1, fitting);
            page.getChildren().remove(head + taken, page.getChildren().size());
            pages.add(page);
            printed += taken;
        }
        return pages;
    }

    // When the page is too long, it is laid out wider and scaled down by as much: wider lines wrap less, so the scaled
    // page fits both ways.
    protected static Region fitted(Region page, double width, double height) {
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

    protected static <R extends Region> R placed(R page, Consumer<Region> place) {
        page.getStylesheets().add(STYLESHEET);
        page.getStyleClass().add("tw-print-page");
        place.accept(page);
        return page;
    }

    protected static Region laidOut(Region page, double width) {
        page.setPrefWidth(width);
        page.setMinWidth(width);
        page.setMaxWidth(width);
        page.applyCss();
        page.resize(width, page.prefHeight(width));
        page.layout();
        return page;
    }

    /** The workshop on the left, the title, the number of the order and {@code more} on the right. */
    protected Node sheetHead(WorkshopDetails workshop, String titleKey, OrderNumber number, Node... more) {
        var details = new VBox(workshopLines(workshop).toArray(Node[]::new));
        HBox.setHgrow(details, Priority.ALWAYS);
        var title = new VBox(
                text(messages.get(titleKey), "tw-print-title"),
                text(number.toString(), "tw-print-number"),
                text(messages.get("print.notFiscal"), "tw-print-muted"));
        title.getChildren().addAll(more);
        title.getChildren().forEach(line -> ((Label) line).setAlignment(Pos.CENTER_RIGHT));
        title.setMinWidth(Region.USE_PREF_SIZE);
        var head = new HBox(details, title);
        head.getStyleClass().add("tw-print-row");
        return head;
    }

    /** The same on a slip, one below the other. */
    protected List<Node> slipHead(WorkshopDetails workshop, String titleKey, OrderNumber number) {
        List<Node> head = new ArrayList<>(workshopLines(workshop));
        if (!head.isEmpty()) {
            head.add(rule("tw-print-dashed"));
        }
        head.add(text(messages.get(titleKey), "tw-print-title"));
        head.add(text(number.toString(), "tw-print-number"));
        head.add(text(messages.get("print.notFiscal")));
        head.forEach(DocumentPages::centered);
        return head;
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

    /** The fields as a table: names on the left, values on the right. */
    protected Node sheetFields(List<Field> fields) {
        var grid = new GridPane();
        grid.getStyleClass().add("tw-print-facts");
        var names = new ColumnConstraints();
        names.setMinWidth(Region.USE_PREF_SIZE);
        var values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        values.setFillWidth(true);
        grid.getColumnConstraints().setAll(names, values);
        for (Field field : fields) {
            Label value = field.strong() ? text(field.value(), "tw-print-strong") : text(field.value());
            grid.addRow(grid.getRowCount(), fieldName(field.key()), value);
        }
        return grid;
    }

    /** A field of a slip: the value below its name. */
    protected Node slipField(Field field) {
        var lines = new VBox(fieldName(field.key()), text(field.value(), "tw-print-strong"));
        lines.getStyleClass().add("tw-print-field");
        return lines;
    }

    private Label fieldName(String key) {
        var name = text(messages.get(key), "tw-print-muted");
        name.setMinWidth(Region.USE_PREF_SIZE);
        return name;
    }

    /** A heading with a text of the workshop below it. */
    protected Node note(String headingKey, String value) {
        var note = new VBox(text(messages.get(headingKey), "tw-print-heading"), text(value, "tw-print-small"));
        note.getStyleClass().add("tw-print-block");
        return note;
    }

    /** What the customer signs for, with both lines to sign on below it. */
    protected Node sheetSignatures(String agreeKey, String workshopKey, String customerKey) {
        var lines = new HBox(signature(workshopKey), signature(customerKey));
        lines.getStyleClass().add("tw-print-signatures");
        var block = new VBox(text(messages.get(agreeKey), "tw-print-small", "tw-print-muted"), lines);
        block.getStyleClass().add("tw-print-block");
        return block;
    }

    /** The same on a slip. */
    protected List<Node> slipSignatures(String agreeKey, String workshopKey, String customerKey) {
        return List.of(
                text(messages.get(agreeKey), "tw-print-small", "tw-print-muted"),
                signature(customerKey),
                signature(workshopKey));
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

    /** The vehicle in one line; {@code name} is {@code null} when it is not registered. */
    protected String vehicle(String name, String type, String brand, String model, String colour) {
        if (name == null) {
            return messages.get("print.vehicle.unknown");
        }
        return joined(" · ", name, VehicleTypeNames.of(type, messages), joined(" ", brand, model), colour);
    }

    protected static Node centered(Node node) {
        if (node instanceof Label label) {
            label.setAlignment(Pos.CENTER);
            label.setTextAlignment(TextAlignment.CENTER);
        }
        return node;
    }

    protected static Label text(String value, String... styles) {
        var label = new Label(value);
        label.getStyleClass().addAll(styles);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        label.setMaxWidth(Double.MAX_VALUE);
        return label;
    }

    protected static Region rule(String style) {
        var rule = new Region();
        rule.getStyleClass().add(style);
        return rule;
    }

    private static String joined(String separator, String... parts) {
        return Stream.of(parts).filter(part -> part != null && !part.isBlank()).collect(Collectors.joining(separator));
    }

    /**
     * A fact about the order.
     *
     * @param key the message key of its name
     * @param strong whether it stands out on A4; on a slip every value does
     */
    protected record Field(String key, String value, boolean strong) {}
}
