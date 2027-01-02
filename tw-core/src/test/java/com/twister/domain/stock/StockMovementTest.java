package com.twister.domain.stock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.twister.domain.access.UserId;
import com.twister.domain.order.WorkItemId;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class StockMovementTest {

    private static final WorkItemId ITEM = WorkItemId.newId();
    private static final UserId BY = UserId.newId();
    private static final Instant AT = Instant.parse("2027-01-02T10:00:00Z");

    @Test
    void aWriteOffTakesWhatWasUsed() {
        assertEquals(new StockMovement(7, ITEM, -2, 0, BY, AT), StockMovement.writeOff(7, ITEM, 2, 5, BY, AT));
    }

    @Test
    void aWriteOffTakesNoMoreThanTheStockHasAndKeepsTheRestAsMissing() {
        assertEquals(new StockMovement(7, ITEM, -1, 2, BY, AT), StockMovement.writeOff(7, ITEM, 3, 1, BY, AT));
        assertEquals(new StockMovement(7, ITEM, 0, 3, BY, AT), StockMovement.writeOff(7, ITEM, 3, 0, BY, AT));
    }

    @Test
    void aMovementMovesSomething() {
        assertThrows(IllegalArgumentException.class, () -> StockMovement.putBack(7, ITEM, 0, BY, AT));
        assertThrows(IllegalArgumentException.class, () -> new StockMovement(7, ITEM, 1, 1, BY, AT));
        assertThrows(IllegalArgumentException.class, () -> new StockMovement(7, ITEM, -1, -1, BY, AT));
    }
}
