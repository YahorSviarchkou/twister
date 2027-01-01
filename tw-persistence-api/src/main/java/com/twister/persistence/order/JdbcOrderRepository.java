package com.twister.persistence.order;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.Approval;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.CustomerTold;
import com.twister.domain.order.DiagnosisReplaced;
import com.twister.domain.order.DiagnosticReport;
import com.twister.domain.order.DueDateMoved;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderActivity;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.Payment;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.SubjectId;
import com.twister.domain.order.WorkItem;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.order.OrderRepository;
import com.twister.workflow.shared.StaleDataException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link OrderRepository} on the tables of {@code V5__repair_orders.sql}, {@code V6__order_due_date.sql},
 * {@code V10__order_activities.sql}, {@code V19__diagnosis_changes.sql}, {@code V22__customer_told.sql}, {@code V11__extra_work_approval.sql},
 * {@code V15__order_payments.sql}, {@code V16__names_in_orders.sql} and {@code V17__intake_notes.sql}, with plain
 * SQL over the
 * {@link RepairOrder.Snapshot}: the aggregate is a tree of immutable values, and the version check is one conditional
 * {@code UPDATE}. Due dates are ISO text ({@code 2026-12-09}), as {@link LocalDate} prints and parses them.
 *
 * <p>Every successful save raises the stored version by one, even when nothing changed, as the in-memory fake does.
 * The children of an order only grow: status histories, activities and payments are appended, and the prices and part lines of
 * a work item never change once added. So a save inserts the rows that are not stored yet and leaves the others,
 * except for the approval of extra work, which the customer gives after the item was stored: a save writes it to every
 * item row, after the version check and in the same transaction.
 *
 * <p>Runs in the caller's transaction, which also holds the JPA writes: those adapters flush at once, so the foreign
 * keys of an order see the customer and the reference rows.
 */
public class JdbcOrderRepository implements OrderRepository {

    private static final String ORDER_COLUMNS = "id, number_year, number_sequence, customer_id, subject_id, complaint,"
            + " intake_condition, intake_items_left, due_date, diagnosis_findings, diagnosis_fee, diagnosed_by, diagnosed_at,"
            + " approval_channel, approved_by, approval_total, approval_recorded_by, approved_at, version";

    private final JdbcClient jdbc;

