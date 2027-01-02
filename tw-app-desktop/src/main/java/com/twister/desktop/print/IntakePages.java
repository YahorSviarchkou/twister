package com.twister.desktop.print;

import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.print.IntakeDocuments;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * The intake receipt and the order tag. On A4 the tag is a block to cut off below the receipt on the same page, and a
 * receipt with long terms is scaled down to it; on an 80 mm roll the receipt and the tag are two slips.
 */
public class IntakePages extends DocumentPages<IntakeDocuments> {

    private static final double SHEET_QR = 92;
    private static final double SLIP_QR = 120;

    public IntakePages(FxMessages messages) {
        super(messages);
    }

    @Override
    protected List<Region> sheets(IntakeDocuments documents, double width, double height, Consumer<Region> place) {
        return List.of(fitted(placed(sheetContent(documents), place), width, height));
    }

    @Override
    protected List<Region> slips(IntakeDocuments documents, double width, double height, Consumer<Region> place) {
        return Stream.of(rollReceipt(documents), rollTag(documents))
                .map(slip -> laidOut(placed(slip, place), width))
                .toList();
    }

    private VBox sheetContent(IntakeDocuments documents) {
        // Pushes the tag to the bottom of the page.
        var spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        List<Node> parts = new ArrayList<>();
        parts.add(sheetHead(
                documents.workshop(),
                "print.receipt.title",
                documents.number(),
                reprint(documents).stream().toArray(Node[]::new)));
        parts.add(rule("tw-print-rule"));
        parts.add(sheetFields(fields(documents)));
        terms(documents).ifPresent(parts::add);
        parts.add(sheetSignatures("print.signature.agree", "print.signature.workshop", "print.signature.customer"));
        parts.add(spacer);
        parts.add(cutLine());
        parts.add(sheetTag(documents));
        var page = new VBox(parts.toArray(Node[]::new));
        page.getStyleClass().add("tw-print-sheet");
        return page;
    }

    private List<Field> fields(IntakeDocuments documents) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("print.acceptedAt", times.format(documents.acceptedAt()), false));
        if (documents.acceptedBy() != null) {
            fields.add(new Field("print.acceptedBy", documents.acceptedBy(), false));
        }
        fields.add(new Field("print.customer", documents.customerName(), true));
        if (documents.customerPhone() != null) {
            fields.add(new Field("print.phone", documents.customerPhone(), false));
        }
        String vehicle = vehicle(
                documents.vehicleName(),
                documents.vehicleType(),
                documents.vehicleBrand(),
                documents.vehicleModel(),
                documents.vehicleColour());
        fields.add(new Field("print.vehicle", vehicle, true));
        if (documents.vehicleSerialNumber() != null) {
            fields.add(new Field("print.vehicle.serialNumber", documents.vehicleSerialNumber(), false));
        }
        fields.add(new Field("print.complaint", documents.complaint(), false));
        fields.add(new Field("print.condition", noted(documents.intake().condition()), false));
        fields.add(new Field("print.itemsLeft", noted(documents.intake().itemsLeft()), false));
        fields.add(new Field("print.dueDate", dates.format(documents.dueDate()), true));
        return fields;
    }

    private Optional<Node> terms(IntakeDocuments documents) {
        return Optional.ofNullable(documents.terms()).map(terms -> note("print.terms", terms));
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
        List<Node> parts = new ArrayList<>(slipHead(documents.workshop(), "print.receipt.title", documents.number()));
        reprint(documents).map(DocumentPages::centered).ifPresent(parts::add);
        parts.add(rule("tw-print-dashed"));
        fields(documents).stream().map(this::slipField).forEach(parts::add);
        parts.add(rule("tw-print-dashed"));
        terms(documents).ifPresent(parts::add);
        parts.addAll(slipSignatures("print.signature.agree", "print.signature.workshop", "print.signature.customer"));
        var slip = new VBox(parts.toArray(Node[]::new));
        slip.getStyleClass().add("tw-print-slip");
        return slip;
    }

    private VBox rollTag(IntakeDocuments documents) {
        var slip = new VBox(tagLines(documents, QrCode.of(documents.number().toString(), SLIP_QR)).stream()
                .map(DocumentPages::centered)
                .toArray(Node[]::new));
        slip.getStyleClass().addAll("tw-print-slip", "tw-print-slip-tag");
        return slip;
    }

    // The terms and the due date may have changed since the customer signed the first receipt.
    private Optional<Node> reprint(IntakeDocuments documents) {
        return Optional.ofNullable(documents.reprintedAt())
                .map(at -> text(messages.get("print.reprint", times.format(at)), "tw-print-strong"));
    }

    // The customer signs for it, so the receipt says too that nothing was noted.
    private String noted(String note) {
        return note == null ? messages.get("print.notNoted") : note;
    }

    private String vehicleName(IntakeDocuments documents) {
        return documents.vehicleName() == null ? messages.get("print.vehicle.unknown") : documents.vehicleName();
    }
}
