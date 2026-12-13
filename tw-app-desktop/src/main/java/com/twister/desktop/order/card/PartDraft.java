package com.twister.desktop.order.card;

import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.domain.order.PartLine;
import com.twister.domain.shared.Money;
import com.twister.workflow.stock.SpareRow;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/**
 * A spare part on the work item being added, as typed: the quantity and the unit price, which starts at the spare's
 * price and may be changed.
 */
public final class PartDraft {

    private static final Pattern COUNT = Pattern.compile("\\d{1,9}");
    private static final Pattern SPACES = Pattern.compile("[\\s\\u00A0\\u202F]");

    private final SpareRow spare;
    private final Locale locale;
    private final StringProperty quantity = new SimpleStringProperty("1");
    private final StringProperty unitPrice = new SimpleStringProperty("");
    private final ReadOnlyObjectWrapper<Money> total = new ReadOnlyObjectWrapper<>();

    PartDraft(SpareRow spare, Locale locale) {
        this.spare = spare;
        this.locale = locale;
        unitPrice.set(spare.price() == null ? "" : MoneyFormat.format(spare.price(), locale));
        quantity.addListener((observable, before, now) -> recount());
        unitPrice.addListener((observable, before, now) -> recount());
        recount();
    }

    public SpareRow spare() {
        return spare;
    }

    public StringProperty quantityProperty() {
        return quantity;
    }

    public StringProperty unitPriceProperty() {
        return unitPrice;
    }

    /**
     * The unit price times the quantity, {@code null} while either is not a valid number or the product is too large
     * for {@link Money}.
     */
    public ReadOnlyObjectProperty<Money> totalProperty() {
        return total.getReadOnlyProperty();
    }

    /** The quantity as a whole number of at least one, empty while it is not. */
    Optional<Integer> count() {
        String digits = SPACES.matcher(quantity.get()).replaceAll("");
        if (!COUNT.matcher(digits).matches()) {
            return Optional.empty();
        }
        int count = Integer.parseInt(digits);
        return count < 1 ? Optional.empty() : Optional.of(count);
    }

    Optional<Money> price() {
        return MoneyFormat.parse(unitPrice.get(), locale);
    }

    /** One more of the same spare. */
    void addOne() {
        quantity.set(Integer.toString(count().orElse(0) + 1));
    }

    PartLine line() {
        return new PartLine(spare.id(), count().orElseThrow(), price().orElseThrow());
    }

    private void recount() {
        Optional<Integer> count = count();
        Optional<Money> price = price();
        if (count.isEmpty() || price.isEmpty()) {
            total.set(null);
            return;
        }
        try {
            total.set(price.get().times(count.get()));
        } catch (ArithmeticException tooLarge) {
            total.set(null);
        }
    }
}
