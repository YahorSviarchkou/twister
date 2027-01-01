-- The staff screen asks what one person did across all orders. Nullable columns are indexed only where they are set.

CREATE INDEX order_status_changes_by_idx ON order_status_changes (changed_by, changed_at);
CREATE INDEX work_item_status_changes_by_idx ON work_item_status_changes (changed_by, changed_at);
CREATE INDEX order_activities_by_idx ON order_activities (changed_by, changed_at);
CREATE INDEX order_activities_old_by_idx ON order_activities (old_by) WHERE old_by IS NOT NULL;
CREATE INDEX repair_orders_diagnosed_by_idx ON repair_orders (diagnosed_by) WHERE diagnosed_by IS NOT NULL;
CREATE INDEX repair_orders_approval_by_idx ON repair_orders (approval_recorded_by)
    WHERE approval_recorded_by IS NOT NULL;
CREATE INDEX work_items_approval_by_idx ON work_items (approval_recorded_by) WHERE approval_recorded_by IS NOT NULL;
CREATE INDEX order_payments_by_idx ON order_payments (recorded_by, recorded_at);
