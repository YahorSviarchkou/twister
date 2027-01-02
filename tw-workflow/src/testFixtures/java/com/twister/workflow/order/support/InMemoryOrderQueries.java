package com.twister.workflow.order.support;

import com.twister.domain.access.UserId;
import com.twister.domain.customer.Customer;
import com.twister.domain.order.Approval;
import com.twister.domain.order.CustomerTold;
import com.twister.domain.order.DiagnosisReplaced;
import com.twister.domain.order.DiagnosticReport;
import com.twister.domain.order.DueDateMoved;
import com.twister.domain.order.OrderActivity;
import com.twister.domain.order.OrderId;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.order.PartLine;
import com.twister.domain.order.RepairOrder;
import com.twister.domain.order.WorkItem;
import com.twister.domain.order.WorkItemId;
import com.twister.domain.order.WorkItemStatus;
import com.twister.domain.shared.StatusChange;
import com.twister.workflow.dao.CustomerDao;
import com.twister.workflow.order.Board;
import com.twister.workflow.order.BoardFilter;
import com.twister.workflow.order.BoardRow;
import com.twister.workflow.order.DueFilter;
import com.twister.workflow.order.OrderCard;
import com.twister.workflow.order.OrderCounts;
import com.twister.workflow.order.OrderQueries;
import com.twister.workflow.order.PersonAction;
import com.twister.workflow.order.StatusEntry;
import com.twister.workflow.shared.TextFolding;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * {@link OrderQueries} over the in-memory order repository and customers, with the names of staff, services and spares
 * the test gives. It applies the aggregate's own rules, such as {@link RepairOrder#isOverdue}, so the contract shows
 * that the storage adapter's queries agree with them.
 */
public class InMemoryOrderQueries implements OrderQueries {

    private static final Comparator<BoardRow> NOT_BY_WAITING = (one, other) -> 0;

    private final InMemoryOrderRepository orders;
    private final CustomerDao customers;
    private final Map<UserId, String> users = new HashMap<>();
    private final Map<Long, String> serviceTypes = new HashMap<>();
    private final Map<Long, String> spares = new HashMap<>();
    // The names when the item was first stored, as the database keeps them.
    private final Map<WorkItemId, NamesThen> namesThen = new HashMap<>();

    public InMemoryOrderQueries(InMemoryOrderRepository orders, CustomerDao customers) {
        this.orders = orders;
        this.customers = customers;
        orders.whenSaved(order -> order.items().forEach(item -> namesThen.computeIfAbsent(item.id(), id -> now(item))));
    }

    private NamesThen now(WorkItem item) {
        Map<Long, String> parts = new HashMap<>();
        item.parts().forEach(part -> parts.put(part.spareId(), spares.get(part.spareId())));
        return new NamesThen(serviceTypes.get(item.serviceTypeId()), parts);
    }

    private record NamesThen(String service, Map<Long, String> spares) {}

    public void nameUser(UserId id, String displayName) {
        users.put(id, displayName);
    }

    public void nameServiceType(long id, String name) {
        serviceTypes.put(id, name);
    }

    public void nameSpare(long id, String name) {
        spares.put(id, name);
    }

    @Override
    public Board board(BoardFilter filter) {
        LocalDate today = filter.today();
        List<BoardRow> matching = orders.all().stream()
                .filter(order ->
                        filter.statuses().isEmpty() || filter.statuses().contains(order.status()))
                .filter(order -> filter.customer() == null || filter.customer().equals(order.customerId()))
                .filter(order -> filter.subject() == null || filter.subject().equals(order.subjectId()))
                .filter(order -> matchesDue(order, today, filter.due()))
                .filter(order -> !filter.owed()
                        || order.status() == OrderStatus.HANDED_OVER
                                && order.balance().isOwed())
                .map(order -> row(order, today))
                .filter(row -> matchesName(row, filter.nameWords()))
                .filter(row -> matchesNumberOrPhone(row, filter))
                .sorted((filter.onlyReady() ? Comparator.comparing(BoardRow::readySince) : NOT_BY_WAITING)
                        .thenComparing(BoardRow::overdue, Comparator.reverseOrder())
                        .thenComparing(BoardRow::dueDate)
                        .thenComparing(row -> row.number().year())
                        .thenComparing(row -> row.number().sequence()))
                .toList();
        return new Board(
                matching.stream().skip(filter.offset()).limit(filter.limit()).toList(), matching.size());
    }

    @Override
    public OrderCounts counts(LocalDate today) {
        Map<OrderStatus, Integer> byStatus = new EnumMap<>(OrderStatus.class);
        int overdue = 0;
        int dueToday = 0;
        for (RepairOrder order : orders.all()) {
            byStatus.merge(order.status(), 1, Integer::sum);
            if (order.isOverdue(today)) {
                overdue++;
            } else if (isDueToday(order, today)) {
                dueToday++;
            }
        }
        return new OrderCounts(byStatus, overdue, dueToday);
    }

