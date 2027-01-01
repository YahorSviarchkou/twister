package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * One job on an order: a service from the price list plus parts. It lives inside {@link RepairOrder}, which is the
 * only one allowed to change it.
 */
public final class WorkItem {

    private final WorkItemId id;
    private final long serviceTypeId;
    private final Money labour;
    private final List<PartLine> parts;
    private final List<StatusChange<WorkItemStatus>> history;
    private Approval approval;

    private WorkItem(
            WorkItemId id,
            long serviceTypeId,
            Money labour,
            List<PartLine> parts,
            Approval approval,
            List<StatusChange<WorkItemStatus>> history) {
        if (serviceTypeId <= 0) {
            throw new DomainException("workItem.serviceType.invalid", serviceTypeId);
        }
        if (labour == null) {
            throw new DomainException("workItem.labour.missing");
        }
        if (parts == null) {
            throw new DomainException("workItem.parts.missing");
        }
        this.id = Objects.requireNonNull(id, "id");
        this.serviceTypeId = serviceTypeId;
        this.labour = labour;
        this.parts = List.copyOf(parts);
        this.approval = approval;
        this.history = history;
    }

    static WorkItem create(
            long serviceTypeId, Money labour, List<PartLine> parts, WorkItemStatus initial, UserId by, Instant at) {
        if (parts != null) {
            parts.stream()
                    .mapToInt(PartLine::quantity)
                    .filter(quantity -> quantity > PartLine.MAX_QUANTITY)
                    .forEach(quantity -> {
                        throw new DomainException("workItem.part.quantity.tooLarge", quantity);
                    });
        }
        List<StatusChange<WorkItemStatus>> history = new ArrayList<>();
        history.add(StatusChange.initial(initial, by, at));
        return new WorkItem(WorkItemId.newId(), serviceTypeId, labour, parts, null, history);
    }

    static WorkItem restore(Snapshot snapshot) {
        return new WorkItem(
                snapshot.id(),
                snapshot.serviceTypeId(),
                snapshot.labour(),
                snapshot.parts(),
                snapshot.approval(),
                new ArrayList<>(StatusChange.requireChain(
                        snapshot.history(),
                        Set.of(WorkItemStatus.CREATED, WorkItemStatus.PROPOSED),
                        WorkItemTransitions.MACHINE::leadsTo)));
    }

    /** Plain data for the persistence adapter. */
    public Snapshot snapshot() {
        return new Snapshot(id, serviceTypeId, labour, parts, approval, history);
    }

    public WorkItemId id() {
        return id;
    }

    /** The service in the price list. */
    public long serviceTypeId() {
        return serviceTypeId;
    }

    public Money labour() {
        return labour;
    }

    public List<PartLine> parts() {
        return parts;
    }

    public Optional<Approval> approval() {
        return Optional.ofNullable(approval);
    }

    public List<StatusChange<WorkItemStatus>> history() {
        return List.copyOf(history);
    }

    /** The {@code to} of the last history entry. */
    public WorkItemStatus status() {
        return history.getLast().to();
    }

    /** Whether the item is part of the agreed work and counts towards the estimate. */
    public boolean isActive() {
        return switch (status()) {
            case CREATED, WAITING_FOR_PARTS, IN_PROGRESS, DONE -> true;
            case PROPOSED, DECLINED, CANCELLED -> false;
        };
    }

    public boolean isDone() {
        return status() == WorkItemStatus.DONE;
    }

    /** Labour plus all parts. */
    public Money total() {
        return parts.stream().map(PartLine::total).reduce(labour, Money::plus);
    }

    boolean isOpen() {
        return isActive() && !isDone();
    }

    Set<WorkItemAction> availableActions() {
        return WorkItemTransitions.MACHINE.available(this, status());
    }

    StatusChange<WorkItemStatus> approve(Approval granted) {
        var change = apply(WorkItemAction.APPROVE, granted.recordedBy(), granted.at(), null);
        approval = granted;
        return change;
    }

    StatusChange<WorkItemStatus> apply(WorkItemAction action, UserId by, Instant at, String note) {
        WorkItemStatus from = status();
        WorkItemStatus to = WorkItemTransitions.MACHINE.fire(this, from, action);
        var change = new StatusChange<>(from, to, by, at, note);
        history.add(change);
        return change;
    }

    /**
     * Plain data for the persistence adapter.
     *
     * @param approval the extra work approval, {@code null} for other items or before approval
     */
    public record Snapshot(
            WorkItemId id,
            long serviceTypeId,
            Money labour,
            List<PartLine> parts,
            Approval approval,
            List<StatusChange<WorkItemStatus>> history) {

        public Snapshot {
            parts = List.copyOf(parts);
            history = List.copyOf(history);
        }
    }
}
