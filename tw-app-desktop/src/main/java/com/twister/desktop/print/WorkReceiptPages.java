package com.twister.desktop.print;

import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.order.Balance;
import com.twister.domain.shared.Money;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.print.WorkReceipt;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;

/**
 * The receipt of the completed work: the jobs with their parts, the diagnosis, the total and what was paid. On A4 a
 * long list goes on over several pages; on an 80 mm roll it is one slip, or several when the driver limits its length. The signatures
 * come with the handover they confirm.
 */
public class WorkReceiptPages extends DocumentPages<WorkReceipt> {

    private static final double GAP = 12;
    private static final double QUANTITY_WIDTH = 50;
    // Holds the highest amount an order may come to, in every language's grouping.
    private static final double AMOUNT_WIDTH = 90;

    private final NumberFormat counts;

    public WorkReceiptPages(FxMessages messages) {
        super(messages);
        counts = NumberFormat.getIntegerInstance(messages.locale());
    }

    @Override
    protected List<Region> sheets(WorkReceipt receipt, double width, double height, Consumer<Region> place) {
        return paged(() -> blocks(receipt), page -> continued(receipt, page), "tw-print-list", width, height, place)
                .stream()
                .map(page -> fitted(page, width, height))
                .toList();
    }

    // Some drivers offer the roll only in sheets of 297 mm: the receipt then goes on over several.
    @Override
    protected List<Region> slips(WorkReceipt receipt, double width, double height, Consumer<Region> place) {
        return paged(() -> slipBlocks(receipt), page -> continued(receipt, page), "tw-print-slip", width, height, place)
                .stream()
                .map(page -> laidOut(page, width))
                .toList();
    }

    private Node continued(WorkReceipt receipt, int page) {
        return text(
                messages.get("print.work.continued", receipt.number().toString(), counts.format(page)),
                "tw-print-muted");
    }

    private List<Node> blocks(WorkReceipt receipt) {
        List<Node> blocks = new ArrayList<>();
        blocks.add(sheetHead(receipt.workshop(), "print.work.title", receipt.number()));
        blocks.add(spaced(rule("tw-print-rule")));
        blocks.add(spaced(sheetFields(fields(receipt))));
        blocks.add(spaced(row(
                text(messages.get("print.work.column.name"), "tw-print-muted"),
                messages.get("print.work.column.quantity"),
                messages.get("print.work.column.price"),
                messages.get("print.work.column.amount"),
                "tw-print-muted")));
        for (WorkReceipt.Job job : receipt.jobs()) {
            blocks.add(charge(name(job.serviceName()), job.labour()));
            for (OrderCard.Part part : job.parts()) {
                Label name = text(name(part.spareName()));
                name.getStyleClass().add("tw-print-part");
                blocks.add(row(name, counts.format(part.quantity()), money(part.unitPrice()), money(part.total())));
            }
        }
        if (receipt.diagnosisFee() != null) {
            blocks.add(charge(messages.get("print.work.diagnosis"), receipt.diagnosisFee()));
        }
        blocks.add(totals(receipt));
        List<Node> warranty = warranty(receipt);
        warranty.stream().limit(1).forEach(WorkReceiptPages::spaced);
        blocks.addAll(warranty);
        if (receipt.handedOverAt() != null) {
            blocks.add(spaced(sheetSignatures(
                    "print.work.signature.agree", "print.work.signature.workshop", "print.signature.customer")));
        }
        return blocks;
    }

    private List<Node> slipBlocks(WorkReceipt receipt) {
        List<Node> parts = new ArrayList<>(slipHead(receipt.workshop(), "print.work.title", receipt.number()));
        parts.add(rule("tw-print-dashed"));
        fields(receipt).stream().map(this::slipField).forEach(parts::add);
        parts.add(rule("tw-print-dashed"));
        for (WorkReceipt.Job job : receipt.jobs()) {
            parts.add(line(text(name(job.serviceName()), "tw-print-strong"), money(job.labour())));
            for (OrderCard.Part part : job.parts()) {
                var name = text(name(part.spareName()));
                String price = messages.get(
                        "print.work.quantityAndPrice", counts.format(part.quantity()), money(part.unitPrice()));
                var lines = new VBox(name, line(text(price), money(part.total())));
                lines.getStyleClass().add("tw-print-part");
                parts.add(lines);
            }
        }
        if (receipt.diagnosisFee() != null) {
            parts.add(
                    line(text(messages.get("print.work.diagnosis"), "tw-print-strong"), money(receipt.diagnosisFee())));
        }
        parts.add(totals(receipt));
        parts.addAll(warranty(receipt));
        if (receipt.handedOverAt() != null) {
            var signatures = new VBox(slipSignatures(
                            "print.work.signature.agree", "print.work.signature.workshop", "print.signature.customer")
                    .toArray(Node[]::new));
            signatures.getStyleClass().add("tw-print-slip");
            parts.add(signatures);
        }
        return parts;
    }

