package com.twister.workflow.print;

import com.twister.domain.order.Balance;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.order.OrderStatus;
import com.twister.domain.shared.Money;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import com.twister.workflow.order.OrderCard;
import java.time.LocalDateTime;
import java.util.Currency;
import java.util.List;

/**
 * What the receipt of the completed work prints about one order, flat and with names resolved. It is no fiscal receipt:
 * the workshop takes the money with its own terminal or till, and Twister only notes it.
 *
 * @param workshop {@code null} until the owner fills in the workshop's details; the receipt has no header then
 * @param paperFormat the workshop's setting; the person printing may choose the other format for one print
 * @param currency what the amounts are in, {@code null} if the owner has chosen none
 * @param printedAt when the receipt was asked for, in the workshop's zone like the other times: payments may follow
 * @param handedOverAt {@code null} while the vehicle waits to be collected
 * @param customerName surname, name and patronymic
 * @param customerPhone {@code null} if the customer has none
 * @param vehicleName {@code null} when the vehicle is not registered; the same for its other details
 * @param vehicleType the code of the vehicle type, shown through {@code vehicle.type.<code>}; {@code null} if not
 *     given, the same for the details after it
 * @param jobs the finished work in the order it was added; cancelled and declined work is left out
 * @param diagnosisFee {@code null} if nothing is charged for the diagnosis
 * @param balance the work and the diagnosis fee against what was paid
 */
public record WorkReceipt(
        WorkshopDetails workshop,
        PaperFormat paperFormat,
        Currency currency,
        OrderNumber number,
        LocalDateTime printedAt,
        LocalDateTime acceptedAt,
        LocalDateTime handedOverAt,
        String customerName,
        String customerPhone,
        String vehicleName,
        String vehicleType,
        String vehicleBrand,
        String vehicleModel,
        String vehicleColour,
        String vehicleSerialNumber,
        String complaint,
        List<Job> jobs,
        Money diagnosisFee,
        Balance balance) {

    public WorkReceipt {
        jobs = List.copyOf(jobs);
    }

    /** Whether an order in this status has a receipt: its work is done and its charge final. */
    public static boolean availableFor(OrderStatus status) {
        return status == OrderStatus.READY || status == OrderStatus.HANDED_OVER;
    }

    /** What the workshop guarantees for its work, {@code null} if it gave no text. */
    public String warranty() {
        return workshop == null ? null : workshop.warranty();
    }

    /**
     * A finished work item.
     *
     * @param serviceName the service as it was called when the item was added, {@code null} if it is unknown
     */
    public record Job(String serviceName, Money labour, List<OrderCard.Part> parts) {

        public Job {
            parts = List.copyOf(parts);
        }
    }
}
