package com.twister.desktop.access;

import com.twister.desktop.shared.ui.MoneyFormat;
import com.twister.fx.javafx.i18n.FxMessages;
import com.twister.workflow.order.PersonAction;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

/** What a person did, in words: a line that says what, and the free text that belongs to it. */
final class PersonActionText {

    private final FxMessages messages;
    private final DateTimeFormatter dates;

    PersonActionText(FxMessages messages) {
        this.messages = messages;
        this.dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(messages.locale());
    }

    String line(PersonAction.What what) {
        return switch (what) {
            case PersonAction.OrderMoved moved ->
                moved.from() == null
                        ? messages.get("users.activity.accepted")
                        : messages.get("users.activity.order", status("order.status.", moved.to()));
            case PersonAction.ItemMoved moved ->
                moved.from() == null
                        ? messages.get("users.activity.item.added", service(moved.service()))
                        : messages.get(
                                "users.activity.item",
                                service(moved.service()),
                                status("workItem.status.", moved.to()));
            case PersonAction.Diagnosed diagnosed -> messages.get("users.activity.diagnosis");
            case PersonAction.EstimateApproved approved ->
                messages.get("users.activity.estimate", status("order.approvalChannel.", approved.channel()));
            case PersonAction.ExtraWorkApproved approved ->
                messages.get(
                        "users.activity.extraWork",
                        service(approved.service()),
                        status("order.approvalChannel.", approved.channel()));
            case PersonAction.DueDateMoved moved ->
                messages.get("orderCard.history.dueDateMoved", dates.format(moved.from()), dates.format(moved.to()));
            case PersonAction.CustomerTold told ->
                messages.get("orderCard.history.told", status("order.contactChannel.", told.channel()));
            case PersonAction.PaymentRecorded payment ->
                messages.get(
                        "users.activity." + payment.kind().name(),
                        MoneyFormat.format(payment.amount(), messages.locale()));
        };
    }

    /** {@code null} if there is none. */
    String note(PersonAction.What what) {
        return switch (what) {
            case PersonAction.OrderMoved moved -> moved.note();
            case PersonAction.ItemMoved moved -> moved.note();
            case PersonAction.Diagnosed diagnosed -> diagnosed.findings();
            case PersonAction.PaymentRecorded payment -> payment.note();
            case PersonAction.EstimateApproved approved -> null;
            case PersonAction.ExtraWorkApproved approved -> null;
            case PersonAction.DueDateMoved moved -> null;
            case PersonAction.CustomerTold told -> null;
        };
    }

    private String service(String name) {
        return name == null ? messages.get("orderCard.unknown") : name;
    }

    private String status(String prefix, Enum<?> value) {
        return messages.get(prefix + value.name());
    }
}
