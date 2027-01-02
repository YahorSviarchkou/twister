package com.twister.persistence.stock;

import com.twister.domain.access.UserId;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.stock.StockMovement;
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.stock.StockMovements;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** {@link StockMovements} on the table of {@code V24__stock_movements.sql}. */
public class JdbcStockMovements implements StockMovements {

    private final JdbcClient jdbc;

    public JdbcStockMovements(DataSource dataSource) {
        jdbc = JdbcClient.create(dataSource);
    }

    @Override
    @Transactional
    public void record(StockMovement movement) {
        jdbc.sql("INSERT INTO stock_movements (spare_id, work_item_id, change, missing, moved_by, moved_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?)")
                .params(
                        movement.spareId(),
                        movement.workItemId().value().toString(),
                        movement.change(),
                        movement.missing(),
                        movement.by().value().toString(),
                        StoredInstants.format(movement.at()))
                .update();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StockMovement> of(WorkItemId workItem) {
        return jdbc.sql("SELECT spare_id, change, missing, moved_by, moved_at FROM stock_movements"
                        + " WHERE work_item_id = ? ORDER BY id")
                .param(workItem.value().toString())
                .query((row, number) -> new StockMovement(
                        row.getLong("spare_id"),
                        workItem,
                        row.getInt("change"),
                        row.getInt("missing"),
                        new UserId(UUID.fromString(row.getString("moved_by"))),
                        StoredInstants.parse(row.getString("moved_at"))))
                .list();
    }
}
