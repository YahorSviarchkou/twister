-- What the front desk noted about the vehicle at the intake and the customer signed for. NULL: nothing was noted, as on
-- every order accepted before this.

ALTER TABLE repair_orders ADD COLUMN intake_condition TEXT;
ALTER TABLE repair_orders ADD COLUMN intake_items_left TEXT;