    public JdbcOrderRepository(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<RepairOrder> find(OrderId id) {
        String key = text(id.value());
        return jdbc.sql("SELECT " + ORDER_COLUMNS + " FROM repair_orders WHERE id = ?")
                .param(key)
                .query(JdbcOrderRepository::orderRow)
                .optional()
                .map(row ->
                        RepairOrder.restore(row.snapshot(items(key), history(key), activities(key), payments(key))));
    }

    @Override
    @Transactional
    public void save(RepairOrder order) {
        RepairOrder.Snapshot snapshot = order.snapshot();
        String key = text(snapshot.id().value());
        int written = snapshot.version() == 0 ? insertOrder(snapshot) : updateOrder(snapshot);
        if (written == 0) {
            throw new StaleDataException("order", snapshot.id());
        }
        insertHistory(
                "INSERT INTO order_status_changes (order_id, position, from_status, to_status, changed_by,"
                        + " changed_at, note) VALUES (?, ?, ?, ?, ?, ?, ?) ON CONFLICT (order_id, position) DO NOTHING",
                key,
                snapshot.history());
        insertActivities(key, snapshot.activities());
        insertPayments(key, snapshot.payments());
        List<WorkItem.Snapshot> items = snapshot.items();
        for (int position = 0; position < items.size(); position++) {
            insertItem(key, position, items.get(position));
        }
    }

    @Override
    @Transactional
    public OrderNumber nextNumber(Year year) {
        jdbc.sql("INSERT INTO order_number_sequences (order_year, last_sequence) VALUES (?, 1)"
                        + " ON CONFLICT (order_year) DO UPDATE SET last_sequence = last_sequence + 1")
                .param(year.getValue())
                .update();
        int sequence = jdbc.sql("SELECT last_sequence FROM order_number_sequences WHERE order_year = ?")
                .param(year.getValue())
                .query(Integer.class)
                .single();
        return new OrderNumber(year.getValue(), sequence);
    }

    private int insertOrder(RepairOrder.Snapshot order) {
        DiagnosticReport diagnosis = order.diagnosis();
        Approval approval = order.approval();
        return jdbc.sql(
                        "INSERT INTO repair_orders (" + ORDER_COLUMNS + ", status)"
                                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?) ON CONFLICT (id) DO NOTHING")
                .params(
                        text(order.id().value()),
                        order.number().year(),
                        order.number().sequence(),
                        text(order.customerId().value()),
                        text(order.subjectId().value()),
                        order.complaint(),
                        order.intake().condition(),
                        order.intake().itemsLeft(),
                        order.dueDate().toString(),
                        diagnosis == null ? null : diagnosis.findings(),
                        diagnosis == null ? null : diagnosis.fee().minor(),
                        diagnosis == null ? null : text(diagnosis.diagnosedBy().value()),
                        diagnosis == null ? null : StoredInstants.format(diagnosis.at()),
                        approval == null ? null : approval.channel().name(),
                        approval == null ? null : approval.approvedBy(),
                        approval == null ? null : approval.total().minor(),
                        approval == null ? null : text(approval.recordedBy().value()),
                        approval == null ? null : StoredInstants.format(approval.at()),
                        status(order).name())
                .update();
    }

    private int updateOrder(RepairOrder.Snapshot order) {
        DiagnosticReport diagnosis = order.diagnosis();
        Approval approval = order.approval();
        return jdbc.sql("UPDATE repair_orders SET status = ?, due_date = ?,"
                        + " diagnosis_findings = ?, diagnosis_fee = ?, diagnosed_by = ?, diagnosed_at = ?,"
                        + " approval_channel = ?, approved_by = ?, approval_total = ?, approval_recorded_by = ?,"
                        + " approved_at = ?, version = version + 1 WHERE id = ? AND version = ?")
                .params(
                        status(order).name(),
                        order.dueDate().toString(),
                        diagnosis == null ? null : diagnosis.findings(),
                        diagnosis == null ? null : diagnosis.fee().minor(),
                        diagnosis == null ? null : text(diagnosis.diagnosedBy().value()),
                        diagnosis == null ? null : StoredInstants.format(diagnosis.at()),
                        approval == null ? null : approval.channel().name(),
                        approval == null ? null : approval.approvedBy(),
                        approval == null ? null : approval.total().minor(),
                        approval == null ? null : text(approval.recordedBy().value()),
                        approval == null ? null : StoredInstants.format(approval.at()),
                        text(order.id().value()),
                        order.version())
                .update();
    }

    private void insertItem(String orderKey, int position, WorkItem.Snapshot item) {
        String itemKey = text(item.id().value());
        Approval approval = item.approval();
        // A stored item keeps its order, position, prices and the name the service had when the item was added; only
        // the approval of extra work may have come since.
        jdbc.sql("INSERT INTO work_items (id, order_id, position, service_type_id, service_name, labour,"
                        + " approval_channel, approved_by, approval_total, approval_recorded_by, approved_at)"
                        + " VALUES (?, ?, ?, ?, (SELECT name FROM service_types WHERE id = ?), ?, ?, ?, ?, ?, ?)"
                        + " ON CONFLICT (id) DO UPDATE SET"
                        + " approval_channel = excluded.approval_channel, approved_by = excluded.approved_by,"
                        + " approval_total = excluded.approval_total,"
                        + " approval_recorded_by = excluded.approval_recorded_by, approved_at = excluded.approved_at")
                .params(
                        itemKey,
                        orderKey,
                        position,
                        item.serviceTypeId(),
                        item.serviceTypeId(),
                        item.labour().minor(),
                        approval == null ? null : approval.channel().name(),
                        approval == null ? null : approval.approvedBy(),
                        approval == null ? null : approval.total().minor(),
                        approval == null ? null : text(approval.recordedBy().value()),
                        approval == null ? null : StoredInstants.format(approval.at()))
                .update();
        List<PartLine> parts = item.parts();
        for (int part = 0; part < parts.size(); part++) {
            PartLine line = parts.get(part);
            jdbc.sql("INSERT INTO work_item_parts (work_item_id, position, spare_id, spare_name, quantity, unit_price)"
                            + " VALUES (?, ?, ?, (SELECT name FROM spares WHERE id = ?), ?, ?)"
                            + " ON CONFLICT (work_item_id, position) DO NOTHING")
                    .params(
                            itemKey,
                            part,
                            line.spareId(),
                            line.spareId(),
                            line.quantity(),
                            line.unitPrice().minor())
                    .update();
        }
        insertHistory(
                "INSERT INTO work_item_status_changes (work_item_id, position, from_status, to_status, changed_by,"
                        + " changed_at, note) VALUES (?, ?, ?, ?, ?, ?, ?)"
                        + " ON CONFLICT (work_item_id, position) DO NOTHING",
                itemKey,
                item.history());
    }

    private void insertHistory(String sql, String ownerKey, List<? extends StatusChange<? extends Enum<?>>> history) {
        for (int position = 0; position < history.size(); position++) {
            StatusChange<? extends Enum<?>> change = history.get(position);
            jdbc.sql(sql)
                    .params(
                            ownerKey,
                            position,
                            change.from() == null ? null : change.from().name(),
                            change.to().name(),
                            text(change.by().value()),
                            StoredInstants.format(change.at()),
                            change.note())
                    .update();
        }
    }

    private List<StatusChange<OrderStatus>> history(String orderKey) {
        return jdbc.sql("SELECT from_status, to_status, changed_by, changed_at, note FROM order_status_changes"
                        + " WHERE order_id = ? ORDER BY position")
                .param(orderKey)
                .query((rows, number) -> change(rows, OrderStatus::valueOf))
                .list();
    }

    private void insertActivities(String orderKey, List<OrderActivity> activities) {
        for (int position = 0; position < activities.size(); position++) {
            switch (activities.get(position)) {
                case DueDateMoved move ->
                    jdbc.sql("INSERT INTO order_activities (order_id, position, kind, old_value, new_value,"
                                    + " changed_by, changed_at) VALUES (?, ?, 'DUE_DATE_MOVED', ?, ?, ?, ?)"
                                    + " ON CONFLICT (order_id, position) DO NOTHING")
                            .params(
                                    orderKey,
                                    position,
                                    move.from().toString(),
                                    move.to().toString(),
                                    text(move.by().value()),
                                    StoredInstants.format(move.at()))
                            .update();
                case DiagnosisReplaced change ->
                    jdbc.sql("INSERT INTO order_activities (order_id, position, kind, old_value, old_fee, old_by,"
                                    + " old_at, changed_by, changed_at)"
                                    + " VALUES (?, ?, 'DIAGNOSIS_REPLACED', ?, ?, ?, ?, ?, ?)"
                                    + " ON CONFLICT (order_id, position) DO NOTHING")
                            .params(
                                    orderKey,
                                    position,
                                    change.previous().findings(),
                                    change.previous().fee().minor(),
                                    text(change.previous().diagnosedBy().value()),
                                    StoredInstants.format(change.previous().at()),
                                    text(change.by().value()),
                                    StoredInstants.format(change.at()))
                            .update();
                case CustomerTold told ->
                    jdbc.sql(
                                    "INSERT INTO order_activities (order_id, position, kind, new_value, changed_by, changed_at)"
                                            + " VALUES (?, ?, 'CUSTOMER_TOLD', ?, ?, ?)"
                                            + " ON CONFLICT (order_id, position) DO NOTHING")
                            .params(
                                    orderKey,
                                    position,
                                    told.channel().name(),
                                    text(told.by().value()),
                                    StoredInstants.format(told.at()))
                            .update();
            }
        }
    }

    private List<OrderActivity> activities(String orderKey) {
        return jdbc.sql("SELECT kind, old_value, new_value, old_fee, old_by, old_at, changed_by, changed_at"
                        + " FROM order_activities WHERE order_id = ? ORDER BY position")
                .param(orderKey)
                .<OrderActivity>query((rows, number) -> switch (rows.getString("kind")) {
                    case "DUE_DATE_MOVED" ->
                        new DueDateMoved(
                                LocalDate.parse(rows.getString("old_value")),
                                LocalDate.parse(rows.getString("new_value")),
                                new UserId(UUID.fromString(rows.getString("changed_by"))),
                                StoredInstants.parse(rows.getString("changed_at")));
                    case "DIAGNOSIS_REPLACED" ->
                        new DiagnosisReplaced(
                                new DiagnosticReport(
                                        rows.getString("old_value"),
                                        new Money(rows.getLong("old_fee")),
                                        new UserId(UUID.fromString(rows.getString("old_by"))),
                                        StoredInstants.parse(rows.getString("old_at"))),
                                new UserId(UUID.fromString(rows.getString("changed_by"))),
                                StoredInstants.parse(rows.getString("changed_at")));
                    case "CUSTOMER_TOLD" ->
                        new CustomerTold(
                                ContactChannel.valueOf(rows.getString("new_value")),
                                new UserId(UUID.fromString(rows.getString("changed_by"))),
                                StoredInstants.parse(rows.getString("changed_at")));
                    default -> throw new IllegalStateException("Unknown order activity: " + rows.getString("kind"));
                })
                .list();
    }

    private void insertPayments(String orderKey, List<Payment> payments) {
        for (int position = 0; position < payments.size(); position++) {
            Payment payment = payments.get(position);
            jdbc.sql("INSERT INTO order_payments (order_id, position, kind, amount, method, receipt_number, note,"
                            + " recorded_by, recorded_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)"
                            + " ON CONFLICT (order_id, position) DO NOTHING")
                    .params(
                            orderKey,
                            position,
                            payment.kind().name(),
                            payment.amount().minor(),
                            payment.method().name(),
                            payment.receiptNumber(),
                            payment.note(),
                            text(payment.recordedBy().value()),
                            StoredInstants.format(payment.at()))
                    .update();
        }
    }

    private List<Payment> payments(String orderKey) {
        return jdbc.sql("SELECT kind, amount, method, receipt_number, note, recorded_by, recorded_at"
                        + " FROM order_payments WHERE order_id = ? ORDER BY position")
                .param(orderKey)
                .query((rows, number) -> new Payment(
                        PaymentKind.valueOf(rows.getString("kind")),
                        new Money(rows.getLong("amount")),
                        PaymentMethod.valueOf(rows.getString("method")),
                        rows.getString("receipt_number"),
                        rows.getString("note"),
                        new UserId(UUID.fromString(rows.getString("recorded_by"))),
                        StoredInstants.parse(rows.getString("recorded_at"))))
                .list();
    }

    private List<WorkItem.Snapshot> items(String orderKey) {
        Map<String, ItemRow> items = new LinkedHashMap<>();
        jdbc.sql("SELECT id, service_type_id, labour, approval_channel, approved_by, approval_total,"
                        + " approval_recorded_by, approved_at FROM work_items WHERE order_id = ? ORDER BY position")
                .param(orderKey)
                .query(rows -> {
                    items.put(
                            rows.getString("id"),
                            new ItemRow(
                                    rows.getLong("service_type_id"),
                                    new Money(rows.getLong("labour")),
                                    approval(rows)));
                });
        jdbc.sql("SELECT p.work_item_id, p.spare_id, p.quantity, p.unit_price FROM work_item_parts p"
                        + " JOIN work_items w ON w.id = p.work_item_id WHERE w.order_id = ?"
                        + " ORDER BY w.position, p.position")
                .param(orderKey)
                .query(rows -> {
                    items.get(rows.getString("work_item_id"))
                            .parts()
                            .add(new PartLine(
                                    rows.getLong("spare_id"),
                                    rows.getInt("quantity"),
                                    new Money(rows.getLong("unit_price"))));
                });
        jdbc.sql("SELECT h.work_item_id, h.from_status, h.to_status, h.changed_by, h.changed_at, h.note"
                        + " FROM work_item_status_changes h JOIN work_items w ON w.id = h.work_item_id"
                        + " WHERE w.order_id = ? ORDER BY w.position, h.position")
                .param(orderKey)
                .query(rows -> {
                    items.get(rows.getString("work_item_id")).history().add(change(rows, WorkItemStatus::valueOf));
                });
        return items.entrySet().stream()
                .map(item -> new WorkItem.Snapshot(
                        new WorkItemId(UUID.fromString(item.getKey())),
                        item.getValue().serviceTypeId(),
                        item.getValue().labour(),
                        item.getValue().parts(),
                        item.getValue().approval(),
                        item.getValue().history()))
                .toList();
    }

    private static <S> StatusChange<S> change(ResultSet rows, Function<String, S> status) throws SQLException {
        String from = rows.getString("from_status");
        return new StatusChange<>(
                from == null ? null : status.apply(from),
                status.apply(rows.getString("to_status")),
                new UserId(UUID.fromString(rows.getString("changed_by"))),
                StoredInstants.parse(rows.getString("changed_at")),
                rows.getString("note"));
    }

    private static OrderRow orderRow(ResultSet rows, int number) throws SQLException {
        String diagnosedBy = rows.getString("diagnosed_by");
        return new OrderRow(
                new OrderId(UUID.fromString(rows.getString("id"))),
                new OrderNumber(rows.getInt("number_year"), rows.getInt("number_sequence")),
                new CustomerId(UUID.fromString(rows.getString("customer_id"))),
                new SubjectId(UUID.fromString(rows.getString("subject_id"))),
                rows.getString("complaint"),
                new IntakeNotes(rows.getString("intake_condition"), rows.getString("intake_items_left")),
                LocalDate.parse(rows.getString("due_date")),
                diagnosedBy == null
                        ? null
                        : new DiagnosticReport(
                                rows.getString("diagnosis_findings"),
                                new Money(rows.getLong("diagnosis_fee")),
                                new UserId(UUID.fromString(diagnosedBy)),
                                StoredInstants.parse(rows.getString("diagnosed_at"))),
                approval(rows),
                rows.getLong("version"));
    }

    /** The approval in the columns that {@code repair_orders} and {@code work_items} share. */
    private static Approval approval(ResultSet rows) throws SQLException {
        String channel = rows.getString("approval_channel");
        return channel == null
                ? null
                : new Approval(
                        ApprovalChannel.valueOf(channel),
                        rows.getString("approved_by"),
                        new Money(rows.getLong("approval_total")),
                        new UserId(UUID.fromString(rows.getString("approval_recorded_by"))),
                        StoredInstants.parse(rows.getString("approved_at")));
    }

    private static OrderStatus status(RepairOrder.Snapshot order) {
        return order.history().getLast().to();
    }

    private static String text(UUID id) {
        return id.toString();
    }

    private record OrderRow(
            OrderId id,
            OrderNumber number,
            CustomerId customerId,
            SubjectId subjectId,
            String complaint,
            IntakeNotes intake,
            LocalDate dueDate,
            DiagnosticReport diagnosis,
            Approval approval,
            long version) {

        RepairOrder.Snapshot snapshot(
                List<WorkItem.Snapshot> items,
                List<StatusChange<OrderStatus>> history,
                List<OrderActivity> activities,
                List<Payment> payments) {
            return new RepairOrder.Snapshot(
                    id,
                    number,
                    customerId,
                    subjectId,
                    complaint,
                    intake,
                    dueDate,
                    diagnosis,
                    approval,
                    items,
                    history,
                    activities,
                    payments,
                    version);
        }
    }

    private record ItemRow(
            long serviceTypeId,
            Money labour,
            Approval approval,
            List<PartLine> parts,
            List<StatusChange<WorkItemStatus>> history) {

        ItemRow(long serviceTypeId, Money labour, Approval approval) {
            this(serviceTypeId, labour, approval, new ArrayList<>(), new ArrayList<>());
        }
    }
}
