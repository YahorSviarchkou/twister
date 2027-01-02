package com.twister.workflow.workshop;

import com.twister.domain.workshop.PaperFormat;
import com.twister.domain.workshop.WorkshopDetails;
import java.util.Currency;

/**
 * The owner sets the workshop's details and print settings. Every detail is replaced, by the rules of
 * {@link WorkshopDetails}.
 *
 * @param currency {@code null} if none is chosen
 * @param version the version of the workshop the owner saw, {@code 0} if it was not set up yet
 */
public record ChangeWorkshop(
        String name,
        String address,
        String phone,
        String email,
        String website,
        String taxId,
        String intakeTerms,
        String warranty,
        PaperFormat paperFormat,
        Currency currency,
        long version) {}
