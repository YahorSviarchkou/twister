package com.twister.persistence.order;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.CustomerId;
import com.twister.domain.order.ApprovalChannel;
import com.twister.domain.order.Balance;
import com.twister.domain.order.ContactChannel;
import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PaymentKind;
import com.twister.domain.order.PaymentMethod;
import com.twister.domain.order.SubjectId;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.Money;
import com.twister.persistence.shared.SearchFolding;
import com.twister.persistence.shared.StoredInstants;
import com.twister.workflow.order.Board;
import com.twister.workflow.order.BoardFilter;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.OrderCounts;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.PersonAction;
import com.twister.workflow.order.StatusEntry;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link OrderQueries} with plain SQL over the order tables of {@code V5__repair_orders.sql},
 * {@code V11__extra_work_approval.sql} and {@code V15__order_payments.sql}, one query for a board page and one for its count, joined with the customers
 * and the names of staff, services and spares. The rules the aggregate applies are repeated in SQL, and
 * {@code OrderQueriesContract} keeps the two in step: the status is the copy in {@code repair_orders}, the estimate
 * counts only the {@linkplain com.twister.domain.order.WorkItem#isActive() active} items, and an order is overdue while
 * its due date has passed and it is not ready, handed over or cancelled. Due dates are ISO text, so they compare as
 * text.
 *
 * <p>No index is added for the board: its order starts with the overdue flag, which no index can serve, and a
 * workshop's orders fit in memory.
 */
public class JdbcOrderQueries implements OrderQueries {

    private static final String UNFINISHED = "o.status NOT IN ('READY', 'HANDED_OVER', 'CANCELLED')";
    private static final String OVERDUE = UNFINISHED + " AND o.due_date < :today";
    private static final String DUE_TODAY = UNFINISHED + " AND o.due_date = :today";

    private static final String ACTIVE_WORK =
            "(SELECT s.to_status FROM work_item_status_changes s WHERE s.work_item_id = w.id"
                    + " ORDER BY s.position DESC LIMIT 1)"
                    + " IN ('CREATED', 'WAITING_FOR_PARTS', 'IN_PROGRESS', 'DONE')";
    private static final String ESTIMATE_TOTAL =
            "(SELECT coalesce(sum(w.labour + (SELECT coalesce(sum(p.quantity * p.unit_price), 0)"
                    + " FROM work_item_parts p WHERE p.work_item_id = w.id)), 0)"
                    + " FROM work_items w WHERE w.order_id = o.id AND " + ACTIVE_WORK + ")";
    private static final String PAID =
            "(SELECT coalesce(sum(CASE m.kind WHEN 'CORRECTION' THEN -m.amount ELSE m.amount END), 0)"
                    + " FROM order_payments m WHERE m.order_id = o.id)";
    private static final String OWED =
            "o.status = 'HANDED_OVER' AND " + PAID + " < coalesce(o.diagnosis_fee, 0) + " + ESTIMATE_TOTAL;

    // One branch for each place that names a person. rank and position settle entries of the same moment.
    private static final String ACTIONS_OF_PERSON = """
            SELECT 'ORDER' AS kind, 0 AS rank, 0 AS item, s.position, s.order_id, s.changed_at AS at, NULL AS service,
                   s.from_status AS before, s.to_status AS after, s.note, NULL AS amount
            FROM order_status_changes s WHERE s.changed_by = :person
            UNION ALL
            SELECT 'ITEM', 1, w.position, s.position, w.order_id, s.changed_at, w.service_name, s.from_status,
                   s.to_status, s.note, NULL
            FROM work_item_status_changes s JOIN work_items w ON w.id = s.work_item_id WHERE s.changed_by = :person
            UNION ALL
            SELECT 'DIAGNOSIS', 2, 0, 0, o.id, o.diagnosed_at, NULL, NULL, NULL, o.diagnosis_findings, NULL
            FROM repair_orders o WHERE o.diagnosed_by = :person
            UNION ALL
            SELECT 'DIAGNOSIS', 3, 0, a.position, a.order_id, a.old_at, NULL, NULL, NULL, a.old_value, NULL
            FROM order_activities a WHERE a.old_by = :person AND a.kind = 'DIAGNOSIS_REPLACED'
            UNION ALL
            SELECT 'ESTIMATE', 4, 0, 0, o.id, o.approved_at, NULL, NULL, o.approval_channel, NULL, NULL
            FROM repair_orders o WHERE o.approval_recorded_by = :person
            UNION ALL
            SELECT 'EXTRA_WORK', 5, w.position, 0, w.order_id, w.approved_at, w.service_name, NULL, w.approval_channel,
                   NULL, NULL
            FROM work_items w WHERE w.approval_recorded_by = :person
            UNION ALL
            SELECT a.kind, 6, 0, a.position, a.order_id, a.changed_at, NULL, a.old_value, a.new_value, NULL, NULL
            FROM order_activities a
            WHERE a.changed_by = :person AND a.kind IN ('DUE_DATE_MOVED', 'CUSTOMER_TOLD')
            UNION ALL
            SELECT 'PAYMENT', 7, 0, m.position, m.order_id, m.recorded_at, NULL, NULL, m.kind, m.note, m.amount
            FROM order_payments m WHERE m.recorded_by = :person
            """;

    private static final String ROW_COLUMNS =
            "o.id, o.number_year, o.number_sequence, o.status, o.customer_id, c.surname, c.name, c.patronymic,"
                    + " c.phone, o.subject_id, o.complaint, o.due_date, o.version,"
                    + " (SELECT a.changed_at FROM order_status_changes a"
                    + " WHERE a.order_id = o.id AND a.position = 0) AS accepted_at,"
                    + " " + ESTIMATE_TOTAL + " AS estimate_total, " + PAID + " AS paid,"
                    + " coalesce(o.diagnosis_fee, 0) AS fee,"
                    + " (SELECT count(*) FROM work_items w WHERE w.order_id = o.id"
                    + " AND (SELECT s.to_status FROM work_item_status_changes s WHERE s.work_item_id = w.id"
                    + " ORDER BY s.position DESC LIMIT 1) = 'PROPOSED') AS pending_proposals,"
                    + " EXISTS (SELECT 1 FROM work_items w WHERE w.order_id = o.id AND " + ACTIVE_WORK
                    + ") AS has_work,"
                    + " CASE o.status WHEN 'READY' THEN (SELECT r.changed_at FROM order_status_changes r"
                    + " WHERE r.order_id = o.id AND r.to_status = 'READY' ORDER BY r.position DESC LIMIT 1) END"
                    + " AS ready_since,"
                    + " CASE o.status WHEN 'READY' THEN (SELECT t.changed_at FROM order_activities t"
                    + " WHERE t.order_id = o.id AND t.kind = 'CUSTOMER_TOLD' AND t.changed_at > coalesce("
                    // What they were told before the order went back into work no longer holds.
                    + "(SELECT b.changed_at FROM order_status_changes b WHERE b.order_id = o.id"
                    + " AND b.from_status = 'READY' ORDER BY b.position DESC LIMIT 1), '')"
                    + " ORDER BY t.position DESC LIMIT 1) END"
                    + " AS told_at,"
                    + " (" + OVERDUE + ") AS overdue";
    private static final String FROM = " FROM repair_orders o JOIN customers c ON c.id = o.customer_id";

    private final JdbcClient jdbc;

    public JdbcOrderQueries(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
    }

    @Override
    @Transactional(readOnly = true)
    public Board board(BoardFilter filter) {
        Map<String, Object> params = new HashMap<>();
        String where = where(filter, params);
        int total = jdbc.sql("SELECT count(*)" + FROM + where)
                .params(params)
                .query(Integer.class)
                .single();
        params.putIfAbsent("today", filter.today().toString());
        params.put("limit", filter.limit());
        params.put("offset", filter.offset());
        List<BoardRow> rows = jdbc.sql("SELECT " + ROW_COLUMNS + FROM + where
                        + " ORDER BY "
                        + (filter.onlyReady() ? "ready_since, " : "")
                        + "overdue DESC, o.due_date, o.number_year, o.number_sequence"
                        + " LIMIT :limit OFFSET :offset")
                .params(params)
                .query(JdbcOrderQueries::row)
                .list();
        return new Board(rows, total);
    }

    @Override
    @Transactional(readOnly = true)
    public OrderCounts counts(LocalDate today) {
        return jdbc.sql("SELECT o.status, count(*) AS total,"
                        + " SUM(CASE WHEN " + OVERDUE + " THEN 1 ELSE 0 END) AS overdue,"
                        + " SUM(CASE WHEN " + DUE_TODAY + " THEN 1 ELSE 0 END) AS due_today"
                        + " FROM repair_orders o GROUP BY o.status")
                .param("today", today.toString())
                .query(rows -> {
                    Map<OrderStatus, Integer> byStatus = new EnumMap<>(OrderStatus.class);
                    int overdue = 0;
                    int dueToday = 0;
                    while (rows.next()) {
                        byStatus.put(OrderStatus.valueOf(rows.getString("status")), rows.getInt("total"));
                        overdue += rows.getInt("overdue");
                        dueToday += rows.getInt("due_today");
                    }
                    return new OrderCounts(byStatus, overdue, dueToday);
                });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<OrderCard> details(OrderId id, LocalDate today) {
        String key = id.value().toString();
        return jdbc.sql("SELECT " + ROW_COLUMNS
                        + ", o.intake_condition, o.intake_items_left, o.diagnosis_findings, o.diagnosis_fee, o.diagnosed_by,"
                        + " o.diagnosed_at, d.display_name AS diagnosed_by_name, o.approval_channel, o.approved_by,"
                        + " o.approval_total, o.approval_recorded_by, o.approved_at,"
                        + " r.display_name AS recorded_by_name" + FROM
                        + " LEFT JOIN user_accounts d ON d.id = o.diagnosed_by"
                        + " LEFT JOIN user_accounts r ON r.id = o.approval_recorded_by WHERE o.id = :id")
                .param("id", key)
                .param("today", today.toString())
                .query((rows, number) -> new Header(
                        row(rows, number),
                        new IntakeNotes(rows.getString("intake_condition"), rows.getString("intake_items_left")),
                        diagnosis(rows),
                        approval(rows)))
                .optional()
                .map(header -> new OrderCard(
                        header.row(),
                        header.intake(),
                        header.diagnosis(),
                        header.approval(),
                        items(key),
                        history(
                                "SELECT h.from_status, h.to_status, h.changed_by, u.display_name, h.changed_at, h.note"
                                        + " FROM order_status_changes h"
                                        + " LEFT JOIN user_accounts u ON u.id = h.changed_by"
                                        + " WHERE h.order_id = :id ORDER BY h.position",
                                key,
                                OrderStatus::valueOf),
                        dueDateMoves(key),
                        earlierDiagnoses(key),
                        told(key),
                        payments(key),
                        Set.of()));
    }

    private static String where(BoardFilter filter, Map<String, Object> params) {
        List<String> conditions = new ArrayList<>();
        if (!filter.statuses().isEmpty()) {
            conditions.add("o.status IN (:statuses)");
            params.put(
                    "statuses",
                    filter.statuses().stream().map(OrderStatus::name).toList());
        }
        if (filter.due() != null) {
            conditions.add(
                    switch (filter.due()) {
                        case OVERDUE -> OVERDUE;
                        case TODAY -> DUE_TODAY;
                        case TODAY_OR_OVERDUE -> "(" + OVERDUE + " OR " + DUE_TODAY + ")";
                    });
            params.put("today", filter.today().toString());
        }
        if (filter.owed()) {
            conditions.add(OWED);
        }
        if (filter.customer() != null) {
            conditions.add("o.customer_id = :customer");
            params.put("customer", filter.customer().value().toString());
        }
        if (filter.subject() != null) {
            conditions.add("o.subject_id = :subject");
            params.put("subject", filter.subject().value().toString());
        }
        if (filter.nameWords() != null) {
            String[] words = filter.nameWords().strip().split("\\s+");
            for (int i = 0; i < words.length; i++) {
                String param = "word" + i;
                conditions.add("(" + nameLike("c.surname", param) + " OR " + nameLike("c.name", param) + " OR "
                        + nameLike("c.patronymic", param) + ")");
                params.put(param, SearchFolding.containsPattern(words[i]));
            }
        }
        List<String> numberOrPhone = new ArrayList<>();
        if (filter.numberSequence() != null) {
            params.put("sequence", filter.numberSequence());
            if (filter.numberYear() == null) {
                numberOrPhone.add("o.number_sequence = :sequence");
            } else {
                numberOrPhone.add("(o.number_sequence = :sequence AND o.number_year = :year)");
                params.put("year", filter.numberYear());
            }
        }
        // Phones are stored as digits with a leading plus, so the digits are a plain fragment of them.
        if (filter.phoneDigits() != null) {
            numberOrPhone.add("c.phone LIKE :phone ESCAPE '" + SearchFolding.ESCAPE + "'");
            params.put("phone", SearchFolding.containsPattern(filter.phoneDigits()));
        }
        if (!numberOrPhone.isEmpty()) {
            conditions.add("(" + String.join(" OR ", numberOrPhone) + ")");
        }
        return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
    }

    private static String nameLike(String column, String param) {
        return SearchFolding.FUNCTION + "(" + column + ") LIKE :" + param + " ESCAPE '" + SearchFolding.ESCAPE + "'";
    }

    private List<OrderCard.Item> items(String orderKey) {
        Map<String, ItemRows> items = new LinkedHashMap<>();
        jdbc.sql("SELECT w.id, w.service_type_id, w.service_name, w.labour, w.approval_channel, w.approved_by,"
                        + " w.approval_total, w.approval_recorded_by, w.approved_at,"
                        + " r.display_name AS recorded_by_name FROM work_items w"
                        + " LEFT JOIN user_accounts r ON r.id = w.approval_recorded_by"
                        + " WHERE w.order_id = :id ORDER BY w.position")
                .param("id", orderKey)
                .query(rows -> {
                    items.put(
                            rows.getString("id"),
                            new ItemRows(
                                    rows.getLong("service_type_id"),
                                    rows.getString("service_name"),
                                    new Money(rows.getLong("labour")),
                                    approval(rows)));
                });
        jdbc.sql("SELECT p.work_item_id, p.spare_id, p.spare_name, p.quantity, p.unit_price FROM work_item_parts p"
                        + " JOIN work_items w ON w.id = p.work_item_id"
                        + " WHERE w.order_id = :id ORDER BY w.position, p.position")
                .param("id", orderKey)
                .query(rows -> {
                    Money unitPrice = new Money(rows.getLong("unit_price"));
                    int quantity = rows.getInt("quantity");
                    items.get(rows.getString("work_item_id"))
                            .parts()
                            .add(new OrderCard.Part(
                                    rows.getLong("spare_id"),
                                    rows.getString("spare_name"),
                                    quantity,
                                    unitPrice,
                                    unitPrice.times(quantity)));
                });
        jdbc.sql("SELECT h.work_item_id, h.from_status, h.to_status, h.changed_by, u.display_name, h.changed_at,"
                        + " h.note FROM work_item_status_changes h JOIN work_items w ON w.id = h.work_item_id"
                        + " LEFT JOIN user_accounts u ON u.id = h.changed_by"
                        + " WHERE w.order_id = :id ORDER BY w.position, h.position")
                .param("id", orderKey)
                .query(rows -> {
                    items.get(rows.getString("work_item_id")).history().add(entry(rows, WorkItemStatus::valueOf));
                });
        return items.entrySet().stream()
                .map(item -> item.getValue().item(new WorkItemId(UUID.fromString(item.getKey()))))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<PersonAction> recentBy(UserId person, int limit) {
        return jdbc.sql("SELECT x.*, o.number_year, o.number_sequence FROM (" + ACTIONS_OF_PERSON
                        + ") x JOIN repair_orders o ON o.id = x.order_id"
                        + " ORDER BY x.at DESC, o.number_year DESC, o.number_sequence DESC, x.rank, x.item DESC,"
                        + " x.position DESC LIMIT :limit")
                .param("person", person.value().toString())
                .param("limit", limit)
                .query((rows, number) -> new PersonAction(
                        new OrderId(UUID.fromString(rows.getString("order_id"))),
                        new OrderNumber(rows.getInt("number_year"), rows.getInt("number_sequence")),
                        StoredInstants.parse(rows.getString("at")),
                        what(rows)))
                .list();
    }

    private static PersonAction.What what(ResultSet rows) throws SQLException {
        String before = rows.getString("before");
        String after = rows.getString("after");
        String note = rows.getString("note");
        String service = rows.getString("service");
        return switch (rows.getString("kind")) {
            case "ORDER" ->
                new PersonAction.OrderMoved(
                        before == null ? null : OrderStatus.valueOf(before), OrderStatus.valueOf(after), note);
            case "ITEM" ->
                new PersonAction.ItemMoved(
                        service,
                        before == null ? null : WorkItemStatus.valueOf(before),
                        WorkItemStatus.valueOf(after),
                        note);
            case "DIAGNOSIS" -> new PersonAction.Diagnosed(note);
            case "ESTIMATE" -> new PersonAction.EstimateApproved(ApprovalChannel.valueOf(after));
            case "EXTRA_WORK" -> new PersonAction.ExtraWorkApproved(service, ApprovalChannel.valueOf(after));
            case "DUE_DATE_MOVED" -> new PersonAction.DueDateMoved(LocalDate.parse(before), LocalDate.parse(after));
            case "CUSTOMER_TOLD" -> new PersonAction.CustomerTold(ContactChannel.valueOf(after));
            case "PAYMENT" ->
                new PersonAction.PaymentRecorded(PaymentKind.valueOf(after), new Money(rows.getLong("amount")), note);
            default -> throw new IllegalStateException("Unknown action: " + rows.getString("kind"));
        };
    }

    private List<OrderCard.DueDateMove> dueDateMoves(String orderKey) {
        return jdbc.sql("SELECT a.old_value, a.new_value, a.changed_by, u.display_name, a.changed_at"
                        + " FROM order_activities a LEFT JOIN user_accounts u ON u.id = a.changed_by"
                        + " WHERE a.order_id = ? AND a.kind = 'DUE_DATE_MOVED' ORDER BY a.position")
                .param(orderKey)
                .query((rows, number) -> new OrderCard.DueDateMove(
                        LocalDate.parse(rows.getString("old_value")),
                        LocalDate.parse(rows.getString("new_value")),
                        new UserId(UUID.fromString(rows.getString("changed_by"))),
                        rows.getString("display_name"),
                        StoredInstants.parse(rows.getString("changed_at"))))
                .list();
    }

    private List<OrderCard.EarlierDiagnosis> earlierDiagnoses(String orderKey) {
        return jdbc.sql("SELECT a.old_value, a.old_fee, a.old_by, b.display_name AS old_by_name, a.old_at,"
                        + " a.changed_by, u.display_name, a.changed_at"
                        + " FROM order_activities a LEFT JOIN user_accounts u ON u.id = a.changed_by"
                        + " LEFT JOIN user_accounts b ON b.id = a.old_by"
                        + " WHERE a.order_id = ? AND a.kind = 'DIAGNOSIS_REPLACED' ORDER BY a.position")
                .param(orderKey)
                .query((rows, number) -> new OrderCard.EarlierDiagnosis(
                        new OrderCard.Diagnosis(
                                rows.getString("old_value"),
                                new Money(rows.getLong("old_fee")),
                                new UserId(UUID.fromString(rows.getString("old_by"))),
                                rows.getString("old_by_name"),
                                StoredInstants.parse(rows.getString("old_at"))),
                        new UserId(UUID.fromString(rows.getString("changed_by"))),
                        rows.getString("display_name"),
                        StoredInstants.parse(rows.getString("changed_at"))))
                .list();
    }

    private List<OrderCard.Told> told(String orderKey) {
        return jdbc.sql("SELECT a.new_value, a.changed_by, u.display_name, a.changed_at"
                        + " FROM order_activities a LEFT JOIN user_accounts u ON u.id = a.changed_by"
                        + " WHERE a.order_id = ? AND a.kind = 'CUSTOMER_TOLD' ORDER BY a.position")
                .param(orderKey)
                .query((rows, number) -> new OrderCard.Told(
                        ContactChannel.valueOf(rows.getString("new_value")),
                        userId(rows.getString("changed_by")),
                        rows.getString("display_name"),
                        StoredInstants.parse(rows.getString("changed_at"))))
                .list();
    }

    private List<OrderCard.PaymentLine> payments(String orderKey) {
        return jdbc.sql("SELECT m.kind, m.amount, m.method, m.receipt_number, m.note, m.recorded_by, u.display_name,"
                        + " m.recorded_at FROM order_payments m LEFT JOIN user_accounts u ON u.id = m.recorded_by"
                        + " WHERE m.order_id = ? ORDER BY m.position")
                .param(orderKey)
                .query((rows, number) -> new OrderCard.PaymentLine(
                        PaymentKind.valueOf(rows.getString("kind")),
                        new Money(rows.getLong("amount")),
                        PaymentMethod.valueOf(rows.getString("method")),
                        rows.getString("receipt_number"),
                        rows.getString("note"),
                        userId(rows.getString("recorded_by")),
                        rows.getString("display_name"),
                        StoredInstants.parse(rows.getString("recorded_at"))))
                .list();
    }

    private <S> List<StatusEntry<S>> history(String sql, String key, Function<String, S> status) {
        return jdbc.sql(sql)
                .param("id", key)
                .query((rows, number) -> entry(rows, status))
                .list();
    }

    private static <S> StatusEntry<S> entry(ResultSet rows, Function<String, S> status) throws SQLException {
        String from = rows.getString("from_status");
        return new StatusEntry<>(
                from == null ? null : status.apply(from),
                status.apply(rows.getString("to_status")),
                userId(rows.getString("changed_by")),
                rows.getString("display_name"),
                StoredInstants.parse(rows.getString("changed_at")),
                rows.getString("note"));
    }

    private static BoardRow row(ResultSet rows, int number) throws SQLException {
        Money estimate = new Money(rows.getLong("estimate_total"));
        return new BoardRow(
                new OrderId(UUID.fromString(rows.getString("id"))),
                new OrderNumber(rows.getInt("number_year"), rows.getInt("number_sequence")),
                OrderStatus.valueOf(rows.getString("status")),
                new CustomerId(UUID.fromString(rows.getString("customer_id"))),
                rows.getString("surname"),
                rows.getString("name"),
                rows.getString("patronymic"),
                rows.getString("phone"),
                new SubjectId(UUID.fromString(rows.getString("subject_id"))),
                null,
                rows.getString("complaint"),
                estimate,
                rows.getBoolean("has_work"),
                new Balance(estimate.plus(new Money(rows.getLong("fee"))), new Money(rows.getLong("paid"))),
                StoredInstants.parse(rows.getString("accepted_at")),
                LocalDate.parse(rows.getString("due_date")),
                rows.getBoolean("overdue"),
                rows.getInt("pending_proposals"),
                instant(rows.getString("ready_since")),
                instant(rows.getString("told_at")),
                rows.getLong("version"));
    }

    private static Instant instant(String stored) {
        return stored == null ? null : StoredInstants.parse(stored);
    }

    private static OrderCard.Diagnosis diagnosis(ResultSet rows) throws SQLException {
        String by = rows.getString("diagnosed_by");
        return by == null
                ? null
                : new OrderCard.Diagnosis(
                        rows.getString("diagnosis_findings"),
                        new Money(rows.getLong("diagnosis_fee")),
                        userId(by),
                        rows.getString("diagnosed_by_name"),
                        StoredInstants.parse(rows.getString("diagnosed_at")));
    }

    /** The approval in the columns that {@code repair_orders} and {@code work_items} share. */
    private static OrderCard.EstimateApproval approval(ResultSet rows) throws SQLException {
        String channel = rows.getString("approval_channel");
        return channel == null
                ? null
                : new OrderCard.EstimateApproval(
                        ApprovalChannel.valueOf(channel),
                        rows.getString("approved_by"),
                        new Money(rows.getLong("approval_total")),
                        userId(rows.getString("approval_recorded_by")),
                        rows.getString("recorded_by_name"),
                        StoredInstants.parse(rows.getString("approved_at")));
    }

    private static UserId userId(String text) {
        return new UserId(UUID.fromString(text));
    }

    private record Header(
            BoardRow row, IntakeNotes intake, OrderCard.Diagnosis diagnosis, OrderCard.EstimateApproval approval) {}

    private record ItemRows(
            long serviceTypeId,
            String serviceTypeName,
            Money labour,
            OrderCard.EstimateApproval approval,
            List<OrderCard.Part> parts,
            List<StatusEntry<WorkItemStatus>> history) {

        ItemRows(long serviceTypeId, String serviceTypeName, Money labour, OrderCard.EstimateApproval approval) {
            this(serviceTypeId, serviceTypeName, labour, approval, new ArrayList<>(), new ArrayList<>());
        }

        OrderCard.Item item(WorkItemId id) {
            Money total = parts.stream().map(OrderCard.Part::total).reduce(labour, Money::plus);
            return new OrderCard.Item(
                    id,
                    serviceTypeId,
                    serviceTypeName,
                    history.getLast().to(),
                    labour,
                    parts,
                    total,
                    approval,
                    history,
                    Set.of());
        }
    }
}