    @Override
    public Optional<OrderCard> details(OrderId id, LocalDate today) {
        return orders.find(id).map(order -> card(order, today));
    }

    // In the order the contract gives to entries of the same moment.
    @Override
    public List<PersonAction> recentBy(UserId person, int limit) {
        return orders.all().stream()
                .sorted(Comparator.comparing(
                                (RepairOrder order) -> order.number().year())
                        .thenComparing(order -> order.number().sequence())
                        .reversed())
                .flatMap(order -> actions(order, person))
                .sorted(Comparator.comparing(PersonAction::at).reversed())
                .limit(limit)
                .toList();
    }

    private Stream<PersonAction> actions(RepairOrder order, UserId person) {
        List<PersonAction> actions = new ArrayList<>();
        var by = new Object() {
            void add(UserId who, Instant at, PersonAction.What what) {
                if (who.equals(person)) {
                    actions.add(new PersonAction(order.id(), order.number(), at, what));
                }
            }
        };
        List<WorkItem> items = order.items().reversed();
        order.history()
                .reversed()
                .forEach(change -> by.add(
                        change.by(),
                        change.at(),
                        new PersonAction.OrderMoved(change.from(), change.to(), change.note())));
        for (WorkItem item : items) {
            String service = namesThen.get(item.id()).service();
            item.history()
                    .reversed()
                    .forEach(change -> by.add(
                            change.by(),
                            change.at(),
                            new PersonAction.ItemMoved(service, change.from(), change.to(), change.note())));
        }
        order.diagnosis()
                .ifPresent(report ->
                        by.add(report.diagnosedBy(), report.at(), new PersonAction.Diagnosed(report.findings())));
        activities(order, DiagnosisReplaced.class).toList().reversed().stream()
                .map(DiagnosisReplaced::previous)
                .forEach(report ->
                        by.add(report.diagnosedBy(), report.at(), new PersonAction.Diagnosed(report.findings())));
        order.approval()
                .ifPresent(approval -> by.add(
                        approval.recordedBy(), approval.at(), new PersonAction.EstimateApproved(approval.channel())));
        for (WorkItem item : items) {
            item.approval()
                    .ifPresent(approval -> by.add(
                            approval.recordedBy(),
                            approval.at(),
                            new PersonAction.ExtraWorkApproved(
                                    namesThen.get(item.id()).service(), approval.channel())));
        }
        order.activities().reversed().forEach(activity -> {
            switch (activity) {
                case DueDateMoved move ->
                    by.add(move.by(), move.at(), new PersonAction.DueDateMoved(move.from(), move.to()));
                case CustomerTold told -> by.add(told.by(), told.at(), new PersonAction.CustomerTold(told.channel()));
                case DiagnosisReplaced replaced -> {} // the diagnosis itself is above
            }
        });
        order.payments()
                .reversed()
                .forEach(payment -> by.add(
                        payment.recordedBy(),
                        payment.at(),
                        new PersonAction.PaymentRecorded(payment.kind(), payment.amount(), payment.note())));
        return actions.stream();
    }

    private static boolean matchesDue(RepairOrder order, LocalDate today, DueFilter due) {
        return switch (due) {
            case null -> true;
            case OVERDUE -> order.isOverdue(today);
            case TODAY -> isDueToday(order, today);
            case TODAY_OR_OVERDUE -> order.isOverdue(today) || isDueToday(order, today);
        };
    }

    private static boolean isDueToday(RepairOrder order, LocalDate today) {
        return today.equals(order.dueDate())
                && switch (order.status()) {
                    case READY, HANDED_OVER, CANCELLED -> false;
                    default -> true;
                };
    }

    private BoardRow row(RepairOrder order, LocalDate today) {
        Optional<Customer> customer = customers.findById(order.customerId());
        return new BoardRow(
                order.id(),
                order.number(),
                order.status(),
                order.customerId(),
                customer.map(Customer::surname).orElse(null),
                customer.map(Customer::name).orElse(null),
                customer.map(Customer::patronymic).orElse(null),
                customer.map(Customer::phone).orElse(null),
                order.subjectId(),
                null,
                order.complaint(),
                order.estimateTotal(),
                order.items().stream().anyMatch(item -> switch (item.status()) {
                    case CREATED, WAITING_FOR_PARTS, IN_PROGRESS, DONE -> true;
                    case PROPOSED, DECLINED, CANCELLED -> false;
                }),
                order.balance(),
                order.history().getFirst().at(),
                order.dueDate(),
                order.isOverdue(today),
                (int) order.items().stream()
                        .filter(item -> item.status() == WorkItemStatus.PROPOSED)
                        .count(),
                order.status() == OrderStatus.READY ? order.history().getLast().at() : null,
                order.status() == OrderStatus.READY
                        ? activities(order, CustomerTold.class)
                                .map(CustomerTold::at)
                                .filter(at -> order.history().stream()
                                        .filter(change -> change.from() == OrderStatus.READY)
                                        .reduce((earlier, later) -> later)
                                        .map(StatusChange::at)
                                        .filter(reopened -> !at.isAfter(reopened))
                                        .isEmpty())
                                .reduce((earlier, later) -> later)
                                .orElse(null)
                        : null,
                order.version());
    }

