package com.twister.domain.order;

import com.twister.domain.access.UserId;
import com.twister.domain.shared.DomainException;
import com.twister.domain.shared.Money;
import com.twister.domain.shared.StatusChange;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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

    private WorkItem(
            WorkItemId id,
            long serviceTypeId,
            Money labour,
            List<PartLine> parts,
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
        this.history = history;
    }

    static WorkItem create(long serviceTypeId, Money labour, List<PartLine> parts, UserId by, Instant at) {
        List<StatusChange<WorkItemStatus>> history = new ArrayList<>();
        history.add(StatusChange.initial(WorkItemStatus.CREATED, by, at));
        return new WorkItem(WorkItemId.newId(), serviceTypeId, labour, parts, history);
    }

    static WorkItem restore(Snapshot snapshot) {
        return new WorkItem(
                snapshot.id(),
                snapshot.serviceTypeId(),
                snapshot.labour(),
                snapshot.parts(),
                new ArrayList<>(StatusChange.requireChain(
                        snapshot.history(), WorkItemStatus.CREATED, WorkItemTransitions.MACHINE::leadsTo)));
    }

    /** Plain data for the persistence adapter. */
    public Snapshot snapshot() {
        return new Snapshot(id, serviceTypeId, labour, parts, history);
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

    public List<StatusChange<WorkItemStatus>> history() {
        return List.copyOf(history);
    }

    /** The {@code to} of the last history entry. */
    public WorkItemStatus status() {
        return history.getLast().to();
    }

    /** Whether the item counts for the estimate and for readiness, that is, it is not cancelled. */
    public boolean isActive() {
        return status() != WorkItemStatus.CANCELLED;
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

    StatusChange<WorkItemStatus> apply(WorkItemAction action, UserId by, Instant at, String note) {
        WorkItemStatus from = status();
        WorkItemStatus to = WorkItemTransitions.MACHINE.fire(this, from, action);
        var change = new StatusChange<>(from, to, by, at, note);
        history.add(change);
        return change;
    }

    /** Plain data for the persistence adapter; {@link RepairOrder#restore} checks it. */
    public record Snapshot(
            WorkItemId id,
            long serviceTypeId,
            Money labour,
            List<PartLine> parts,
            List<StatusChange<WorkItemStatus>> history) {

        public Snapshot {
            parts = List.copyOf(parts);
            history = List.copyOf(history);
        }
    }
}
