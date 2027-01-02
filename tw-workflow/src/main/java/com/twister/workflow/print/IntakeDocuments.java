package com.twister.workflow.print;

import com.twister.domain.order.IntakeNotes;
import com.twister.domain.order.OrderNumber;
import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * What the intake receipt and the order tag print about one order, flat and with names resolved. The receipt stays
 * with the customer, the tag with the vehicle; the tag's QR code holds the number, which the orders table finds.
 *
 * @param workshop {@code null} until the owner fills in the workshop's details; the documents have no header then
 * @param paperFormat the workshop's setting; the person printing may choose the other format for one print
 * @param acceptedAt when the order was accepted, in the workshop's zone
 * @param acceptedBy the name of the person who accepted the vehicle, {@code null} if the account is unknown
 * @param reprintedAt when the documents were asked for again, {@code null} for the first print: a reprint has the terms
 *     and the due date of that moment, not of the intake
 * @param customerName surname, name and patronymic
 * @param customerShortName the surname with initials, for the tag
 * @param customerPhone {@code null} if the customer has none
 * @param vehicleName {@code null} when the vehicle is not registered; the same for its other details
 * @param vehicleType the code of the vehicle type, such as {@code BIKE}, shown through {@code vehicle.type.<code>};
 *     {@code null} if not given, the same for the details after it
 * @param intake the condition of the vehicle and what was left with it, as the customer signs for it
 */
public record IntakeDocuments(
        WorkshopDetails workshop,
        PaperFormat paperFormat,
        OrderNumber number,
        LocalDateTime acceptedAt,
        String acceptedBy,
        LocalDateTime reprintedAt,
        String customerName,
        String customerShortName,
        String customerPhone,
        String vehicleName,
        String vehicleType,
        String vehicleBrand,
        String vehicleModel,
        String vehicleColour,
        String vehicleSerialNumber,
        String complaint,
        IntakeNotes intake,
        LocalDate dueDate) {

    /** Whether the owner has filled in the details, so the documents can name the workshop. */
    public boolean workshopSetUp() {
        return workshop != null;
    }

    /** The conditions the customer accepts, {@code null} if the workshop has none. */
    public String terms() {
        return workshop == null ? null : workshop.intakeTerms();
    }
}