    private OrderCard card(RepairOrder order, LocalDate today) {
        DiagnosticReport diagnosis = order.diagnosis().orElse(null);
        return new OrderCard(
                row(order, today),
                order.intake(),
                diagnosis == null ? null : diagnosis(diagnosis),
                order.approval().map(this::approval).orElse(null),
                order.items().stream().map(this::item).toList(),
                entries(order.history()),
                activities(order, DueDateMoved.class)
                        .map(move -> new OrderCard.DueDateMove(
                                move.from(), move.to(), move.by(), users.get(move.by()), move.at()))
                        .toList(),
                activities(order, DiagnosisReplaced.class)
                        .map(change -> new OrderCard.EarlierDiagnosis(
                                diagnosis(change.previous()), change.by(), users.get(change.by()), change.at()))
                        .toList(),
                activities(order, CustomerTold.class)
                        .map(told -> new OrderCard.Told(told.channel(), told.by(), users.get(told.by()), told.at()))
                        .toList(),
                order.payments().stream()
                        .map(payment -> new OrderCard.PaymentLine(
                                payment.kind(),
                                payment.amount(),
                                payment.method(),
                                payment.receiptNumber(),
                                payment.note(),
                                payment.recordedBy(),
                                users.get(payment.recordedBy()),
                                payment.at()))
                        .toList(),
                Set.of());
    }

    private static <A extends OrderActivity> Stream<A> activities(RepairOrder order, Class<A> kind) {
        return order.activities().stream().filter(kind::isInstance).map(kind::cast);
    }

    private OrderCard.Diagnosis diagnosis(DiagnosticReport report) {
        return new OrderCard.Diagnosis(
                report.findings(), report.fee(), report.diagnosedBy(), users.get(report.diagnosedBy()), report.at());
    }

    private OrderCard.Item item(WorkItem item) {
        NamesThen names = namesThen.get(item.id());
        return new OrderCard.Item(
                item.id(),
                item.serviceTypeId(),
                names.service(),
                item.status(),
                item.labour(),
                item.parts().stream().map(part -> part(part, names)).toList(),
                item.total(),
                item.approval().map(this::approval).orElse(null),
                entries(item.history()),
                Set.of());
    }

    private OrderCard.EstimateApproval approval(Approval approval) {
        return new OrderCard.EstimateApproval(
                approval.channel(),
                approval.approvedBy(),
                approval.total(),
                approval.recordedBy(),
                users.get(approval.recordedBy()),
                approval.at());
    }

    private static OrderCard.Part part(PartLine line, NamesThen names) {
        return new OrderCard.Part(
                line.spareId(), names.spares().get(line.spareId()), line.quantity(), line.unitPrice(), line.total());
    }

    private <S> List<StatusEntry<S>> entries(List<StatusChange<S>> history) {
        return history.stream()
                .map(change -> new StatusEntry<>(
                        change.from(), change.to(), change.by(), users.get(change.by()), change.at(), change.note()))
                .toList();
    }

    private static boolean matchesName(BoardRow row, String words) {
        if (words == null) {
            return true;
        }
        return Arrays.stream(words.strip().split("\\s+"))
                .map(TextFolding::fold)
                .allMatch(word -> Stream.of(row.customerSurname(), row.customerName(), row.customerPatronymic())
                        .filter(Objects::nonNull)
                        .anyMatch(part -> TextFolding.fold(part).contains(word)));
    }

    private static boolean matchesNumberOrPhone(BoardRow row, BoardFilter filter) {
        if (filter.numberSequence() == null && filter.phoneDigits() == null) {
            return true;
        }
        boolean number = filter.numberSequence() != null
                && row.number().sequence() == filter.numberSequence()
                && (filter.numberYear() == null || row.number().year() == filter.numberYear());
        boolean phone = filter.phoneDigits() != null
                && row.customerPhone() != null
                && row.customerPhone().contains(filter.phoneDigits());
        return number || phone;
    }
}
