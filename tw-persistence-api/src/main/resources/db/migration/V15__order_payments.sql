-- Money taken for an order, appended from the aggregate snapshot like the status history: an entry is never changed
-- or deleted, a mistake or a refund is a CORRECTION with a reason. Amounts are positive for either kind, in the
-- hundredths every other amount is stored in. Existing orders start without payments, because none were recorded.

CREATE TABLE order_payments (
    order_id       TEXT    NOT NULL REFERENCES repair_orders (id),
    position       INTEGER NOT NULL CHECK (position >= 0),
    kind           TEXT    NOT NULL CHECK (kind IN ('PAYMENT', 'CORRECTION')),
    amount         INTEGER NOT NULL CHECK (amount > 0),
    method         TEXT    NOT NULL CHECK (method IN ('CASH', 'CARD', 'TRANSFER')),
    receipt_number TEXT,
    note           TEXT,
    recorded_by    TEXT    NOT NULL REFERENCES user_accounts (id),
    recorded_at    TEXT    NOT NULL,
    PRIMARY KEY (order_id, position),
    CHECK (kind <> 'CORRECTION' OR note IS NOT NULL)
) STRICT;