    // A block for each line, so that a long text goes on over the page.
    private List<Node> warranty(WorkReceipt receipt) {
        if (receipt.warranty() == null) {
            return List.of();
        }
        List<String> lines = receipt.warranty().lines().toList();
        List<Node> blocks = new ArrayList<>();
        blocks.add(note("print.work.warranty", lines.getFirst()));
        lines.stream().skip(1).map(line -> text(line, "tw-print-small")).forEach(blocks::add);
        return blocks;
    }

    private List<Field> fields(WorkReceipt receipt) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field("print.customer", receipt.customerName(), true));
        if (receipt.customerPhone() != null) {
            fields.add(new Field("print.phone", receipt.customerPhone(), false));
        }
        String vehicle = vehicle(
                receipt.vehicleName(),
                receipt.vehicleType(),
                receipt.vehicleBrand(),
                receipt.vehicleModel(),
                receipt.vehicleColour());
        fields.add(new Field("print.vehicle", vehicle, true));
        if (receipt.vehicleSerialNumber() != null) {
            fields.add(new Field("print.vehicle.serialNumber", receipt.vehicleSerialNumber(), false));
        }
        fields.add(new Field("print.complaint", receipt.complaint(), false));
        fields.add(new Field("print.acceptedAt", times.format(receipt.acceptedAt()), false));
        if (receipt.handedOverAt() != null) {
            fields.add(new Field("print.work.handedOverAt", times.format(receipt.handedOverAt()), false));
        }
        // A payment may follow, so the amounts are those of this moment.
        fields.add(new Field("print.work.printedAt", times.format(receipt.printedAt()), false));
        return fields;
    }

    private Node charge(String name, Money amount) {
        HBox row = row(text(name, "tw-print-strong"), "", "", money(amount));
        row.getStyleClass().add("tw-print-charge");
        return row;
    }

    private HBox row(Label name, String quantity, String price, String amount, String... styles) {
        HBox.setHgrow(name, Priority.ALWAYS);
        var row = new HBox(
                name,
                cell(quantity, QUANTITY_WIDTH, styles),
                cell(price, AMOUNT_WIDTH, styles),
                cell(amount, AMOUNT_WIDTH, styles));
        row.getStyleClass().add("tw-print-item");
        return row;
    }

    private static Label cell(String value, double width, String... styles) {
        Label cell = text(value, styles);
        cell.setMinWidth(width);
        cell.setPrefWidth(width);
        cell.setMaxWidth(width);
        cell.setAlignment(Pos.TOP_RIGHT);
        cell.setTextAlignment(TextAlignment.RIGHT);
        return cell;
    }

    /** A text with its amount at the right edge; the text wraps, the amount never does. */
    private static HBox line(Label name, String amount) {
        HBox.setHgrow(name, Priority.ALWAYS);
        Label value = text(amount);
        value.getStyleClass().addAll(name.getStyleClass().filtered("tw-print-strong"::equals));
        value.setMinWidth(Region.USE_PREF_SIZE);
        value.setMaxWidth(Region.USE_PREF_SIZE);
        var line = new HBox(name, value);
        line.getStyleClass().add("tw-print-line");
        return line;
    }

    private Node totals(WorkReceipt receipt) {
        Balance balance = receipt.balance();
        String total = receipt.currency() == null
                ? messages.get("print.work.total")
                : messages.get("print.work.totalIn", receipt.currency().getCurrencyCode());
        var totals = new VBox(
                line(text(total, "tw-print-strong"), money(balance.charged())),
                line(text(messages.get("print.work.paid")), money(balance.paid())));
        if (balance.isOwed()) {
            totals.getChildren()
                    .add(line(text(messages.get("print.work.due"), "tw-print-strong"), money(balance.due())));
        } else if (!balance.overpaid().equals(Money.ZERO)) {
            totals.getChildren().add(line(text(messages.get("print.work.overpaid")), money(balance.overpaid())));
        }
        totals.getStyleClass().add("tw-print-totals");
        return totals;
    }

    private String name(String known) {
        return known == null ? messages.get("orderCard.unknown") : known;
    }

    private String money(Money money) {
        return MoneyFormat.format(money, messages.locale());
    }

    private static Node spaced(Node block) {
        VBox.setMargin(block, new Insets(GAP, 0, 0, 0));
        return block;
    }
}
